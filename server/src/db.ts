import bcrypt from 'bcrypt';
import pg from 'pg';
import { config } from './config.js';

const { Pool } = pg;

const needsSsl =
  Boolean(config.databaseUrl) &&
  !config.databaseUrl.includes('.railway.internal') &&
  !config.databaseUrl.includes('localhost') &&
  !config.databaseUrl.includes('127.0.0.1');

export const pool = new Pool({
  connectionString: config.databaseUrl,
  ssl: needsSsl ? { rejectUnauthorized: false } : undefined,
});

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
