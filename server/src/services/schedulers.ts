import { pool } from '../db.js';
import { dhakaHourNow } from '../utils/parsers.js';
import { isWaConnected } from '../whatsapp.js';
import { pushInboxMessage } from './inboxService.js';

let lastDailyReportDate = '';

async function checkExpiredPremiums(): Promise<void> {
  const expiredRes = await pool.query(
    `SELECT p.user_id, p.duration, p.daily_limit, u.username, u.email
     FROM premium_users p
     JOIN users u ON u.id = p.user_id
     WHERE p.expires_at <= NOW() AND p.expired_notified = FALSE`
  );
  if ((expiredRes.rowCount ?? 0) === 0) return;

  const adminsRes = await pool.query('SELECT user_id FROM admins');
  const adminIds = adminsRes.rows.map((r) => String(r.user_id));

  for (const row of expiredRes.rows) {
    const userId = String(row.user_id);
    await pool.query('UPDATE premium_users SET expired_notified = TRUE WHERE user_id = $1', [userId]);

    await pushInboxMessage({
      userId,
      type: 'premium_expired',
      params: {},
    });

    for (const adminId of adminIds) {
      await pushInboxMessage({
        userId: adminId,
        type: 'premium_expired_admin',
        params: {
          userId,
          username: String(row.username),
          email: String(row.email),
          duration: String(row.duration),
          dailyLimit: Number(row.daily_limit),
        },
      });
    }
  }
}

async function processScheduledBroadcasts(): Promise<void> {
  const dueRes = await pool.query(
    `SELECT id, admin_id, text
     FROM scheduled_broadcasts
     WHERE status = 'pending' AND scheduled_at <= NOW()`
  );
  if ((dueRes.rowCount ?? 0) === 0) return;

  for (const b of dueRes.rows) {
    const id = String(b.id);
    const adminId = String(b.admin_id);
    const text = String(b.text);

    const targetsRes = await pool.query(
      'SELECT id FROM users WHERE banned = FALSE AND id <> $1',
      [adminId]
    );
    let sent = 0;
    let failed = 0;

    for (const u of targetsRes.rows) {
      try {
        await pushInboxMessage({
          userId: String(u.id),
          type: 'broadcast',
          text,
        });
        sent += 1;
      } catch {
        failed += 1;
      }
    }

    await pool.query(
      "UPDATE scheduled_broadcasts SET status = 'sent', sent_count = $1, failed_count = $2 WHERE id = $3",
      [sent, failed, id]
    );

    await pushInboxMessage({
      userId: adminId,
      type: 'scheduled_broadcast_done',
      params: { sent, failed },
    });
  }
}

async function checkDailyReport(): Promise<void> {
  const sRes = await pool.query('SELECT daily_report_enabled, daily_report_hour FROM settings WHERE id = 1');
  const enabled = Boolean(sRes.rows[0]?.daily_report_enabled);
  if (!enabled) return;

  const targetHour = Number(sRes.rows[0]?.daily_report_hour ?? 0);
  const now = dhakaHourNow();
  if (now.hour !== targetHour || lastDailyReportDate === now.dateKey) return;

  lastDailyReportDate = now.dateKey;

  const [usersStats, joinedToday, checksToday, topToday, adminsRes] = await Promise.all([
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
    pool.query(
      `SELECT u.username, u.id, COALESCE(SUM(j.done), 0)::int AS checks
       FROM check_jobs j
       JOIN users u ON u.id = j.user_id
       WHERE j.created_at >= (date_trunc('day', NOW() AT TIME ZONE 'Asia/Dhaka') AT TIME ZONE 'Asia/Dhaka')
       GROUP BY u.id, u.username
       ORDER BY checks DESC
       LIMIT 1`
    ),
    pool.query('SELECT user_id FROM admins'),
  ]);

  const u = usersStats.rows[0];
  const top = topToday.rows[0];
  const topLabel = top ? `${top.username} (#${top.id}) - ${top.checks}` : 'None';
  const waLabel = isWaConnected('shared') ? 'Connected' : 'Disconnected';
  const reportText = [
    `Date: ${now.dateKey}`,
    `Total Users: ${u.total}`,
    `Active: ${u.active}`,
    `Banned: ${u.banned}`,
    `Joined Today: ${joinedToday.rows[0]?.cnt ?? 0}`,
    `Total Checks Today: ${checksToday.rows[0]?.cnt ?? 0}`,
    `Top User Today: ${topLabel}`,
    `WhatsApp: ${waLabel}`,
  ].join('\n');

  for (const admin of adminsRes.rows) {
    await pushInboxMessage({
      userId: String(admin.user_id),
      type: 'daily_report',
      text: reportText,
    });
  }
}

export function startSchedulers(): void {
  setInterval(() => {
    void checkExpiredPremiums().catch((err) => console.error('Premium check error:', err));
  }, 10 * 60 * 1000);

  setInterval(() => {
    void processScheduledBroadcasts().catch((err) => console.error('Scheduled broadcast error:', err));
  }, 30 * 1000);

  setInterval(() => {
    void checkDailyReport().catch((err) => console.error('Daily report error:', err));
  }, 60 * 1000);
}
