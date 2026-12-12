import http from 'node:http';
import path from 'node:path';
import cors from 'cors';
import express from 'express';
import { resumeUnfinishedJobs } from './checkWorker.js';
import { config, ensureDataDirectories } from './config.js';
import { bootstrapRootAdmins, pool, runMigrations } from './db.js';
import { adminRouter } from './routes/adminRoutes.js';
import { authRouter } from './routes/authRoutes.js';
import { userRouter } from './routes/userRoutes.js';
import { startSchedulers } from './services/schedulers.js';
import { restoreSavedSessions } from './whatsapp.js';
import { attachWebSocketServer } from './ws.js';

async function main() {
  ensureDataDirectories();
  await runMigrations();
  await bootstrapRootAdmins();

  const app = express();
  app.use(cors());
  app.use(express.json({ limit: '25mb' }));

  app.get('/health', async (_req, res) => {
    try {
      await pool.query('SELECT 1');
      res.json({ ok: true, status: 'healthy' });
    } catch {
      res.status(500).json({ ok: false, status: 'db_error' });
    }
  });

  app.use('/media', express.static(path.resolve(config.mediaDir)));

  app.use('/api/auth', authRouter);
  app.use('/api', authRouter);
  app.use('/api', userRouter);
  app.use('/api/admin', adminRouter);

  const server = http.createServer(app);
  attachWebSocketServer(server);

  server.listen(config.port, '0.0.0.0', () => {
    console.log(`WA Checker API server listening on port ${config.port}`);
  });

  void restoreSavedSessions();
  void resumeUnfinishedJobs();
  startSchedulers();
}

main().catch((err) => {
  console.error('Fatal server startup error:', err);
  process.exit(1);
});
