import { pool } from '../db.js';
import { formatDhakaDateTime } from '../utils/parsers.js';
import { emitToUser } from '../ws.js';

export async function pushInboxMessage(options: {
  userId: string;
  type: string;
  params?: Record<string, unknown>;
  text?: string | null;
  mediaUrl?: string | null;
  mediaType?: string | null;
}) {
  const res = await pool.query(
    `INSERT INTO inbox_messages (user_id, type, params, text, media_url, media_type)
     VALUES ($1, $2, $3, $4, $5, $6)
     RETURNING id, type, params, text, media_url, media_type, read, created_at`,
    [
      options.userId,
      options.type,
      JSON.stringify(options.params ?? {}),
      options.text ?? null,
      options.mediaUrl ?? null,
      options.mediaType ?? null,
    ]
  );

  const r = res.rows[0];
  const dto = {
    id: String(r.id),
    type: String(r.type),
    params: (r.params as Record<string, unknown>) ?? {},
    text: (r.text as string | null) ?? null,
    mediaUrl: (r.media_url as string | null) ?? null,
    mediaType: (r.media_type as string | null) ?? null,
    createdAt: formatDhakaDateTime(r.created_at),
    read: Boolean(r.read),
  };

  emitToUser(options.userId, 'inbox_new', dto);
  return dto;
}
