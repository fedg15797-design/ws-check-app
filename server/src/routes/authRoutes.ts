import bcrypt from 'bcrypt';
import { Router } from 'express';
import { config } from '../config.js';
import { generateUniqueUserId, pool } from '../db.js';
import {
  checkLoginRateLimit,
  requireAuth,
  resetLoginRateLimit,
  sendError,
  signToken,
} from '../middleware/auth.js';
import { formatDhakaDateTime } from '../utils/parsers.js';

export const authRouter = Router();

authRouter.post('/register', async (req, res) => {
  try {
    const username = String(req.body?.username ?? '').trim();
    const email = String(req.body?.email ?? '').trim();
    const password = String(req.body?.password ?? '');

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

    const reservedUsername = config.rootAdmins.some(
      (r) => r.username.toLowerCase() === username.toLowerCase()
    );
    const reservedEmail = config.rootAdmins.some(
      (r) => r.email.toLowerCase() === email.toLowerCase()
    );

    if (reservedUsername) {
      sendError(res, 409, 'USERNAME_TAKEN', 'Username is already taken.');
      return;
    }
    if (reservedEmail) {
      sendError(res, 409, 'EMAIL_TAKEN', 'Email is already registered.');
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

    const userId = await generateUniqueUserId();
    const hash = await bcrypt.hash(password, 10);
    const inserted = await pool.query(
      `INSERT INTO users (id, username, email, password_hash)
       VALUES ($1, $2, $3, $4)
       RETURNING id, username, email, banned, joined_at`,
      [userId, username, email, hash]
    );

    const row = inserted.rows[0];
    const token = signToken(String(row.id));

    res.status(201).json({
      token,
      user: {
        id: String(row.id),
        username: String(row.username),
        email: String(row.email),
        banned: Boolean(row.banned),
        joinedAt: formatDhakaDateTime(row.joined_at),
      },
    });
  } catch (err) {
    console.error('Register error:', err);
    sendError(res, 500, 'BAD_INPUT', 'Registration failed.');
  }
});

authRouter.post('/login', async (req, res) => {
  try {
    const identifier = String(req.body?.identifier ?? '').trim();
    const password = String(req.body?.password ?? '');
    const ip = req.ip || 'unknown';
    const rateKey = `${ip}:${identifier.toLowerCase()}`;

    if (!checkLoginRateLimit(rateKey)) {
      sendError(res, 429, 'INVALID_LOGIN', 'Too many login attempts. Please try again later.');
      return;
    }

    if (!identifier || !password) {
      sendError(res, 401, 'INVALID_LOGIN', 'Incorrect username/email or password.');
      return;
    }

    const userRes = await pool.query(
      `SELECT id, username, email, password_hash, banned, joined_at
       FROM users
       WHERE LOWER(username) = LOWER($1) OR LOWER(email) = LOWER($1)
       LIMIT 1`,
      [identifier]
    );

    if ((userRes.rowCount ?? 0) === 0) {
      sendError(res, 401, 'INVALID_LOGIN', 'Incorrect username/email or password.');
      return;
    }

    const user = userRes.rows[0];
    const valid = await bcrypt.compare(password, String(user.password_hash));
    if (!valid) {
      sendError(res, 401, 'INVALID_LOGIN', 'Incorrect username/email or password.');
      return;
    }

    resetLoginRateLimit(rateKey);
    const token = signToken(String(user.id));

    res.json({
      token,
      user: {
        id: String(user.id),
        username: String(user.username),
        email: String(user.email),
        banned: Boolean(user.banned),
        joinedAt: formatDhakaDateTime(user.joined_at),
      },
    });
  } catch (err) {
    console.error('Login error:', err);
    sendError(res, 500, 'INVALID_LOGIN', 'Login failed.');
  }
});

authRouter.get('/me', requireAuth, async (req, res) => {
  const auth = req.auth!;
  const [settingsRes, premRes] = await Promise.all([
    pool.query('SELECT welcome_message, pin_message, user_own_wa_mode, maintenance FROM settings WHERE id = 1'),
    pool.query('SELECT duration, daily_limit, expires_at FROM premium_users WHERE user_id = $1', [auth.userId]),
  ]);

  const settings = settingsRes.rows[0];
  const premRow = premRes.rows[0];
  const isPremium = premRow ? new Date(premRow.expires_at).getTime() > Date.now() : false;

  res.json({
    user: {
      id: auth.userId,
      username: auth.username,
      email: auth.email,
      banned: auth.banned,
      joinedAt: formatDhakaDateTime(auth.joinedAt),
    },
    isAdmin: auth.isAdmin,
    isRootAdmin: auth.isRootAdmin,
    isPremium,
    premium: isPremium && premRow
      ? {
          active: true,
          duration: String(premRow.duration),
          expiresAt: formatDhakaDateTime(premRow.expires_at),
          dailyLimit: Number(premRow.daily_limit),
        }
      : null,
    maintenance: Boolean(settings?.maintenance),
    ownWaMode: Boolean(settings?.user_own_wa_mode),
    pinMessage: settings?.pin_message ? String(settings.pin_message) : null,
    welcomeMessage: settings?.welcome_message ? String(settings.welcome_message) : null,
  });
});
