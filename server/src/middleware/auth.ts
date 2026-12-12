import type { NextFunction, Request, Response } from 'express';
import jwt from 'jsonwebtoken';
import { config } from '../config.js';
import { pool } from '../db.js';

export interface AuthContext {
  userId: string;
  username: string;
  email: string;
  banned: boolean;
  joinedAt: Date;
  isAdmin: boolean;
  isRootAdmin: boolean;
}

declare global {
  namespace Express {
    interface Request {
      auth?: AuthContext;
    }
  }
}

export function signToken(userId: string): string {
  return jwt.sign({ sub: userId }, config.jwtSecret, { expiresIn: '30d' });
}

export function verifyToken(token: string): string | null {
  try {
    const decoded = jwt.verify(token, config.jwtSecret) as { sub?: string };
    return decoded.sub ?? null;
  } catch {
    return null;
  }
}

export function sendError(res: Response, status: number, code: string, message: string): void {
  res.status(status).json({ error: { code, message } });
}

export async function loadAuthContext(userId: string): Promise<AuthContext | null> {
  const result = await pool.query(
    `SELECT u.id, u.username, u.email, u.banned, u.joined_at,
            (a.user_id IS NOT NULL) AS is_admin,
            COALESCE(a.is_root, FALSE) AS is_root_admin
     FROM users u
     LEFT JOIN admins a ON a.user_id = u.id
     WHERE u.id = $1`,
    [userId]
  );
  if ((result.rowCount ?? 0) === 0) return null;
  const r = result.rows[0];
  return {
    userId: r.id,
    username: r.username,
    email: r.email,
    banned: Boolean(r.banned),
    joinedAt: r.joined_at,
    isAdmin: Boolean(r.is_admin),
    isRootAdmin: Boolean(r.is_root_admin),
  };
}

export async function requireAuth(req: Request, res: Response, next: NextFunction): Promise<void> {
  const header = req.headers.authorization;
  if (!header || !header.startsWith('Bearer ')) {
    sendError(res, 401, 'UNAUTHORIZED', 'Missing or invalid authorization token.');
    return;
  }

  const token = header.slice(7).trim();
  const userId = verifyToken(token);
  if (!userId) {
    sendError(res, 401, 'UNAUTHORIZED', 'Invalid or expired token.');
    return;
  }

  const auth = await loadAuthContext(userId);
  if (!auth) {
    sendError(res, 401, 'UNAUTHORIZED', 'User not found.');
    return;
  }

  if (auth.banned) {
    sendError(res, 403, 'BANNED', 'You are banned from using this app.');
    return;
  }

  const settingsRes = await pool.query('SELECT maintenance FROM settings WHERE id = 1');
  const maintenance = Boolean(settingsRes.rows[0]?.maintenance);
  if (maintenance && !auth.isAdmin) {
    sendError(res, 503, 'MAINTENANCE', 'The app is under maintenance. Please try again later.');
    return;
  }

  req.auth = auth;
  next();
}

export function requireAdmin(req: Request, res: Response, next: NextFunction): void {
  if (!req.auth?.isAdmin) {
    sendError(res, 403, 'FORBIDDEN', 'Admin access required.');
    return;
  }
  next();
}

const loginAttempts = new Map<string, { count: number; resetAt: number }>();

export function checkLoginRateLimit(key: string): boolean {
  const now = Date.now();
  const entry = loginAttempts.get(key);
  if (!entry || entry.resetAt <= now) {
    loginAttempts.set(key, { count: 1, resetAt: now + 15 * 60 * 1000 });
    return true;
  }
  if (entry.count >= 15) {
    return false;
  }
  entry.count += 1;
  return true;
}

export function resetLoginRateLimit(key: string): void {
  loginAttempts.delete(key);
}
