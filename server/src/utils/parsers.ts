import * as XLSX from 'xlsx';

export function parseNumbersFromText(text: string): string[] {
  if (!text) return [];
  const tokens = text.split(/[\r\n,;\s]+/);
  const seen = new Set<string>();
  const out: string[] = [];

  for (const raw of tokens) {
    let digits = raw.replace(/\D/g, '');
    if (digits.startsWith('00')) {
      digits = digits.slice(2);
    }
    if (digits.length >= 5 && digits.length <= 15 && !seen.has(digits)) {
      seen.add(digits);
      out.push(digits);
    }
  }
  return out;
}

export function normalizePhoneForPairing(raw: string): string {
  let digits = raw.replace(/\D/g, '');
  if (digits.startsWith('00')) {
    digits = digits.slice(2);
  }
  if (/^01[3-9]\d{8}$/.test(digits)) {
    return `88${digits}`;
  }
  if (/^881[3-9]\d{8}$/.test(digits)) {
    return `880${digits.slice(2)}`;
  }
  return digits;
}

export function parseNumbersFromFile(buffer: Buffer, originalName: string): string[] {
  const ext = originalName.split('.').pop()?.toLowerCase() ?? '';
  if (ext === 'txt' || ext === 'csv') {
    return parseNumbersFromText(buffer.toString('utf8'));
  }

  if (ext === 'xlsx' || ext === 'xls') {
    const workbook = XLSX.read(buffer, { type: 'buffer' });
    const chunks: string[] = [];
    for (const sheetName of workbook.SheetNames) {
      const sheet = workbook.Sheets[sheetName];
      if (!sheet) continue;
      const rows = XLSX.utils.sheet_to_json<unknown[]>(sheet, { header: 1, raw: false });
      for (const row of rows) {
        if (!Array.isArray(row)) continue;
        for (const cell of row) {
          if (cell !== null && cell !== undefined) {
            chunks.push(String(cell));
          }
        }
      }
    }
    return parseNumbersFromText(chunks.join('\n'));
  }

  throw new Error('UNSUPPORTED_FILE_TYPE');
}

export function parseDurationMs(raw: string): { valid: boolean; ms: number; normalized: string } {
  const trimmed = raw.trim();
  if (!trimmed) return { valid: false, ms: 0, normalized: '' };

  if (/^\d+$/.test(trimmed)) {
    const days = Number(trimmed);
    if (days <= 0) return { valid: false, ms: 0, normalized: '' };
    return { valid: true, ms: days * 86_400_000, normalized: `${days}d` };
  }

  const tokenRegex = /(\d+)\s*([mdhsMDHS])/g;
  let totalMs = 0;
  let matchedChars = 0;
  let match: RegExpExecArray | null;

  while ((match = tokenRegex.exec(trimmed)) !== null) {
    matchedChars += match[0].length;
    const val = Number(match[1]);
    const unit = match[2].toLowerCase();
    if (val <= 0) continue;
    switch (unit) {
      case 'm':
        totalMs += val * 30 * 86_400_000;
        break;
      case 'd':
        totalMs += val * 86_400_000;
        break;
      case 'h':
        totalMs += val * 3_600_000;
        break;
      case 's':
        totalMs += val * 1_000;
        break;
    }
  }

  const strippedSpaces = trimmed.replace(/\s+/g, '');
  const matchedNoSpaces = (trimmed.match(/\d+\s*[mdhsMDHS]/g) ?? []).join('').replace(/\s+/g, '');
  if (matchedChars === 0 || strippedSpaces !== matchedNoSpaces || totalMs <= 0) {
    return { valid: false, ms: 0, normalized: '' };
  }

  return { valid: true, ms: totalMs, normalized: trimmed };
}

export function formatDhakaDateTime(date: Date | string | null | undefined): string | null {
  if (!date) return null;
  const d = typeof date === 'string' ? new Date(date) : date;
  if (Number.isNaN(d.getTime())) return null;
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Dhaka',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(d);

  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '00';
  return `${get('year')}-${get('month')}-${get('day')} ${get('hour')}:${get('minute')}`;
}

export function dhakaHourNow(): { dateKey: string; hour: number } {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Dhaka',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    hour12: false,
  }).formatToParts(new Date());
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '00';
  return {
    dateKey: `${get('year')}-${get('month')}-${get('day')}`,
    hour: Number(get('hour')) % 24,
  };
}
