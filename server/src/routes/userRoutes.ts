import { Router } from 'express';
import multer from 'multer';
import { enqueueCheckJob, getJobDetails, getUserDailyLimitInfo } from '../checkWorker.js';
import { pool } from '../db.js';
import { requireAuth, sendError } from '../middleware/auth.js';
import {
  formatDhakaDateTime,
  normalizePhoneForPairing,
  parseNumbersFromFile,
  parseNumbersFromText,
} from '../utils/parsers.js';
import {
  connectWhatsApp,
  disconnectWhatsApp,
  getWaStatus,
  resolveSessionKey,
} from '../whatsapp.js';
import { emitToAdmins, emitToUser } from '../ws.js';

export const userRouter = Router();
const upload = multer({ storage: multer.memoryStorage(), limits: { fileSize: 10 * 1024 * 1024 } });

userRouter.use(requireAuth);

userRouter.get('/me/limit', async (req, res) => {
  const auth = req.auth!;
  const info = await getUserDailyLimitInfo(auth.userId, auth.isAdmin);
  res.json({
    limit: info.limit,
    used: info.used,
    remaining: info.remaining,
    unlimited: info.unlimited,
    premium: info.premium
      ? {
          ...info.premium,
          expiresAt: formatDhakaDateTime(info.premium.expiresAt),
        }
      : null,
  });
});

userRouter.get('/me/results/last', async (req, res) => {
  const auth = req.auth!;
  const jobRes = await pool.query(
    `SELECT id, finished_at, created_at
     FROM check_jobs
     WHERE user_id = $1 AND status = 'done'
     ORDER BY finished_at DESC NULLS LAST, created_at DESC
     LIMIT 1`,
    [auth.userId]
  );

  if ((jobRes.rowCount ?? 0) === 0) {
    res.json({ checkedAt: null, hasWa: [], noWa: [], errors: [] });
    return;
  }

  const row = jobRes.rows[0];
  const details = await getJobDetails(String(row.id), auth.userId);
  res.json({
    checkedAt: formatDhakaDateTime(row.finished_at ?? row.created_at),
    hasWa: details?.hasWa ?? [],
    noWa: details?.noWa ?? [],
    errors: details?.errors ?? [],
  });
});

userRouter.get('/me/inbox', async (req, res) => {
  const auth = req.auth!;
  const list = await pool.query(
    `SELECT id, type, params, text, media_url, media_type, read, created_at
     FROM inbox_messages
     WHERE user_id = $1
     ORDER BY created_at DESC
     LIMIT 100`,
    [auth.userId]
  );

  res.json(
    list.rows.map((r) => ({
      id: String(r.id),
      type: String(r.type),
      params: (r.params as Record<string, unknown>) ?? {},
      text: (r.text as string | null) ?? null,
      mediaUrl: (r.media_url as string | null) ?? null,
      mediaType: (r.media_type as string | null) ?? null,
      createdAt: formatDhakaDateTime(r.created_at),
      read: Boolean(r.read),
    }))
  );
});

userRouter.post('/me/inbox/:id/read', async (req, res) => {
  const auth = req.auth!;
  await pool.query('UPDATE inbox_messages SET read = TRUE WHERE id = $1 AND user_id = $2', [
    req.params.id,
    auth.userId,
  ]);
  res.json({ ok: true });
});

userRouter.post('/checks', async (req, res) => {
  const auth = req.auth!;
  const rawText = String(req.body?.text ?? '');
  const numbers = parseNumbersFromText(rawText);
  if (numbers.length === 0) {
    sendError(res, 400, 'NO_VALID_NUMBERS', 'No valid number found.');
    return;
  }

  try {
    const result = await enqueueCheckJob(auth.userId, auth.isAdmin, numbers);
    res.json(result);
  } catch (err) {
    const e = err as { code?: string; status?: number; message?: string };
    sendError(res, e.status ?? 400, e.code ?? 'BAD_INPUT', e.message ?? 'Check failed.');
  }
});

userRouter.post('/checks/file', upload.single('file'), async (req, res) => {
  const auth = req.auth!;
  if (!req.file) {
    sendError(res, 400, 'BAD_INPUT', 'File is required.');
    return;
  }

  let numbers: string[];
  try {
    numbers = parseNumbersFromFile(req.file.buffer, req.file.originalname);
  } catch (err) {
    const msg = err instanceof Error ? err.message : '';
    if (msg === 'UNSUPPORTED_FILE_TYPE') {
      sendError(res, 400, 'BAD_INPUT', 'Please send a .txt, .xlsx, .xls, or .csv file.');
      return;
    }
    sendError(res, 400, 'BAD_INPUT', 'There was a problem processing the file.');
    return;
  }

  if (numbers.length === 0) {
    sendError(res, 400, 'NO_VALID_NUMBERS', 'No numbers found in the file.');
    return;
  }

  try {
    const result = await enqueueCheckJob(auth.userId, auth.isAdmin, numbers);
    res.json(result);
  } catch (err) {
    const e = err as { code?: string; status?: number; message?: string };
    sendError(res, e.status ?? 400, e.code ?? 'BAD_INPUT', e.message ?? 'Check failed.');
  }
});

userRouter.get('/checks/active', async (req, res) => {
  const auth = req.auth!;
  const rows = await pool.query(
    `SELECT id FROM check_jobs
     WHERE user_id = $1 AND status IN ('queued', 'running')
     ORDER BY created_at ASC`,
    [auth.userId]
  );
  const details = [];
  for (const r of rows.rows) {
    const d = await getJobDetails(String(r.id), auth.userId);
    if (d) details.push(d);
  }
  res.json(details);
});

userRouter.get('/checks/:id', async (req, res) => {
  const auth = req.auth!;
  const details = await getJobDetails(req.params.id, auth.userId);
  if (!details) {
    sendError(res, 404, 'NOT_FOUND', 'Check job not found.');
    return;
  }
  res.json(details);
});

userRouter.post('/wa/connect', async (req, res) => {
  const auth = req.auth!;
  const settingsRes = await pool.query('SELECT user_own_wa_mode FROM settings WHERE id = 1');
  const userOwnWaMode = Boolean(settingsRes.rows[0]?.user_own_wa_mode);

  if (!userOwnWaMode && !auth.isAdmin) {
    sendError(res, 403, 'FORBIDDEN', 'Only admin can connect WhatsApp in shared mode.');
    return;
  }

  const method = req.body?.method === 'pairing' ? 'pairing' : 'qr';
  const phone = req.body?.phone ? normalizePhoneForPairing(String(req.body.phone)) : undefined;

  if (method === 'pairing' && (!phone || phone.length < 7 || phone.length > 15)) {
    sendError(res, 400, 'BAD_INPUT', 'Phone number with country code must be 7 to 15 digits.');
    return;
  }

  const key = resolveSessionKey(auth.userId, auth.isAdmin, userOwnWaMode);
  const status = await connectWhatsApp(key, method, phone);
  if (status.error) {
    sendError(res, 400, 'BAD_INPUT', status.error);
    return;
  }
  res.json(status);
});

userRouter.get('/wa/status', async (req, res) => {
  const auth = req.auth!;
  const settingsRes = await pool.query('SELECT user_own_wa_mode FROM settings WHERE id = 1');
  const userOwnWaMode = Boolean(settingsRes.rows[0]?.user_own_wa_mode);
  const key = resolveSessionKey(auth.userId, auth.isAdmin, userOwnWaMode);
  res.json(getWaStatus(key));
});

userRouter.post('/wa/disconnect', async (req, res) => {
  const auth = req.auth!;
  const settingsRes = await pool.query('SELECT user_own_wa_mode FROM settings WHERE id = 1');
  const userOwnWaMode = Boolean(settingsRes.rows[0]?.user_own_wa_mode);

  if (!userOwnWaMode && !auth.isAdmin) {
    sendError(res, 403, 'FORBIDDEN', 'Only admin can disconnect WhatsApp in shared mode.');
    return;
  }

  const key = resolveSessionKey(auth.userId, auth.isAdmin, userOwnWaMode);
  await disconnectWhatsApp(key);
  res.json({ ok: true });
});

userRouter.get('/me/support/messages', async (req, res) => {
  const auth = req.auth!;
  const isPeek = req.query.peek === '1' || req.query.peek === 'true';
  if (!isPeek) {
    await pool.query(
      "UPDATE support_messages SET read_by_user = TRUE WHERE user_id = $1 AND sender_role = 'admin' AND read_by_user = FALSE",
      [auth.userId]
    );
  }
  const rows = await pool.query(
    `SELECT id, user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user, created_at
     FROM support_messages
     WHERE user_id = $1
     ORDER BY created_at ASC
     LIMIT 300`,
    [auth.userId]
  );

  res.json(
    rows.rows.map((r) => ({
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
    }))
  );
});

userRouter.post('/me/support/messages', async (req, res) => {
  const auth = req.auth!;
  const text = String(req.body?.text ?? '').trim();
  if (!text) {
    sendError(res, 400, 'BAD_INPUT', 'Message text is required.');
    return;
  }
  if (text.length > 2000) {
    sendError(res, 400, 'BAD_INPUT', 'Message text must be 2000 characters or less.');
    return;
  }

  const inserted = await pool.query(
    `INSERT INTO support_messages (user_id, sender_role, text, read_by_admin, read_by_user)
     VALUES ($1, 'user', $2, FALSE, TRUE)
     RETURNING id, user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user, created_at`,
    [auth.userId, text]
  );
  const r = inserted.rows[0];
  const dto = {
    id: String(r.id),
    userId: String(r.user_id),
    senderRole: String(r.sender_role),
    senderAdminId: null,
    text: String(r.text ?? ''),
    fileUrl: r.file_url ? String(r.file_url) : null,
    fileName: r.file_name ? String(r.file_name) : null,
    readByAdmin: Boolean(r.read_by_admin),
    readByUser: Boolean(r.read_by_user),
    createdAt: formatDhakaDateTime(r.created_at),
  };

  emitToAdmins('support_message', dto);
  emitToUser(auth.userId, 'support_message', dto);
  res.status(201).json(dto);
});
