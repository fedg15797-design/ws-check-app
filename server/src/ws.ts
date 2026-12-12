import type { Server as HttpServer } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import { pool } from './db.js';
import { verifyToken } from './middleware/auth.js';

const userSockets = new Map<string, Set<WebSocket>>();
const adminUserIds = new Set<string>();

export function attachWebSocketServer(server: HttpServer): void {
  const wss = new WebSocketServer({ server, path: '/ws' });

  wss.on('connection', async (socket, req) => {
    const url = new URL(req.url ?? '/ws', 'http://localhost');
    const token = url.searchParams.get('token') ?? '';
    const userId = verifyToken(token);

    if (!userId) {
      socket.close(1008, 'Unauthorized');
      return;
    }

    let set = userSockets.get(userId);
    if (!set) {
      set = new Set();
      userSockets.set(userId, set);
    }
    set.add(socket);

    try {
      const adminRes = await pool.query('SELECT 1 FROM admins WHERE user_id = $1', [userId]);
      if ((adminRes.rowCount ?? 0) > 0) {
        adminUserIds.add(userId);
      } else {
        adminUserIds.delete(userId);
      }
    } catch {
      // ignore transient DB lookup error
    }

    socket.on('close', () => {
      const current = userSockets.get(userId);
      if (current) {
        current.delete(socket);
        if (current.size === 0) {
          userSockets.delete(userId);
          adminUserIds.delete(userId);
        }
      }
    });
  });
}

export function emitToUser(userId: string, type: string, data: unknown): void {
  const set = userSockets.get(userId);
  if (!set || set.size === 0) return;
  const payload = JSON.stringify({ type, data });
  for (const ws of set) {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(payload);
    }
  }
}

export function emitToAdmins(type: string, data: unknown): void {
  const payload = JSON.stringify({ type, data });
  for (const adminId of adminUserIds) {
    const set = userSockets.get(adminId);
    if (!set) continue;
    for (const ws of set) {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(payload);
      }
    }
  }
}

export function emitToUsers(userIds: string[], type: string, data: unknown): void {
  const payload = JSON.stringify({ type, data });
  for (const uid of userIds) {
    const set = userSockets.get(uid);
    if (!set) continue;
    for (const ws of set) {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(payload);
      }
    }
  }
}

export function emitToAllConnected(type: string, data: unknown): void {
  const payload = JSON.stringify({ type, data });
  for (const set of userSockets.values()) {
    for (const ws of set) {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(payload);
      }
    }
  }
}
