import fs from 'node:fs';
import path from 'node:path';

export interface RootAdminSeed {
  username: string;
  email: string;
}

function parseRootAdmins(): RootAdminSeed[] {
  const usernames = (process.env.ROOT_ADMIN_USERNAMES ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  const emails = (process.env.ROOT_ADMIN_EMAILS ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  const count = Math.min(usernames.length, emails.length);
  const list: RootAdminSeed[] = [];
  for (let i = 0; i < count; i++) {
    list.push({ username: usernames[i], email: emails[i] });
  }
  return list;
}

export const config = {
  port: Number(process.env.PORT || 3000),
  databaseUrl: process.env.DATABASE_URL ?? '',
  jwtSecret: process.env.JWT_SECRET ?? 'change-this-jwt-secret-in-railway-variables',
  rootAdminPassword: process.env.ROOT_ADMIN_PASSWORD ?? '',
  rootAdmins: parseRootAdmins(),
  sessionDir: path.resolve(process.env.SESSION_DIR || '/data/sessions'),
  mediaDir: path.resolve(process.env.MEDIA_DIR || '/data/media'),
  tz: process.env.TZ || 'Asia/Dhaka',
};

export function ensureDataDirectories(): void {
  fs.mkdirSync(config.sessionDir, { recursive: true });
  fs.mkdirSync(config.mediaDir, { recursive: true });
}
