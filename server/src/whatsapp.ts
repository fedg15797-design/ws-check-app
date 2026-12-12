import fs from 'node:fs';
import path from 'node:path';
import makeWASocket, {
  Browsers,
  DisconnectReason,
  fetchLatestBaileysVersion,
  useMultiFileAuthState,
  type WASocket,
} from 'baileys';
import pino from 'pino';
import { config } from './config.js';
import { emitToAllConnected, emitToUser } from './ws.js';

export interface WaStatusPayload {
  state: 'disconnected' | 'connecting' | 'connected';
  qr?: string | null;
  pairingCode?: string | null;
  expiresAt?: string | null;
  error?: string | null;
  loggedOut?: boolean;
}

interface SessionEntry {
  key: string;
  sock: WASocket | null;
  status: WaStatusPayload;
  manualDisconnect: boolean;
  reconnectTimer?: NodeJS.Timeout;
}

const sessions = new Map<string, SessionEntry>();
const logger = pino({ level: 'silent' });

function sessionDirFor(key: string): string {
  const safeKey = key.replace(/[^a-zA-Z0-9_-]/g, '');
  return path.join(config.sessionDir, safeKey);
}

function broadcastStatus(key: string, status: WaStatusPayload): void {
  if (key === 'shared') {
    emitToAllConnected('wa_status', status);
  } else if (key.startsWith('user_')) {
    emitToUser(key.slice(5), 'wa_status', status);
  }
}

export function resolveSessionKey(userId: string, isAdmin: boolean, userOwnWaMode: boolean): string {
  if (isAdmin || !userOwnWaMode) return 'shared';
  return `user_${userId}`;
}

export function getWaStatus(key: string): WaStatusPayload {
  return sessions.get(key)?.status ?? { state: 'disconnected' };
}

export function isWaConnected(key: string): boolean {
  return sessions.get(key)?.status.state === 'connected' && Boolean(sessions.get(key)?.sock);
}

async function startSocket(
  key: string,
  options?: { method?: 'qr' | 'pairing'; phone?: string }
): Promise<WaStatusPayload> {
  const existing = sessions.get(key);
  if (existing?.reconnectTimer) {
    clearTimeout(existing.reconnectTimer);
  }
  if (existing?.sock) {
    try {
      existing.manualDisconnect = true;
      existing.sock.end(undefined);
    } catch {
      // ignore
    }
  }

  const dir = sessionDirFor(key);
  fs.mkdirSync(dir, { recursive: true });
  const { state, saveCreds } = await useMultiFileAuthState(dir);
  const { version } = await fetchLatestBaileysVersion().catch(() => ({ version: [2, 3000, 1015901307] as [number, number, number] }));

  const entry: SessionEntry = {
    key,
    sock: null,
    status: { state: 'connecting' },
    manualDisconnect: false,
  };
  sessions.set(key, entry);
  broadcastStatus(key, entry.status);

  const sock = makeWASocket({
    version,
    auth: state,
    logger,
    printQRInTerminal: false,
    browser: Browsers.ubuntu('Chrome'),
    syncFullHistory: false,
  });
  entry.sock = sock;

  sock.ev.on('creds.update', saveCreds);

  return await new Promise<WaStatusPayload>((resolve) => {
    let settled = false;
    let pairingRequested = false;
    let pairingTimer: NodeJS.Timeout | undefined;

    const resolveOnce = (payload: WaStatusPayload) => {
      if (!settled) {
        settled = true;
        resolve(payload);
      }
    };

    const timeout = setTimeout(() => {
      resolveOnce(entry.status);
    }, 15_000);

    const triggerPairing = async () => {
      if (
        pairingRequested ||
        sessions.get(key) !== entry ||
        options?.method !== 'pairing' ||
        !options.phone ||
        sock.authState.creds.registered
      ) {
        return;
      }
      pairingRequested = true;
      if (pairingTimer) clearTimeout(pairingTimer);

      const cleanPhone = options.phone.replace(/\D/g, '');
      try {
        const code = await sock.requestPairingCode(cleanPhone);
        if (sessions.get(key) !== entry) return;
        const expiresAt = new Date(Date.now() + 3 * 60_000).toISOString();
        entry.status = {
          state: 'connecting',
          pairingCode: code,
          expiresAt,
        };
        broadcastStatus(key, entry.status);
        clearTimeout(timeout);
        resolveOnce(entry.status);
      } catch (err) {
        if (sessions.get(key) !== entry) return;
        entry.status = {
          state: 'disconnected',
          error: err instanceof Error ? err.message : 'Pairing code request failed',
        };
        broadcastStatus(key, entry.status);
        clearTimeout(timeout);
        resolveOnce(entry.status);
      }
    };

    if (options?.method === 'pairing' && options.phone && !sock.authState.creds.registered) {
      pairingTimer = setTimeout(() => {
        void triggerPairing();
      }, 3500);
    }

    sock.ev.on('connection.update', (update) => {
      if (sessions.get(key) !== entry) return;
      const { connection, lastDisconnect, qr } = update;

      if (qr) {
        if (options?.method === 'pairing') {
          void triggerPairing();
        } else {
          entry.status = {
            state: 'connecting',
            qr,
            expiresAt: new Date(Date.now() + 60_000).toISOString(),
          };
          broadcastStatus(key, entry.status);
          clearTimeout(timeout);
          resolveOnce(entry.status);
        }
      }

      if (connection === 'open') {
        if (pairingTimer) clearTimeout(pairingTimer);
        entry.status = { state: 'connected' };
        broadcastStatus(key, entry.status);
        clearTimeout(timeout);
        resolveOnce(entry.status);
      }

      if (connection === 'close') {
        if (pairingTimer) clearTimeout(pairingTimer);
        clearTimeout(timeout);
        const statusCode = (lastDisconnect?.error as { output?: { statusCode?: number } } | undefined)?.output?.statusCode;
        const loggedOut = statusCode === DisconnectReason.loggedOut || statusCode === 401;

        if (entry.manualDisconnect || loggedOut) {
          if (loggedOut) {
            fs.rmSync(dir, { recursive: true, force: true });
          }
          entry.sock = null;
          entry.status = {
            state: 'disconnected',
            loggedOut,
          };
          broadcastStatus(key, entry.status);
          resolveOnce(entry.status);
        } else {
          entry.status = { state: 'connecting' };
          broadcastStatus(key, entry.status);
          entry.reconnectTimer = setTimeout(() => {
            if (sessions.get(key) === entry) {
              void startSocket(key);
            }
          }, 3500);
        }
      }
    });
  });
}

export async function connectWhatsApp(
  key: string,
  method: 'qr' | 'pairing',
  phone?: string
): Promise<WaStatusPayload> {
  if (isWaConnected(key)) {
    return getWaStatus(key);
  }
  const dir = sessionDirFor(key);
  if (!fs.existsSync(path.join(dir, 'creds.json'))) {
    fs.rmSync(dir, { recursive: true, force: true });
  }
  return await startSocket(key, { method, phone });
}

export async function disconnectWhatsApp(key: string): Promise<void> {
  const entry = sessions.get(key);
  if (entry?.reconnectTimer) {
    clearTimeout(entry.reconnectTimer);
  }
  if (entry) {
    entry.manualDisconnect = true;
    try {
      await entry.sock?.logout();
    } catch {
      // ignore logout error if socket not open
    }
    try {
      entry.sock?.end(undefined);
    } catch {
      // ignore
    }
    entry.sock = null;
    entry.status = { state: 'disconnected' };
  }
  fs.rmSync(sessionDirFor(key), { recursive: true, force: true });
  broadcastStatus(key, { state: 'disconnected' });
}

export async function restoreSavedSessions(): Promise<void> {
  if (!fs.existsSync(config.sessionDir)) return;
  const dirs = fs.readdirSync(config.sessionDir, { withFileTypes: true }).filter((d) => d.isDirectory());
  for (const d of dirs) {
    const credsPath = path.join(config.sessionDir, d.name, 'creds.json');
    if (fs.existsSync(credsPath)) {
      void startSocket(d.name);
    }
  }
}

export async function checkSingleNumber(
  key: string,
  phone: string
): Promise<'has_wa' | 'no_wa' | 'error'> {
  const entry = sessions.get(key);
  const sock = entry?.sock;
  if (!sock || entry.status.state !== 'connected') {
    return 'error';
  }

  const jid = `${phone.replace(/\D/g, '')}@s.whatsapp.net`;
  try {
    const res = await Promise.race([
      sock.onWhatsApp(jid),
      new Promise<never>((_, reject) => setTimeout(() => reject(new Error('TIMEOUT')), 15_000)),
    ]);
    const item = Array.isArray(res) ? res[0] : undefined;
    return item?.exists ? 'has_wa' : 'no_wa';
  } catch {
    return 'error';
  }
}
