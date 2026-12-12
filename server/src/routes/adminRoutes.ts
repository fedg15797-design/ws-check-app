import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import bcrypt from 'bcrypt';
import { Router } from 'express';
import multer from 'multer';
import * as XLSX from 'xlsx';
import { config } from '../config.js';
import {
  bootstrapRootAdmins,
  connectCustomDatabase,
  exportDatabaseBackup,
  generateUniqueUserId,
  getDatabaseHealth,
  isProtectedRootAdmin,
  logActivity,
  pool,
  restoreDatabaseBackup,
  runMigrations,
} from '../db.js';
import { requireAdmin, requireAuth, sendError } from '../middleware/auth.js';
import { pushInboxMessage } from '../services/inboxService.js';
import { formatDhakaDateTime, parseDurationMs } from '../utils/parsers.js';
import { isWaConnected } from '../whatsapp.js';
import { emitToAdmins, emitToUser } from '../ws.js';

export const adminRouter = Router();

const mediaUpload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 10 * 1024 * 1024 },
});

adminRouter.use(requireAuth, requireAdmin);

adminRouter.get('/dashboard', async (_req, res) => {
  const [countsRes, settingsRes] = await Promise.all([
    pool.query(
      `SELECT COUNT(*)::int AS total,
              COUNT(*) FILTER (WHERE banned = FALSE)::int AS active,
              COUNT(*) FILTER (WHERE banned = TRUE)::int AS banned
       FROM users`
    ),
    pool.query('SELECT maintenance FROM settings WHERE id = 1'),
  ]);
  const c = countsRes.rows[0];
  res.json({
    totalUsers: Number(c.total),
    activeUsers: Number(c.active),
    bannedUsers: Number(c.banned),
    maintenance: Boolean(settingsRes.rows[0]?.maintenance),
  });
});

adminRouter.get('/stats', async (_req, res) => {
  const [countsRes, joinedToday, checksToday, settingsRes] = await Promise.all([
    pool.query(
      `SELECT COUNT(*)::int AS total,
              COUNT(*) FILTER (WHERE banned = FALSE)::int AS active,
              COUNT(*) FILTER (WHERE banned = TRUE)::int AS banned
       FROM users`
    ),
    pool.query(
      `SELECT COUNT(*)::int AS cnt FROM users
       WHERE joined_at >= (date_trunc('day', NOW() AT TIME ZONE 'Asia/Dhaka') AT TIME ZONE 'Asia/Dhaka')`
    ),
    pool.query(
      `SELECT COALESCE(SUM(done), 0)::int AS cnt FROM check_jobs
       WHERE created_at >= (date_trunc('day', NOW() AT TIME ZONE 'Asia/Dhaka') AT TIME ZONE 'Asia/Dhaka')`
    ),
    pool.query('SELECT maintenance FROM settings WHERE id = 1'),
  ]);
  const c = countsRes.rows[0];
  res.json({
    totalUsers: Number(c.total),
    activeUsers: Number(c.active),
    bannedUsers: Number(c.banned),
    joinedToday: Number(joinedToday.rows[0]?.cnt ?? 0),
    totalChecksToday: Number(checksToday.rows[0]?.cnt ?? 0),
    waConnected: isWaConnected('shared'),
    maintenance: Boolean(settingsRes.rows[0]?.maintenance),
  });
});

adminRouter.get('/users', async (req, res) => {
  const q = String(req.query.q ?? '').trim();
  const rowsRes = q
    ? await pool.query(
        `SELECT id, username, email, banned, joined_at
         FROM users
         WHERE id = $1
            OR LOWER(username) LIKE LOWER($2)
            OR LOWER(email) LIKE LOWER($2)
         ORDER BY joined_at DESC`,
        [q, `%${q}%`]
      )
    : await pool.query('SELECT id, username, email, banned, joined_at FROM users ORDER BY joined_at DESC');

  res.json(
    rowsRes.rows.map((u) => ({
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: Boolean(u.banned),
      joinedAt: formatDhakaDateTime(u.joined_at),
    }))
  );
});

adminRouter.get('/users/export', async (req, res) => {
  const usersRes = await pool.query(
    'SELECT id, username, email, banned, joined_at FROM users ORDER BY joined_at DESC'
  );
  const rows = usersRes.rows.map((u) => ({
    ID: String(u.id),
    Username: String(u.username),
    Email: String(u.email),
    Status: u.banned ? 'Banned' : 'Active',
    Joined: formatDhakaDateTime(u.joined_at) ?? '',
  }));

  const wb = XLSX.utils.book_new();
  const ws = XLSX.utils.json_to_sheet(rows);
  XLSX.utils.book_append_sheet(wb, ws, 'Users');
  const buf = XLSX.write(wb, { type: 'buffer', bookType: 'xlsx' }) as Buffer;

  await logActivity(req.auth!.userId, 'export_users', null, { total: rows.length });
  res.setHeader('Content-Type', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet');
  res.setHeader('Content-Disposition', 'attachment; filename="users_export.xlsx"');
  res.setHeader('X-Total-Users', String(rows.length));
  res.send(buf);
});

adminRouter.get('/users/:id', async (req, res) => {
  const userId = req.params.id.trim();
  const userRes = await pool.query(
    `SELECT u.id, u.username, u.email, u.banned, u.joined_at,
            (a.user_id IS NOT NULL) AS is_admin,
            COALESCE(a.is_root, FALSE) AS is_root_admin
     FROM users u
     LEFT JOIN admins a ON a.user_id = u.id
     WHERE u.id = $1`,
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  const u = userRes.rows[0];
  const [totalRes, todayRes, recentRes, premRes] = await Promise.all([
    pool.query('SELECT COALESCE(SUM(total), 0)::int AS cnt FROM check_history WHERE user_id = $1', [userId]),
    pool.query(
      `SELECT COALESCE(SUM(done), 0)::int AS cnt FROM check_jobs
       WHERE user_id = $1
         AND created_at >= (date_trunc('day', NOW() AT TIME ZONE 'Asia/Dhaka') AT TIME ZONE 'Asia/Dhaka')`,
      [userId]
    ),
    pool.query(
      'SELECT checked_at, total, has_count, no_count, err_count FROM check_history WHERE user_id = $1 ORDER BY checked_at DESC LIMIT 5',
      [userId]
    ),
    pool.query('SELECT duration, daily_limit, expires_at FROM premium_users WHERE user_id = $1', [userId]),
  ]);

  const last = recentRes.rows[0];
  const prem = premRes.rows[0];

  res.json({
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: Boolean(u.banned),
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
    isAdmin: Boolean(u.is_admin),
    isRootAdmin: Boolean(u.is_root_admin),
    totalChecks: Number(totalRes.rows[0]?.cnt ?? 0),
    todayChecks: Number(todayRes.rows[0]?.cnt ?? 0),
    lastCheckAt: last ? formatDhakaDateTime(last.checked_at) : null,
    lastHasCount: last ? Number(last.has_count) : 0,
    lastNoCount: last ? Number(last.no_count) : 0,
    recentChecks: recentRes.rows.map((r) => ({
      checkedAt: formatDhakaDateTime(r.checked_at),
      total: Number(r.total),
      hasCount: Number(r.has_count),
      noCount: Number(r.no_count),
      errCount: Number(r.err_count),
    })),
    premium: prem
      ? {
          active: new Date(prem.expires_at).getTime() > Date.now(),
          duration: String(prem.duration),
          expiresAt: formatDhakaDateTime(prem.expires_at),
          dailyLimit: Number(prem.daily_limit),
        }
      : null,
  });
});

adminRouter.get('/banned', async (_req, res) => {
  const rowsRes = await pool.query(
    'SELECT id, username, email, banned, joined_at FROM users WHERE banned = TRUE ORDER BY joined_at DESC'
  );
  res.json(
    rowsRes.rows.map((u) => ({
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: true,
      joinedAt: formatDhakaDateTime(u.joined_at),
    }))
  );
});

adminRouter.post('/users/:id/ban', async (req, res) => {
  const userId = req.params.id.trim();
  const userRes = await pool.query(
    `SELECT u.id, u.username, u.email, u.joined_at, (a.user_id IS NOT NULL) AS is_admin
     FROM users u
     LEFT JOIN admins a ON a.user_id = u.id
     WHERE u.id = $1`,
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }
  const u = userRes.rows[0];
  if (u.is_admin || isProtectedRootAdmin(String(u.email), String(u.username))) {
    sendError(res, 403, 'FORBIDDEN', 'Admins cannot be banned.');
    return;
  }

  await pool.query('UPDATE users SET banned = TRUE WHERE id = $1', [userId]);
  await logActivity(req.auth!.userId, 'ban_user', userId);
  res.json({
    ok: true,
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: true,
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
  });
});

adminRouter.post('/users/:id/unban', async (req, res) => {
  const userId = req.params.id.trim();
  const userRes = await pool.query(
    'UPDATE users SET banned = FALSE WHERE id = $1 RETURNING id, username, email, banned, joined_at',
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }
  const u = userRes.rows[0];
  await logActivity(req.auth!.userId, 'unban_user', userId);
  res.json({
    ok: true,
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: false,
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
  });
});

adminRouter.post('/broadcast', mediaUpload.single('media'), async (req, res) => {
  const adminId = req.auth!.userId;
  const text = String(req.body?.text ?? '').trim();

  let mediaUrl: string | null = null;
  let mediaType: string | null = null;

  if (req.file) {
    const ext = path.extname(req.file.originalname).toLowerCase() || '.bin';
    const fileName = `${Date.now()}_${crypto.randomBytes(6).toString('hex')}${ext}`;
    fs.mkdirSync(config.mediaDir, { recursive: true });
    fs.writeFileSync(path.join(config.mediaDir, fileName), req.file.buffer);
    mediaUrl = `/media/${fileName}`;
    mediaType = req.file.mimetype || 'application/octet-stream';
  }

  const targets = await pool.query('SELECT id FROM users WHERE banned = FALSE AND id <> $1', [adminId]);
  let sent = 0;
  let failed = 0;

  for (const row of targets.rows) {
    try {
      await pushInboxMessage({
        userId: String(row.id),
        type: 'broadcast',
        text: text || null,
        mediaUrl,
        mediaType,
      });
      sent += 1;
    } catch {
      failed += 1;
    }
  }

  await logActivity(adminId, 'broadcast', null, { sent, failed });
  res.json({ sent, failed });
});

adminRouter.get('/broadcasts/scheduled', async (_req, res) => {
  const rows = await pool.query(
    `SELECT id, scheduled_at, text, status
     FROM scheduled_broadcasts
     WHERE status = 'pending'
     ORDER BY scheduled_at ASC`
  );
  res.json(
    rows.rows.map((r) => ({
      id: String(r.id),
      scheduledAt: formatDhakaDateTime(r.scheduled_at) ?? '',
      text: String(r.text),
      status: String(r.status),
    }))
  );
});

adminRouter.post('/broadcasts/scheduled', async (req, res) => {
  const scheduledAtRaw = String(req.body?.scheduledAt ?? '').trim();
  const text = String(req.body?.text ?? '').trim();
  if (!scheduledAtRaw || !text) {
    sendError(res, 400, 'BAD_INPUT', 'Scheduled time and text are required.');
    return;
  }

  // Interpret YYYY-MM-DD HH:MM in Asia/Dhaka (+06:00) if no timezone offset is included
  const isoCandidate = scheduledAtRaw.includes('T') || scheduledAtRaw.includes('+') || scheduledAtRaw.endsWith('Z')
    ? scheduledAtRaw
    : `${scheduledAtRaw.replace(' ', 'T')}:00+06:00`;

  const parsed = new Date(isoCandidate);
  if (Number.isNaN(parsed.getTime())) {
    sendError(res, 400, 'BAD_INPUT', 'The time format is invalid!');
    return;
  }
  if (parsed.getTime() <= Date.now()) {
    sendError(res, 400, 'BAD_INPUT', 'The time must be in the future!');
    return;
  }

  const inserted = await pool.query(
    `INSERT INTO scheduled_broadcasts (admin_id, text, scheduled_at)
     VALUES ($1, $2, $3)
     RETURNING id, scheduled_at, text, status`,
    [req.auth!.userId, text, parsed]
  );
  const r = inserted.rows[0];
  await logActivity(req.auth!.userId, 'schedule_broadcast', null, { id: r.id });

  res.status(201).json({
    id: String(r.id),
    scheduledAt: formatDhakaDateTime(r.scheduled_at) ?? scheduledAtRaw,
    text: String(r.text),
    status: String(r.status),
  });
});

adminRouter.delete('/broadcasts/scheduled/:id', async (req, res) => {
  await pool.query(
    "UPDATE scheduled_broadcasts SET status = 'cancelled' WHERE id = $1 AND status = 'pending'",
    [req.params.id]
  );
  res.json({ ok: true });
});

adminRouter.post('/users/:id/message', async (req, res) => {
  const userId = req.params.id.trim();
  const text = String(req.body?.text ?? '').trim();
  if (!text) {
    sendError(res, 400, 'BAD_INPUT', 'Message text is required.');
    return;
  }

  const exists = await pool.query('SELECT 1 FROM users WHERE id = $1', [userId]);
  if ((exists.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  await pushInboxMessage({
    userId,
    type: 'admin_message',
    text,
  });
  await logActivity(req.auth!.userId, 'message_user', userId);
  res.json({ ok: true });
});

adminRouter.get('/history/recent', async (_req, res) => {
  const rows = await pool.query(
    `SELECT u.id AS user_id, u.username,
            COALESCE(SUM(h.total), 0)::int AS total_checks,
            MAX(h.checked_at) AS last_check_at,
            (SELECT ch.has_count FROM check_history ch WHERE ch.user_id = u.id ORDER BY ch.checked_at DESC LIMIT 1) AS has_count,
            (SELECT ch.no_count FROM check_history ch WHERE ch.user_id = u.id ORDER BY ch.checked_at DESC LIMIT 1) AS no_count
     FROM check_history h
     JOIN users u ON u.id = h.user_id
     GROUP BY u.id, u.username
     ORDER BY MAX(h.checked_at) DESC
     LIMIT 20`
  );
  res.json(
    rows.rows.map((r) => ({
      userId: String(r.user_id),
      username: String(r.username),
      totalChecks: Number(r.total_checks),
      lastCheckAt: formatDhakaDateTime(r.last_check_at),
      hasCount: Number(r.has_count ?? 0),
      noCount: Number(r.no_count ?? 0),
    }))
  );
});

adminRouter.get('/history/top', async (_req, res) => {
  const rows = await pool.query(
    `SELECT u.id AS user_id, u.username, COALESCE(SUM(h.total), 0)::int AS total_checks
     FROM check_history h
     JOIN users u ON u.id = h.user_id
     GROUP BY u.id, u.username
     ORDER BY total_checks DESC
     LIMIT 10`
  );
  res.json(
    rows.rows.map((r) => ({
      userId: String(r.user_id),
      username: String(r.username),
      totalChecks: Number(r.total_checks),
    }))
  );
});

adminRouter.get('/settings', async (_req, res) => {
  const s = (await pool.query('SELECT * FROM settings WHERE id = 1')).rows[0];
  res.json({
    delay: Number(s.delay_seconds),
    checkLimit: Number(s.check_limit),
    welcomeMessage: s.welcome_message ? String(s.welcome_message) : null,
    pinMessage: s.pin_message ? String(s.pin_message) : null,
    dailyReportEnabled: Boolean(s.daily_report_enabled),
    dailyReportHour: Number(s.daily_report_hour),
    userOwnWaMode: Boolean(s.user_own_wa_mode),
    maintenance: Boolean(s.maintenance),
  });
});

adminRouter.patch('/settings', async (req, res) => {
  const current = (await pool.query('SELECT * FROM settings WHERE id = 1')).rows[0];
  const body = req.body ?? {};

  const delay = body.delay !== undefined ? Number(body.delay) : Number(current.delay_seconds);
  if (Number.isNaN(delay) || delay < 0.5 || delay > 30) {
    sendError(res, 400, 'BAD_INPUT', 'Delay must be between 0.5 and 30 seconds.');
    return;
  }

  const checkLimit = body.checkLimit !== undefined ? Number(body.checkLimit) : Number(current.check_limit);
  if (!Number.isInteger(checkLimit) || checkLimit < 0) {
    sendError(res, 400, 'BAD_INPUT', 'Limit must be 0 or greater.');
    return;
  }

  const welcomeMessage =
    body.welcomeMessage !== undefined
      ? (String(body.welcomeMessage).trim() || null)
      : current.welcome_message;
  const pinMessage =
    body.pinMessage !== undefined
      ? (String(body.pinMessage).trim() || null)
      : current.pin_message;
  const dailyReportEnabled =
    body.dailyReportEnabled !== undefined ? Boolean(body.dailyReportEnabled) : Boolean(current.daily_report_enabled);
  const dailyReportHour =
    body.dailyReportHour !== undefined
      ? Math.max(0, Math.min(23, Math.trunc(Number(body.dailyReportHour))))
      : Number(current.daily_report_hour);
  const userOwnWaMode =
    body.userOwnWaMode !== undefined ? Boolean(body.userOwnWaMode) : Boolean(current.user_own_wa_mode);
  const maintenance =
    body.maintenance !== undefined ? Boolean(body.maintenance) : Boolean(current.maintenance);

  const updated = (
    await pool.query(
      `UPDATE settings
       SET delay_seconds = $1,
           check_limit = $2,
           welcome_message = $3,
           pin_message = $4,
           daily_report_enabled = $5,
           daily_report_hour = $6,
           user_own_wa_mode = $7,
           maintenance = $8,
           updated_at = NOW()
       WHERE id = 1
       RETURNING *`,
      [
        delay,
        checkLimit,
        welcomeMessage,
        pinMessage,
        dailyReportEnabled,
        dailyReportHour,
        userOwnWaMode,
        maintenance,
      ]
    )
  ).rows[0];

  await logActivity(req.auth!.userId, 'update_settings', null, body);

  res.json({
    delay: Number(updated.delay_seconds),
    checkLimit: Number(updated.check_limit),
    welcomeMessage: updated.welcome_message ? String(updated.welcome_message) : null,
    pinMessage: updated.pin_message ? String(updated.pin_message) : null,
    dailyReportEnabled: Boolean(updated.daily_report_enabled),
    dailyReportHour: Number(updated.daily_report_hour),
    userOwnWaMode: Boolean(updated.user_own_wa_mode),
    maintenance: Boolean(updated.maintenance),
  });
});

adminRouter.get('/admins', async (_req, res) => {
  const rows = await pool.query(
    `SELECT a.user_id, u.username, u.email, a.is_root
     FROM admins a
     JOIN users u ON u.id = a.user_id
     ORDER BY a.is_root DESC, a.added_at ASC`
  );
  res.json(
    rows.rows.map((r) => ({
      userId: String(r.user_id),
      username: String(r.username),
      email: String(r.email),
      isRoot: Boolean(r.is_root),
    }))
  );
});

adminRouter.post('/admins', async (req, res) => {
  const userId = String(req.body?.userId ?? '').trim();
  const username = String(req.body?.username ?? '').trim();
  const email = String(req.body?.email ?? '').trim();
  const password = String(req.body?.password ?? '');

  // Mode 1: Create new admin account via username, email, and password
  if (!userId && (username || email || password)) {
    if (!/^[A-Za-z0-9_]{3,20}$/.test(username)) {
      sendError(res, 400, 'BAD_INPUT', 'Username must be 3-20 characters (letters, numbers, _ only).');
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      sendError(res, 400, 'BAD_INPUT', 'Invalid email address.');
      return;
    }
    if (password.length < 8) {
      sendError(res, 400, 'BAD_INPUT', 'Password must be at least 8 characters.');
      return;
    }

    const existingUser = await pool.query(
      'SELECT 1 FROM users WHERE LOWER(username) = LOWER($1) LIMIT 1',
      [username]
    );
    if ((existingUser.rowCount ?? 0) > 0) {
      sendError(res, 409, 'USERNAME_TAKEN', 'Username is already taken.');
      return;
    }

    const existingEmail = await pool.query(
      'SELECT 1 FROM users WHERE LOWER(email) = LOWER($1) LIMIT 1',
      [email]
    );
    if ((existingEmail.rowCount ?? 0) > 0) {
      sendError(res, 409, 'EMAIL_TAKEN', 'Email is already registered.');
      return;
    }

    const newUserId = await generateUniqueUserId();
    const hash = await bcrypt.hash(password, 10);
    const inserted = await pool.query(
      `INSERT INTO users (id, username, email, password_hash)
       VALUES ($1, $2, $3, $4)
       RETURNING id, username, email, banned, joined_at`,
      [newUserId, username, email, hash]
    );

    await pool.query(
      `INSERT INTO admins (user_id, is_root) VALUES ($1, FALSE)
       ON CONFLICT (user_id) DO NOTHING`,
      [newUserId]
    );
    await logActivity(req.auth!.userId, 'add_admin', newUserId, { mode: 'create', username, email });

    const u = inserted.rows[0];
    res.status(201).json({
      ok: true,
      user: {
        id: String(u.id),
        username: String(u.username),
        email: String(u.email),
        banned: Boolean(u.banned),
        joinedAt: formatDhakaDateTime(u.joined_at),
      },
    });
    return;
  }

  // Mode 2: Promote existing user by ID
  if (!userId) {
    sendError(res, 400, 'BAD_INPUT', 'Provide username, email and password, or a User ID.');
    return;
  }

  const userRes = await pool.query(
    'SELECT id, username, email, banned, joined_at FROM users WHERE id = $1',
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  await pool.query(
    `INSERT INTO admins (user_id, is_root) VALUES ($1, FALSE)
     ON CONFLICT (user_id) DO NOTHING`,
    [userId]
  );
  await logActivity(req.auth!.userId, 'add_admin', userId, { mode: 'promote' });

  const u = userRes.rows[0];
  res.json({
    ok: true,
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: Boolean(u.banned),
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
  });
});

adminRouter.delete('/admins/:userId', async (req, res) => {
  const userId = req.params.userId.trim();
  const adminRes = await pool.query(
    `SELECT a.is_root, u.id, u.username, u.email, u.banned, u.joined_at
     FROM admins a
     JOIN users u ON u.id = a.user_id
     WHERE a.user_id = $1`,
    [userId]
  );
  if ((adminRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'This user is not an admin.');
    return;
  }
  const row = adminRes.rows[0];
  if (row.is_root || isProtectedRootAdmin(String(row.email), String(row.username))) {
    sendError(res, 403, 'FORBIDDEN', 'This admin cannot be removed (root admin).');
    return;
  }

  await pool.query('DELETE FROM admins WHERE user_id = $1', [userId]);
  await logActivity(req.auth!.userId, 'remove_admin', userId);

  res.json({
    ok: true,
    user: {
      id: String(row.id),
      username: String(row.username),
      email: String(row.email),
      banned: Boolean(row.banned),
      joinedAt: formatDhakaDateTime(row.joined_at),
    },
  });
});

adminRouter.get('/premium', async (_req, res) => {
  const rows = await pool.query(
    `SELECT p.user_id, u.username, u.email, p.duration, p.expires_at, p.daily_limit
     FROM premium_users p
     JOIN users u ON u.id = p.user_id
     ORDER BY p.expires_at DESC`
  );
  const now = Date.now();
  const users = rows.rows.map((r) => ({
    userId: String(r.user_id),
    username: String(r.username),
    email: String(r.email),
    duration: String(r.duration),
    expiresAt: formatDhakaDateTime(r.expires_at),
    dailyLimit: Number(r.daily_limit),
    active: new Date(r.expires_at).getTime() > now,
  }));

  res.json({
    total: users.length,
    activeCount: users.filter((u) => u.active).length,
    users,
  });
});

adminRouter.post('/premium', async (req, res) => {
  const userId = String(req.body?.userId ?? '').trim();
  const durationRaw = String(req.body?.duration ?? '').trim();
  const dailyLimit = Number(req.body?.dailyLimit ?? 0);

  const userRes = await pool.query(
    'SELECT id, username, email, banned, joined_at FROM users WHERE id = $1',
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  const parsed = parseDurationMs(durationRaw);
  if (!parsed.valid) {
    sendError(res, 400, 'BAD_INPUT', 'Enter a valid duration.');
    return;
  }
  if (!Number.isInteger(dailyLimit) || dailyLimit < 1) {
    sendError(res, 400, 'BAD_INPUT', 'Daily limit must be at least 1.');
    return;
  }

  const expiresAt = new Date(Date.now() + parsed.ms);
  await pool.query(
    `INSERT INTO premium_users (user_id, duration, daily_limit, expires_at, expired_notified, granted_at)
     VALUES ($1, $2, $3, $4, FALSE, NOW())
     ON CONFLICT (user_id) DO UPDATE
     SET duration = EXCLUDED.duration,
         daily_limit = EXCLUDED.daily_limit,
         expires_at = EXCLUDED.expires_at,
         expired_notified = FALSE,
         granted_at = NOW()`,
    [userId, parsed.normalized, dailyLimit, expiresAt]
  );

  const formattedExpires = formatDhakaDateTime(expiresAt) ?? expiresAt.toISOString();
  await pushInboxMessage({
    userId,
    type: 'premium_granted',
    params: {
      duration: parsed.normalized,
      expiresAt: formattedExpires,
      dailyLimit,
    },
  });
  await logActivity(req.auth!.userId, 'add_premium', userId, {
    duration: parsed.normalized,
    dailyLimit,
  });

  const u = userRes.rows[0];
  res.json({
    ok: true,
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: Boolean(u.banned),
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
    duration: parsed.normalized,
    expiresAt: formattedExpires,
    dailyLimit,
  });
});

adminRouter.delete('/premium/:userId', async (req, res) => {
  const userId = req.params.userId.trim();
  const del = await pool.query('DELETE FROM premium_users WHERE user_id = $1 RETURNING user_id', [userId]);
  if ((del.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'Premium user not found.');
    return;
  }

  await pushInboxMessage({
    userId,
    type: 'premium_removed',
    params: {},
  });
  await logActivity(req.auth!.userId, 'remove_premium', userId);
  res.json({ ok: true });
});

// --- Database Connect, Backup & Restore ---
adminRouter.get('/database/status', async (_req, res) => {
  try {
    const info = await getDatabaseHealth();
    res.json(info);
  } catch (err) {
    sendError(res, 500, 'DB_ERROR', err instanceof Error ? err.message : 'Database connection failed.');
  }
});

adminRouter.post('/database/connect', async (req, res) => {
  try {
    await runMigrations();
    await bootstrapRootAdmins();
    const info = await getDatabaseHealth();
    await logActivity(req.auth!.userId, 'connect_database', null, {
      databaseName: info.databaseName,
      latencyMs: info.latencyMs,
    });
    res.json(info);
  } catch (err) {
    sendError(res, 500, 'DB_ERROR', err instanceof Error ? err.message : 'Could not connect to database.');
  }
});

adminRouter.post('/database/connect-custom', async (req, res) => {
  try {
    const info = await connectCustomDatabase(req.body ?? {});
    await logActivity(req.auth!.userId, 'connect_custom_database', null, {
      databaseName: info.databaseName,
      latencyMs: info.latencyMs,
    });
    res.json(info);
  } catch (err) {
    sendError(res, 400, 'DB_CONNECT_ERROR', err instanceof Error ? err.message : 'Could not connect to new database.');
  }
});

adminRouter.get('/database/backup', async (req, res) => {
  try {
    const payload = await exportDatabaseBackup();
    await logActivity(req.auth!.userId, 'backup_database', null, {
      users: payload.tables.users.length,
      jobs: payload.tables.check_jobs.length,
    });
    res.setHeader('Content-Type', 'application/json; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="wa_checker_backup.json"');
    res.send(JSON.stringify(payload, null, 2));
  } catch (err) {
    sendError(res, 500, 'DB_ERROR', err instanceof Error ? err.message : 'Backup failed.');
  }
});

adminRouter.post('/database/restore', async (req, res) => {
  try {
    const summary = await restoreDatabaseBackup(req.body);
    await logActivity(req.auth!.userId, 'restore_database', null, summary);
    res.json({ ok: true, ...summary });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Restore failed.';
    if (msg === 'INVALID_BACKUP_FORMAT') {
      sendError(res, 400, 'BAD_INPUT', 'Invalid backup JSON file format.');
      return;
    }
    sendError(res, 500, 'DB_ERROR', msg);
  }
});

// --- Support Chat (Admin can send .txt file or text; users are text-only) ---
adminRouter.get('/support/threads', async (_req, res) => {
  const rows = await pool.query(`
    SELECT
      u.id AS user_id,
      u.username,
      u.email,
      latest.text AS last_message,
      latest.file_name AS last_file_name,
      latest.sender_role AS last_sender_role,
      latest.created_at AS last_message_at,
      COALESCE(unread.cnt, 0)::int AS unread_count
    FROM users u
    JOIN LATERAL (
      SELECT text, file_name, sender_role, created_at
      FROM support_messages sm
      WHERE sm.user_id = u.id
      ORDER BY sm.created_at DESC
      LIMIT 1
    ) latest ON TRUE
    LEFT JOIN LATERAL (
      SELECT COUNT(*)::int AS cnt
      FROM support_messages sm2
      WHERE sm2.user_id = u.id AND sm2.sender_role = 'user' AND sm2.read_by_admin = FALSE
    ) unread ON TRUE
    ORDER BY latest.created_at DESC
    LIMIT 100
  `);

  res.json(
    rows.rows.map((r) => {
      const txt = String(r.last_message ?? '').trim();
      const fname = r.last_file_name ? String(r.last_file_name) : '';
      const preview = txt || (fname ? `[TXT] ${fname}` : '');
      return {
        userId: String(r.user_id),
        username: String(r.username),
        email: String(r.email),
        lastMessage: preview,
        lastSenderRole: String(r.last_sender_role ?? 'user'),
        lastMessageAt: formatDhakaDateTime(r.last_message_at),
        unreadCount: Number(r.unread_count ?? 0),
      };
    })
  );
});

adminRouter.get('/support/:userId/messages', async (req, res) => {
  const userId = req.params.userId.trim();
  const userRes = await pool.query(
    'SELECT id, username, email, banned, joined_at FROM users WHERE id = $1',
    [userId]
  );
  if ((userRes.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  await pool.query(
    "UPDATE support_messages SET read_by_admin = TRUE WHERE user_id = $1 AND sender_role = 'user' AND read_by_admin = FALSE",
    [userId]
  );

  const msgRes = await pool.query(
    `SELECT id, user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user, created_at
     FROM support_messages
     WHERE user_id = $1
     ORDER BY created_at ASC
     LIMIT 300`,
    [userId]
  );

  const u = userRes.rows[0];
  res.json({
    user: {
      id: String(u.id),
      username: String(u.username),
      email: String(u.email),
      banned: Boolean(u.banned),
      joinedAt: formatDhakaDateTime(u.joined_at),
    },
    messages: msgRes.rows.map((r) => ({
      id: String(r.id),
      userId: String(r.user_id),
      senderRole: String(r.sender_role),
      senderAdminId: r.sender_admin_id ? String(r.sender_admin_id) : null,
      text: String(r.text ?? ''),
      fileUrl: r.file_url ? String(r.file_url) : null,
      fileName: r.file_name ? String(r.file_name) : null,
      readByAdmin: Boolean(r.read_by_admin),
      readByUser: Boolean(r.read_by_user),
      createdAt: formatDhakaDateTime(r.created_at),
    })),
  });
});

adminRouter.post('/support/:userId/messages', mediaUpload.single('file'), async (req, res) => {
  const userId = req.params.userId.trim();
  const text = String(req.body?.text ?? '').trim();

  if (!text && !req.file) {
    sendError(res, 400, 'BAD_INPUT', 'Message text or a .txt file is required.');
    return;
  }
  if (text.length > 2000) {
    sendError(res, 400, 'BAD_INPUT', 'Message text must be 2000 characters or less.');
    return;
  }

  let fileUrl: string | null = null;
  let fileName: string | null = null;

  if (req.file) {
    const ext = path.extname(req.file.originalname || '').toLowerCase();
    const isTxtMime = (req.file.mimetype || '').toLowerCase().startsWith('text/plain');
    if (ext !== '.txt' && !isTxtMime) {
      sendError(res, 400, 'BAD_INPUT', 'Only .txt files can be attached in Support Chat.');
      return;
    }
    const cleanBase = path.basename(req.file.originalname || 'support_file.txt').replace(/[^A-Za-z0-9._-]/g, '_');
    const displayFileName = cleanBase.toLowerCase().endsWith('.txt') ? cleanBase : `${cleanBase}.txt`;
    const storedName = `support_${Date.now()}_${crypto.randomBytes(6).toString('hex')}.txt`;
    fs.mkdirSync(config.mediaDir, { recursive: true });
    fs.writeFileSync(path.join(config.mediaDir, storedName), req.file.buffer);
    fileUrl = `/media/${storedName}`;
    fileName = displayFileName;
  }

  const userExists = await pool.query('SELECT 1 FROM users WHERE id = $1', [userId]);
  if ((userExists.rowCount ?? 0) === 0) {
    sendError(res, 404, 'NOT_FOUND', 'User not found.');
    return;
  }

  const inserted = await pool.query(
    `INSERT INTO support_messages (user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user)
     VALUES ($1, 'admin', $2, $3, $4, $5, TRUE, FALSE)
     RETURNING id, user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user, created_at`,
    [userId, req.auth!.userId, text, fileUrl, fileName]
  );
  const r = inserted.rows[0];
  const dto = {
    id: String(r.id),
    userId: String(r.user_id),
    senderRole: String(r.sender_role),
    senderAdminId: r.sender_admin_id ? String(r.sender_admin_id) : null,
    text: String(r.text ?? ''),
    fileUrl: r.file_url ? String(r.file_url) : null,
    fileName: r.file_name ? String(r.file_name) : null,
    readByAdmin: Boolean(r.read_by_admin),
    readByUser: Boolean(r.read_by_user),
    createdAt: formatDhakaDateTime(r.created_at),
  };

  emitToUser(userId, 'support_message', dto);
  emitToAdmins('support_message', dto);
  await logActivity(req.auth!.userId, 'support_reply', userId, { hasFile: Boolean(fileUrl) });
  res.status(201).json(dto);
});
