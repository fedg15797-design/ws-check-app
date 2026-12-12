import { pool } from './db.js';
import { checkSingleNumber, isWaConnected, resolveSessionKey } from './whatsapp.js';
import { emitToUser } from './ws.js';

const activeRunners = new Set<string>();

export interface EnqueueResult {
  jobId: string;
  status: 'queued' | 'running';
  total: number;
  found: number;
  queuePosition: number;
  notice: { type: string; params: Record<string, unknown> } | null;
}

export async function getUserDailyLimitInfo(userId: string, isAdmin: boolean): Promise<{
  limit: number;
  used: number;
  remaining: number;
  unlimited: boolean;
  premium: {
    active: boolean;
    duration: string;
    expiresAt: string;
    dailyLimit: number;
  } | null;
}> {
  const settingsRes = await pool.query('SELECT check_limit FROM settings WHERE id = 1');
  const rawLimit = Number(settingsRes.rows[0]?.check_limit ?? 0);

  const premRes = await pool.query(
    'SELECT duration, daily_limit, expires_at FROM premium_users WHERE user_id = $1',
    [userId]
  );
  const premRow = premRes.rows[0];
  const premActive = premRow ? new Date(premRow.expires_at).getTime() > Date.now() : false;
  const premium = premRow
    ? {
        active: premActive,
        duration: String(premRow.duration),
        expiresAt: new Date(premRow.expires_at).toISOString(),
        dailyLimit: Number(premRow.daily_limit),
      }
    : null;

  const usedRes = await pool.query(
    `SELECT COALESCE(SUM(total), 0)::int AS used
     FROM check_jobs
     WHERE user_id = $1
       AND created_at >= (date_trunc('day', NOW() AT TIME ZONE 'Asia/Dhaka') AT TIME ZONE 'Asia/Dhaka')`,
    [userId]
  );
  const used = Number(usedRes.rows[0]?.used ?? 0);

  if (isAdmin) {
    return { limit: 0, used, remaining: 999999, unlimited: true, premium };
  }

  if (premActive && premium) {
    if (premium.dailyLimit <= 0) {
      return { limit: 0, used, remaining: 999999, unlimited: true, premium };
    }
    const remaining = Math.max(0, premium.dailyLimit - used);
    return { limit: premium.dailyLimit, used, remaining, unlimited: false, premium };
  }

  if (rawLimit <= 0) {
    return { limit: 0, used, remaining: 999999, unlimited: true, premium };
  }

  const remaining = Math.max(0, rawLimit - used);
  return { limit: rawLimit, used, remaining, unlimited: false, premium };
}

export async function enqueueCheckJob(
  userId: string,
  isAdmin: boolean,
  numbers: string[]
): Promise<EnqueueResult> {
  const settingsRes = await pool.query('SELECT user_own_wa_mode FROM settings WHERE id = 1');
  const userOwnWaMode = Boolean(settingsRes.rows[0]?.user_own_wa_mode);
  const sessionKey = resolveSessionKey(userId, isAdmin, userOwnWaMode);

  if (!isWaConnected(sessionKey)) {
    throw Object.assign(new Error('WhatsApp is not connected.'), { code: 'WA_NOT_CONNECTED', status: 400 });
  }

  const limitInfo = await getUserDailyLimitInfo(userId, isAdmin);
  if (!limitInfo.unlimited && limitInfo.remaining <= 0) {
    throw Object.assign(new Error('Your daily limit is over!'), { code: 'LIMIT_REACHED', status: 429 });
  }

  let notice: { type: string; params: Record<string, unknown> } | null = null;
  let finalNumbers = numbers;

  if (!limitInfo.unlimited && numbers.length > limitInfo.remaining) {
    finalNumbers = numbers.slice(0, limitInfo.remaining);
    notice = {
      type: 'close_to_limit',
      params: { count: finalNumbers.length },
    };
  }

  const pendingRes = await pool.query(
    "SELECT COUNT(*)::int AS cnt FROM check_jobs WHERE user_id = $1 AND status IN ('queued', 'running')",
    [userId]
  );
  const activeCount = Number(pendingRes.rows[0]?.cnt ?? 0);
  const queuePosition = activeCount;
  if (activeCount > 0 && !notice) {
    notice = {
      type: 'queue_added',
      params: { count: finalNumbers.length },
    };
  }

  const insertJob = await pool.query(
    `INSERT INTO check_jobs (user_id, status, total)
     VALUES ($1, 'queued', $2)
     RETURNING id`,
    [userId, finalNumbers.length]
  );
  const jobId = String(insertJob.rows[0].id);

  if (finalNumbers.length > 0) {
    const values: unknown[] = [];
    const placeholders = finalNumbers.map((num, idx) => {
      const base = idx * 3;
      values.push(jobId, num, idx);
      return `($${base + 1}, $${base + 2}, $${base + 3})`;
    });
    await pool.query(
      `INSERT INTO job_numbers (job_id, phone_number, position) VALUES ${placeholders.join(', ')}`,
      values
    );
  }

  void processUserQueue(userId);

  return {
    jobId,
    status: activeCount > 0 ? 'queued' : 'running',
    total: finalNumbers.length,
    found: numbers.length,
    queuePosition,
    notice,
  };
}

export async function getJobDetails(jobId: string, userId?: string) {
  const jobRes = userId
    ? await pool.query('SELECT * FROM check_jobs WHERE id = $1 AND user_id = $2', [jobId, userId])
    : await pool.query('SELECT * FROM check_jobs WHERE id = $1', [jobId]);
  if ((jobRes.rowCount ?? 0) === 0) return null;

  const job = jobRes.rows[0];
  const numsRes = await pool.query(
    'SELECT phone_number, result FROM job_numbers WHERE job_id = $1 ORDER BY position ASC',
    [jobId]
  );

  const hasWa: string[] = [];
  const noWa: string[] = [];
  const errors: string[] = [];
  for (const row of numsRes.rows) {
    if (row.result === 'has_wa') hasWa.push(row.phone_number);
    else if (row.result === 'no_wa') noWa.push(row.phone_number);
    else if (row.result === 'error') errors.push(row.phone_number);
  }

  return {
    id: String(job.id),
    status: String(job.status),
    total: Number(job.total),
    done: Number(job.done),
    has: Number(job.has_count),
    no: Number(job.no_count),
    err: Number(job.err_count),
    hasWa,
    noWa,
    errors,
  };
}

export async function processUserQueue(userId: string): Promise<void> {
  if (activeRunners.has(userId)) return;
  activeRunners.add(userId);

  try {
    while (true) {
      const nextRes = await pool.query(
        `SELECT j.*, (a.user_id IS NOT NULL) AS is_admin
         FROM check_jobs j
         LEFT JOIN admins a ON a.user_id = j.user_id
         WHERE j.user_id = $1 AND j.status = 'queued'
         ORDER BY j.created_at ASC
         LIMIT 1`,
        [userId]
      );
      if ((nextRes.rowCount ?? 0) === 0) break;

      const job = nextRes.rows[0];
      const jobId = String(job.id);
      const isAdmin = Boolean(job.is_admin);

      await pool.query(
        "UPDATE check_jobs SET status = 'running', started_at = COALESCE(started_at, NOW()) WHERE id = $1",
        [jobId]
      );

      const initialSnapshot = await getJobDetails(jobId);
      if (initialSnapshot) {
        emitToUser(userId, 'check_progress', initialSnapshot);
      }

      const pendingNums = await pool.query(
        "SELECT id, phone_number FROM job_numbers WHERE job_id = $1 AND result = 'pending' ORDER BY position ASC",
        [jobId]
      );

      let done = Number(job.done ?? 0);
      let hasCount = Number(job.has_count ?? 0);
      let noCount = Number(job.no_count ?? 0);
      let errCount = Number(job.err_count ?? 0);

      for (let i = 0; i < pendingNums.rows.length; i++) {
        const row = pendingNums.rows[i];
        const settingsRes = await pool.query('SELECT delay_seconds, user_own_wa_mode FROM settings WHERE id = 1');
        const delayMs = Math.round(Number(settingsRes.rows[0]?.delay_seconds ?? 2.5) * 1000);
        const userOwnWaMode = Boolean(settingsRes.rows[0]?.user_own_wa_mode);
        const sessionKey = resolveSessionKey(userId, isAdmin, userOwnWaMode);

        const outcome = await checkSingleNumber(sessionKey, String(row.phone_number));
        await pool.query('UPDATE job_numbers SET result = $1, checked_at = NOW() WHERE id = $2', [
          outcome,
          row.id,
        ]);

        done += 1;
        if (outcome === 'has_wa') hasCount += 1;
        else if (outcome === 'no_wa') noCount += 1;
        else errCount += 1;

        await pool.query(
          'UPDATE check_jobs SET done = $1, has_count = $2, no_count = $3, err_count = $4 WHERE id = $5',
          [done, hasCount, noCount, errCount, jobId]
        );

        const snapshot = await getJobDetails(jobId);
        if (snapshot) {
          emitToUser(userId, 'check_progress', snapshot);
        }

        if (i < pendingNums.rows.length - 1 && delayMs > 0) {
          await new Promise((r) => setTimeout(r, delayMs));
        }
      }

      await pool.query(
        "UPDATE check_jobs SET status = 'done', finished_at = NOW() WHERE id = $1",
        [jobId]
      );

      await pool.query(
        `INSERT INTO check_history (user_id, job_id, total, has_count, no_count, err_count)
         VALUES ($1, $2, $3, $4, $5, $6)`,
        [userId, jobId, Number(job.total), hasCount, noCount, errCount]
      );

      // Keep last 50 history entries per user
      await pool.query(
        `DELETE FROM check_history
         WHERE user_id = $1
           AND id NOT IN (
             SELECT id FROM check_history WHERE user_id = $1 ORDER BY checked_at DESC LIMIT 50
           )`,
        [userId]
      );

      const finalSnapshot = await getJobDetails(jobId);
      if (finalSnapshot) {
        emitToUser(userId, 'check_done', finalSnapshot);
      }
    }
  } finally {
    activeRunners.delete(userId);
  }
}

export async function resumeUnfinishedJobs(): Promise<void> {
  await pool.query("UPDATE check_jobs SET status = 'queued' WHERE status = 'running'");
  const res = await pool.query("SELECT DISTINCT user_id FROM check_jobs WHERE status = 'queued'");
  for (const row of res.rows) {
    void processUserQueue(String(row.user_id));
  }
}
