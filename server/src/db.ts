import fs from 'node:fs';
import path from 'node:path';
import bcrypt from 'bcrypt';
import pg from 'pg';
import { config } from './config.js';

const { Pool } = pg;

function getOverrideDbFilePath(): string {
  return path.join(path.dirname(config.sessionDir), 'active_db_url.txt');
}

function resolveInitialDatabaseUrl(): string {
  try {
    const filePath = getOverrideDbFilePath();
    if (fs.existsSync(filePath)) {
      const saved = fs.readFileSync(filePath, 'utf8').trim();
      if (saved.startsWith('postgres://') || saved.startsWith('postgresql://')) {
        return saved;
      }
    }
  } catch {
    // ignore fs read errors
  }
  return config.databaseUrl;
}

function shouldUseSsl(url: string, explicitSsl?: boolean): boolean {
  if (typeof explicitSsl === 'boolean') return explicitSsl;
  return (
    Boolean(url) &&
    !url.includes('.railway.internal') &&
    !url.includes('localhost') &&
    !url.includes('127.0.0.1')
  );
}

function createPgPool(connectionString: string, explicitSsl?: boolean): pg.Pool {
  const needsSsl = shouldUseSsl(connectionString, explicitSsl);
  return new Pool({
    connectionString,
    connectionTimeoutMillis: 10_000,
    ssl: needsSsl ? { rejectUnauthorized: false } : undefined,
  });
}

export let pool: pg.Pool = createPgPool(resolveInitialDatabaseUrl());

export interface CustomDatabaseInput {
  connectionUrl?: string;
  host?: string;
  port?: number | string;
  database?: string;
  username?: string;
  password?: string;
  ssl?: boolean;
}

export function buildPostgresConnectionUrl(input: CustomDatabaseInput): string {
  const rawUrl = String(input.connectionUrl ?? '').trim();
  if (rawUrl) {
    if (!rawUrl.startsWith('postgres://') && !rawUrl.startsWith('postgresql://')) {
      throw new Error('Database URL must start with postgresql:// or postgres://');
    }
    return rawUrl;
  }

  const host = String(input.host ?? '').trim();
  const database = String(input.database ?? '').trim();
  const username = String(input.username ?? '').trim();
  const password = String(input.password ?? '');
  const portNum = Number(input.port ?? 5432) || 5432;

  if (!host || !database || !username || !password) {
    throw new Error('Provide either DATABASE_URL or Host, Database Name, Username, and Password.');
  }

  return `postgresql://${encodeURIComponent(username)}:${encodeURIComponent(password)}@${host}:${portNum}/${encodeURIComponent(database)}`;
}

export async function connectCustomDatabase(input: CustomDatabaseInput): Promise<DatabaseStatusInfo> {
  const url = buildPostgresConnectionUrl(input);
  const candidate = createPgPool(url, input.ssl);

  try {
    await candidate.query('SELECT 1');
  } catch (err) {
    await candidate.end().catch(() => {});
    throw err;
  }

  const previousPool = pool;
  pool = candidate;
  void previousPool.end().catch(() => {});

  try {
    const filePath = getOverrideDbFilePath();
    fs.mkdirSync(path.dirname(filePath), { recursive: true });
    fs.writeFileSync(filePath, url, 'utf8');
  } catch {
    // ignore persistence errors on read-only environments
  }

  await runMigrations();
  await bootstrapRootAdmins();
  return await getDatabaseHealth();
}

export async function runMigrations(): Promise<void> {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS users (
      id VARCHAR(9) PRIMARY KEY CHECK (id ~ '^[0-9]{9}$'),
      username VARCHAR(20) NOT NULL,
      email VARCHAR(255) NOT NULL,
      password_hash TEXT NOT NULL,
      banned BOOLEAN NOT NULL DEFAULT FALSE,
      joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username_ci ON users (LOWER(username));
    CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email_ci ON users (LOWER(email));
    CREATE INDEX IF NOT EXISTS idx_users_banned ON users (banned);
    CREATE INDEX IF NOT EXISTS idx_users_joined_at ON users (joined_at DESC);

    CREATE TABLE IF NOT EXISTS admins (
      user_id VARCHAR(9) PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
      is_root BOOLEAN NOT NULL DEFAULT FALSE,
      added_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    CREATE TABLE IF NOT EXISTS settings (
      id INTEGER PRIMARY KEY DEFAULT 1 CHECK (id = 1),
      delay_seconds NUMERIC(4,1) NOT NULL DEFAULT 2.5 CHECK (delay_seconds >= 0.5 AND delay_seconds <= 30.0),
      check_limit INTEGER NOT NULL DEFAULT 0 CHECK (check_limit >= 0),
      welcome_message TEXT,
      pin_message TEXT,
      daily_report_enabled BOOLEAN NOT NULL DEFAULT FALSE,
      daily_report_hour SMALLINT NOT NULL DEFAULT 0 CHECK (daily_report_hour BETWEEN 0 AND 23),
      user_own_wa_mode BOOLEAN NOT NULL DEFAULT FALSE,
      maintenance BOOLEAN NOT NULL DEFAULT FALSE,
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    INSERT INTO settings (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

    CREATE TABLE IF NOT EXISTS premium_users (
      user_id VARCHAR(9) PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
      duration TEXT NOT NULL,
      daily_limit INTEGER NOT NULL CHECK (daily_limit >= 1),
      expires_at TIMESTAMPTZ NOT NULL,
      expired_notified BOOLEAN NOT NULL DEFAULT FALSE,
      granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_premium_expires_active ON premium_users (expires_at) WHERE expired_notified = FALSE;

    CREATE TABLE IF NOT EXISTS check_jobs (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      user_id VARCHAR(9) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      status TEXT NOT NULL DEFAULT 'queued' CHECK (status IN ('queued', 'running', 'done', 'failed')),
      total INTEGER NOT NULL DEFAULT 0,
      done INTEGER NOT NULL DEFAULT 0,
      has_count INTEGER NOT NULL DEFAULT 0,
      no_count INTEGER NOT NULL DEFAULT 0,
      err_count INTEGER NOT NULL DEFAULT 0,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      started_at TIMESTAMPTZ,
      finished_at TIMESTAMPTZ
    );
    CREATE INDEX IF NOT EXISTS idx_check_jobs_user_created ON check_jobs (user_id, created_at DESC);
    CREATE INDEX IF NOT EXISTS idx_check_jobs_status_created ON check_jobs (status, created_at ASC);

    CREATE TABLE IF NOT EXISTS job_numbers (
      id BIGSERIAL PRIMARY KEY,
      job_id UUID NOT NULL REFERENCES check_jobs(id) ON DELETE CASCADE,
      phone_number VARCHAR(16) NOT NULL,
      position INTEGER NOT NULL,
      result TEXT NOT NULL DEFAULT 'pending' CHECK (result IN ('pending', 'has_wa', 'no_wa', 'error')),
      checked_at TIMESTAMPTZ
    );
    CREATE INDEX IF NOT EXISTS idx_job_numbers_job_pos ON job_numbers (job_id, position);
    CREATE INDEX IF NOT EXISTS idx_job_numbers_job_result ON job_numbers (job_id, result);

    CREATE TABLE IF NOT EXISTS check_history (
      id BIGSERIAL PRIMARY KEY,
      user_id VARCHAR(9) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      job_id UUID REFERENCES check_jobs(id) ON DELETE SET NULL,
      total INTEGER NOT NULL DEFAULT 0,
      has_count INTEGER NOT NULL DEFAULT 0,
      no_count INTEGER NOT NULL DEFAULT 0,
      err_count INTEGER NOT NULL DEFAULT 0,
      checked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_check_history_user_time ON check_history (user_id, checked_at DESC);
    CREATE INDEX IF NOT EXISTS idx_check_history_checked_at ON check_history (checked_at DESC);

    CREATE TABLE IF NOT EXISTS inbox_messages (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      user_id VARCHAR(9) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      type TEXT NOT NULL,
      params JSONB NOT NULL DEFAULT '{}'::jsonb,
      text TEXT,
      media_url TEXT,
      media_type TEXT,
      read BOOLEAN NOT NULL DEFAULT FALSE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_inbox_user_created ON inbox_messages (user_id, created_at DESC);
    CREATE INDEX IF NOT EXISTS idx_inbox_user_unread ON inbox_messages (user_id, read) WHERE read = FALSE;

    CREATE TABLE IF NOT EXISTS scheduled_broadcasts (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      admin_id VARCHAR(9) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      text TEXT NOT NULL,
      scheduled_at TIMESTAMPTZ NOT NULL,
      status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'sent', 'failed', 'cancelled')),
      sent_count INTEGER NOT NULL DEFAULT 0,
      failed_count INTEGER NOT NULL DEFAULT 0,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_sched_broadcast_pending ON scheduled_broadcasts (scheduled_at) WHERE status = 'pending';

    CREATE TABLE IF NOT EXISTS activity_log (
      id BIGSERIAL PRIMARY KEY,
      admin_id VARCHAR(9) REFERENCES users(id) ON DELETE SET NULL,
      action TEXT NOT NULL,
      target_user_id VARCHAR(9),
      details JSONB NOT NULL DEFAULT '{}'::jsonb,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS idx_activity_log_created ON activity_log (created_at DESC);

    CREATE TABLE IF NOT EXISTS support_messages (
      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
      user_id VARCHAR(9) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      sender_role TEXT NOT NULL CHECK (sender_role IN ('user', 'admin')),
      sender_admin_id VARCHAR(9) REFERENCES users(id) ON DELETE SET NULL,
      text TEXT NOT NULL DEFAULT '',
      file_url TEXT,
      file_name TEXT,
      read_by_admin BOOLEAN NOT NULL DEFAULT FALSE,
      read_by_user BOOLEAN NOT NULL DEFAULT FALSE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    ALTER TABLE support_messages ADD COLUMN IF NOT EXISTS file_url TEXT;
    ALTER TABLE support_messages ADD COLUMN IF NOT EXISTS file_name TEXT;
    CREATE INDEX IF NOT EXISTS idx_support_user_created ON support_messages (user_id, created_at ASC);
    CREATE INDEX IF NOT EXISTS idx_support_unread_admin ON support_messages (user_id) WHERE sender_role = 'user' AND read_by_admin = FALSE;
  `);
}

export async function generateUniqueUserId(): Promise<string> {
  for (let i = 0; i < 20; i++) {
    const id = String(Math.floor(100000000 + Math.random() * 900000000));
    const existing = await pool.query('SELECT 1 FROM users WHERE id = $1', [id]);
    if (existing.rowCount === 0) return id;
  }
  throw new Error('Could not generate unique 9-digit user ID');
}

export function isProtectedRootAdmin(email?: string | null, username?: string | null): boolean {
  const e = (email ?? '').trim().toLowerCase();
  const u = (username ?? '').trim().toLowerCase();
  if (e === 'limonff908070@gmail.com') return true;
  return config.rootAdmins.some(
    (r) => (e && r.email.toLowerCase() === e) || (u && r.username.toLowerCase() === u)
  );
}

export async function bootstrapRootAdmins(): Promise<void> {
  // Always ensure permanent root admin cannot be banned or demoted if present
  await pool.query(
    `UPDATE users SET banned = FALSE WHERE LOWER(email) = 'limonff908070@gmail.com'`
  );
  await pool.query(
    `INSERT INTO admins (user_id, is_root)
     SELECT id, TRUE FROM users WHERE LOWER(email) = 'limonff908070@gmail.com'
     ON CONFLICT (user_id) DO UPDATE SET is_root = TRUE`
  );

  if (!config.rootAdminPassword || config.rootAdmins.length === 0) return;

  const passwordHash = await bcrypt.hash(config.rootAdminPassword, 10);

  for (const root of config.rootAdmins) {
    const existing = await pool.query(
      'SELECT id FROM users WHERE LOWER(username) = LOWER($1) OR LOWER(email) = LOWER($2) LIMIT 1',
      [root.username, root.email]
    );

    let userId: string;
    if ((existing.rowCount ?? 0) > 0) {
      userId = existing.rows[0].id as string;
      await pool.query(
        'UPDATE users SET username = $1, email = $2, password_hash = $3, banned = FALSE WHERE id = $4',
        [root.username, root.email, passwordHash, userId]
      );
    } else {
      userId = await generateUniqueUserId();
      await pool.query(
        'INSERT INTO users (id, username, email, password_hash) VALUES ($1, $2, $3, $4)',
        [userId, root.username, root.email, passwordHash]
      );
    }

    await pool.query(
      `INSERT INTO admins (user_id, is_root) VALUES ($1, TRUE)
       ON CONFLICT (user_id) DO UPDATE SET is_root = TRUE`,
      [userId]
    );
  }
}

export async function logActivity(
  adminId: string | null,
  action: string,
  targetUserId: string | null = null,
  details: Record<string, unknown> = {}
): Promise<void> {
  await pool.query(
    'INSERT INTO activity_log (admin_id, action, target_user_id, details) VALUES ($1, $2, $3, $4)',
    [adminId, action, targetUserId, JSON.stringify(details)]
  );
  await pool.query(
    `DELETE FROM activity_log WHERE id NOT IN (
       SELECT id FROM activity_log ORDER BY created_at DESC LIMIT 200
     )`
  );
}

export interface DatabaseStatusInfo {
  connected: boolean;
  databaseName: string;
  serverVersion: string;
  latencyMs: number;
  checkedAt: string;
  tables: {
    users: number;
    admins: number;
    premiumUsers: number;
    checkJobs: number;
    checkHistory: number;
    inboxMessages: number;
    supportMessages: number;
    scheduledBroadcasts: number;
  };
}

export async function getDatabaseHealth(): Promise<DatabaseStatusInfo> {
  const start = Date.now();
  const metaRes = await pool.query(
    `SELECT current_database() AS db_name, split_part(version(), ' ', 2) AS pg_version`
  );
  const latencyMs = Math.max(1, Date.now() - start);
  const countsRes = await pool.query(`
    SELECT
      (SELECT COUNT(*)::int FROM users) AS users,
      (SELECT COUNT(*)::int FROM admins) AS admins,
      (SELECT COUNT(*)::int FROM premium_users) AS premium_users,
      (SELECT COUNT(*)::int FROM check_jobs) AS check_jobs,
      (SELECT COUNT(*)::int FROM check_history) AS check_history,
      (SELECT COUNT(*)::int FROM inbox_messages) AS inbox_messages,
      (SELECT COUNT(*)::int FROM support_messages) AS support_messages,
      (SELECT COUNT(*)::int FROM scheduled_broadcasts) AS scheduled_broadcasts
  `);
  const c = countsRes.rows[0];
  return {
    connected: true,
    databaseName: String(metaRes.rows[0]?.db_name ?? 'postgresql'),
    serverVersion: `PostgreSQL ${String(metaRes.rows[0]?.pg_version ?? '')}`.trim(),
    latencyMs,
    checkedAt: new Date().toISOString(),
    tables: {
      users: Number(c.users ?? 0),
      admins: Number(c.admins ?? 0),
      premiumUsers: Number(c.premium_users ?? 0),
      checkJobs: Number(c.check_jobs ?? 0),
      checkHistory: Number(c.check_history ?? 0),
      inboxMessages: Number(c.inbox_messages ?? 0),
      supportMessages: Number(c.support_messages ?? 0),
      scheduledBroadcasts: Number(c.scheduled_broadcasts ?? 0),
    },
  };
}

export interface DatabaseBackupPayload {
  version: number;
  exportedAt: string;
  tables: {
    users: Record<string, unknown>[];
    admins: Record<string, unknown>[];
    settings: Record<string, unknown>[];
    premium_users: Record<string, unknown>[];
    check_jobs: Record<string, unknown>[];
    job_numbers: Record<string, unknown>[];
    check_history: Record<string, unknown>[];
    inbox_messages: Record<string, unknown>[];
    scheduled_broadcasts: Record<string, unknown>[];
    support_messages: Record<string, unknown>[];
    activity_log: Record<string, unknown>[];
  };
}

export async function exportDatabaseBackup(): Promise<DatabaseBackupPayload> {
  const [
    users,
    admins,
    settings,
    premiumUsers,
    checkJobs,
    jobNumbers,
    checkHistory,
    inboxMessages,
    scheduledBroadcasts,
    supportMessages,
    activityLog,
  ] = await Promise.all([
    pool.query('SELECT id, username, email, password_hash, banned, joined_at FROM users ORDER BY joined_at ASC'),
    pool.query('SELECT user_id, is_root, added_at FROM admins ORDER BY added_at ASC'),
    pool.query('SELECT * FROM settings ORDER BY id ASC'),
    pool.query('SELECT * FROM premium_users ORDER BY granted_at ASC'),
    pool.query('SELECT * FROM check_jobs ORDER BY created_at ASC'),
    pool.query('SELECT * FROM job_numbers ORDER BY id ASC'),
    pool.query('SELECT * FROM check_history ORDER BY id ASC'),
    pool.query('SELECT * FROM inbox_messages ORDER BY created_at ASC'),
    pool.query('SELECT * FROM scheduled_broadcasts ORDER BY created_at ASC'),
    pool.query('SELECT * FROM support_messages ORDER BY created_at ASC'),
    pool.query('SELECT * FROM activity_log ORDER BY id ASC'),
  ]);

  return {
    version: 1,
    exportedAt: new Date().toISOString(),
    tables: {
      users: users.rows,
      admins: admins.rows,
      settings: settings.rows,
      premium_users: premiumUsers.rows,
      check_jobs: checkJobs.rows,
      job_numbers: jobNumbers.rows,
      check_history: checkHistory.rows,
      inbox_messages: inboxMessages.rows,
      scheduled_broadcasts: scheduledBroadcasts.rows,
      support_messages: supportMessages.rows,
      activity_log: activityLog.rows,
    },
  };
}

export async function restoreDatabaseBackup(payload: unknown): Promise<{
  restoredUsers: number;
  restoredJobs: number;
  restoredMessages: number;
}> {
  if (!payload || typeof payload !== 'object' || !('tables' in payload)) {
    throw new Error('INVALID_BACKUP_FORMAT');
  }
  const t = (payload as DatabaseBackupPayload).tables;
  if (!t || !Array.isArray(t.users) || !Array.isArray(t.admins)) {
    throw new Error('INVALID_BACKUP_FORMAT');
  }

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    await client.query(`
      TRUNCATE TABLE
        support_messages,
        activity_log,
        scheduled_broadcasts,
        inbox_messages,
        check_history,
        job_numbers,
        check_jobs,
        premium_users,
        admins,
        users
      RESTART IDENTITY CASCADE
    `);

    for (const u of t.users) {
      await client.query(
        `INSERT INTO users (id, username, email, password_hash, banned, joined_at)
         VALUES ($1, $2, $3, $4, $5, $6)
         ON CONFLICT (id) DO NOTHING`,
        [u.id, u.username, u.email, u.password_hash, Boolean(u.banned), u.joined_at ?? new Date().toISOString()]
      );
    }

    for (const a of t.admins) {
      await client.query(
        `INSERT INTO admins (user_id, is_root, added_at)
         VALUES ($1, $2, $3)
         ON CONFLICT (user_id) DO NOTHING`,
        [a.user_id, Boolean(a.is_root), a.added_at ?? new Date().toISOString()]
      );
    }

    if (Array.isArray(t.settings) && t.settings.length > 0) {
      const s = t.settings[0];
      await client.query(
        `INSERT INTO settings (id, delay_seconds, check_limit, welcome_message, pin_message, daily_report_enabled, daily_report_hour, user_own_wa_mode, maintenance, updated_at)
         VALUES (1, $1, $2, $3, $4, $5, $6, $7, $8, $9)
         ON CONFLICT (id) DO UPDATE SET
           delay_seconds = EXCLUDED.delay_seconds,
           check_limit = EXCLUDED.check_limit,
           welcome_message = EXCLUDED.welcome_message,
           pin_message = EXCLUDED.pin_message,
           daily_report_enabled = EXCLUDED.daily_report_enabled,
           daily_report_hour = EXCLUDED.daily_report_hour,
           user_own_wa_mode = EXCLUDED.user_own_wa_mode,
           maintenance = EXCLUDED.maintenance,
           updated_at = EXCLUDED.updated_at`,
        [
          Number(s.delay_seconds ?? 2.5),
          Number(s.check_limit ?? 0),
          s.welcome_message ?? null,
          s.pin_message ?? null,
          Boolean(s.daily_report_enabled),
          Number(s.daily_report_hour ?? 0),
          Boolean(s.user_own_wa_mode),
          Boolean(s.maintenance),
          s.updated_at ?? new Date().toISOString(),
        ]
      );
    }

    if (Array.isArray(t.premium_users)) {
      for (const p of t.premium_users) {
        await client.query(
          `INSERT INTO premium_users (user_id, duration, daily_limit, expires_at, expired_notified, granted_at)
           VALUES ($1, $2, $3, $4, $5, $6)
           ON CONFLICT (user_id) DO NOTHING`,
          [p.user_id, p.duration, Number(p.daily_limit ?? 100), p.expires_at, Boolean(p.expired_notified), p.granted_at ?? new Date().toISOString()]
        );
      }
    }

    const jobs = Array.isArray(t.check_jobs) ? t.check_jobs : [];
    for (const j of jobs) {
      await client.query(
        `INSERT INTO check_jobs (id, user_id, status, total, done, has_count, no_count, err_count, created_at, started_at, finished_at)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
         ON CONFLICT (id) DO NOTHING`,
        [
          j.id,
          j.user_id,
          j.status ?? 'done',
          Number(j.total ?? 0),
          Number(j.done ?? 0),
          Number(j.has_count ?? 0),
          Number(j.no_count ?? 0),
          Number(j.err_count ?? 0),
          j.created_at ?? new Date().toISOString(),
          j.started_at ?? null,
          j.finished_at ?? null,
        ]
      );
    }

    if (Array.isArray(t.job_numbers)) {
      for (const n of t.job_numbers) {
        await client.query(
          `INSERT INTO job_numbers (id, job_id, phone_number, position, result, checked_at)
           VALUES ($1, $2, $3, $4, $5, $6)
           ON CONFLICT (id) DO NOTHING`,
          [n.id, n.job_id, n.phone_number, Number(n.position ?? 0), n.result ?? 'pending', n.checked_at ?? null]
        );
      }
    }

    if (Array.isArray(t.check_history)) {
      for (const h of t.check_history) {
        await client.query(
          `INSERT INTO check_history (id, user_id, job_id, total, has_count, no_count, err_count, checked_at)
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
           ON CONFLICT (id) DO NOTHING`,
          [h.id, h.user_id, h.job_id ?? null, Number(h.total ?? 0), Number(h.has_count ?? 0), Number(h.no_count ?? 0), Number(h.err_count ?? 0), h.checked_at ?? new Date().toISOString()]
        );
      }
    }

    const inboxRows = Array.isArray(t.inbox_messages) ? t.inbox_messages : [];
    for (const m of inboxRows) {
      await client.query(
        `INSERT INTO inbox_messages (id, user_id, type, params, text, media_url, media_type, read, created_at)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)
         ON CONFLICT (id) DO NOTHING`,
        [m.id, m.user_id, m.type, JSON.stringify(m.params ?? {}), m.text ?? null, m.media_url ?? null, m.media_type ?? null, Boolean(m.read), m.created_at ?? new Date().toISOString()]
      );
    }

    if (Array.isArray(t.scheduled_broadcasts)) {
      for (const sb of t.scheduled_broadcasts) {
        await client.query(
          `INSERT INTO scheduled_broadcasts (id, admin_id, text, scheduled_at, status, sent_count, failed_count, created_at)
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
           ON CONFLICT (id) DO NOTHING`,
          [sb.id, sb.admin_id, sb.text, sb.scheduled_at, sb.status ?? 'pending', Number(sb.sent_count ?? 0), Number(sb.failed_count ?? 0), sb.created_at ?? new Date().toISOString()]
        );
      }
    }

    const supportRows = Array.isArray(t.support_messages) ? t.support_messages : [];
    for (const sm of supportRows) {
      await client.query(
        `INSERT INTO support_messages (id, user_id, sender_role, sender_admin_id, text, file_url, file_name, read_by_admin, read_by_user, created_at)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
         ON CONFLICT (id) DO NOTHING`,
        [
          sm.id,
          sm.user_id,
          sm.sender_role,
          sm.sender_admin_id ?? null,
          sm.text ?? '',
          sm.file_url ?? null,
          sm.file_name ?? null,
          Boolean(sm.read_by_admin),
          Boolean(sm.read_by_user),
          sm.created_at ?? new Date().toISOString(),
        ]
      );
    }

    if (Array.isArray(t.activity_log)) {
      for (const al of t.activity_log) {
        await client.query(
          `INSERT INTO activity_log (id, admin_id, action, target_user_id, details, created_at)
           VALUES ($1, $2, $3, $4, $5, $6)
           ON CONFLICT (id) DO NOTHING`,
          [al.id, al.admin_id ?? null, al.action, al.target_user_id ?? null, JSON.stringify(al.details ?? {}), al.created_at ?? new Date().toISOString()]
        );
      }
    }

    // Sync serial sequences
    await client.query(`SELECT setval(pg_get_serial_sequence('job_numbers', 'id'), COALESCE((SELECT MAX(id) FROM job_numbers), 1), true)`);
    await client.query(`SELECT setval(pg_get_serial_sequence('check_history', 'id'), COALESCE((SELECT MAX(id) FROM check_history), 1), true)`);
    await client.query(`SELECT setval(pg_get_serial_sequence('activity_log', 'id'), COALESCE((SELECT MAX(id) FROM activity_log), 1), true)`);

    await client.query('COMMIT');

    await bootstrapRootAdmins();

    return {
      restoredUsers: t.users.length,
      restoredJobs: jobs.length,
      restoredMessages: inboxRows.length + supportRows.length,
    };
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  } finally {
    client.release();
  }
}
