// 사이트가 내려 준 거래 파일(엑셀·CSV·HTML 표로 된 .xls)을 줄 배열로 읽고, 화면의 건수·합계와 맞춰 본다.
import zlib from 'node:zlib';

const decodeEntities = (s) => s
  .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
  .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)))
  .replace(/&nbsp;/g, ' ').replace(/&lt;/g, '<').replace(/&gt;/g, '>')
  .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&amp;/g, '&');

function decodeText(buffer) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(buffer);
  } catch {
    return new TextDecoder('euc-kr').decode(buffer);
  }
}

export function parseCsv(text) {
  const firstLine = text.split(/\r?\n/, 1)[0];
  const sep = firstLine.includes('\t') && !firstLine.includes(',') ? '\t' : ',';
  const rows = [];
  let row = [];
  let cell = '';
  let quoted = false;
  for (let i = 0; i < text.length; i += 1) {
    const c = text[i];
    if (quoted) {
      if (c === '"' && text[i + 1] === '"') { cell += '"'; i += 1; }
      else if (c === '"') quoted = false;
      else cell += c;
    } else if (c === '"') quoted = true;
    else if (c === sep) { row.push(cell.trim()); cell = ''; }
    else if (c === '\n') { row.push(cell.trim()); rows.push(row); row = []; cell = ''; }
    else if (c !== '\r') cell += c;
  }
  if (cell || row.length) { row.push(cell.trim()); rows.push(row); }
  return rows.filter((r) => r.some(Boolean));
}

function parseHtmlTable(html) {
  return [...html.matchAll(/<tr[\s\S]*?<\/tr>/gi)]
    .map(([tr]) => [...tr.matchAll(/<t[dh]\b[^>]*>([\s\S]*?)<\/t[dh]>/gi)]
      .map(([, cell]) => decodeEntities(cell.replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim()))
    .filter((r) => r.some(Boolean));
}

function unzip(buffer) {
  const end = buffer.lastIndexOf(Buffer.from([0x50, 0x4b, 5, 6]));
  if (end < 0) throw new Error('UNREADABLE_FILE');
  const files = new Map();
  let at = buffer.readUInt32LE(end + 16);
  for (let n = buffer.readUInt16LE(end + 10); n > 0; n -= 1) {
    const method = buffer.readUInt16LE(at + 10);
    const size = buffer.readUInt32LE(at + 20);
    const nameLen = buffer.readUInt16LE(at + 28);
    const local = buffer.readUInt32LE(at + 42);
    const name = buffer.toString('utf8', at + 46, at + 46 + nameLen);
    const start = local + 30 + buffer.readUInt16LE(local + 26) + buffer.readUInt16LE(local + 28);
    files.set(name, () => {
      const raw = buffer.subarray(start, start + size);
      return (method === 0 ? raw : zlib.inflateRawSync(raw, { maxOutputLength: 64 * 1024 * 1024 })).toString('utf8');
    });
    at += 46 + nameLen + buffer.readUInt16LE(at + 30) + buffer.readUInt16LE(at + 32);
  }
  return files;
}

function parseXlsx(buffer) {
  const files = unzip(buffer);
  const texts = (xml) => [...xml.matchAll(/<(?:\w+:)?t(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?t>/g)].map(([, t]) => decodeEntities(t)).join('');
  const shared = files.has('xl/sharedStrings.xml')
    ? [...files.get('xl/sharedStrings.xml')().matchAll(/<(?:\w+:)?si>([\s\S]*?)<\/(?:\w+:)?si>/g)].map(([, si]) => texts(si)) : [];
  const sheet = [...files.keys()].filter((n) => /^xl\/worksheets\/[^/]+\.xml$/.test(n)).sort((a, b) => a.localeCompare(b, 'en', { numeric: true }))[0];
  if (!sheet) throw new Error('UNREADABLE_FILE');
  return [...files.get(sheet)().matchAll(/<(?:\w+:)?row\b[^>]*>([\s\S]*?)<\/(?:\w+:)?row>/g)].map(([, body]) => {
    const row = [];
    for (const [, attrs, inner = ''] of body.matchAll(/<(?:\w+:)?c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/(?:\w+:)?c>)/g)) {
      const letters = attrs.match(/\br="([A-Z]+)/)?.[1];
      const col = letters ? [...letters].reduce((n, c) => n * 26 + c.charCodeAt(0) - 64, 0) - 1 : row.length;
      const type = attrs.match(/\bt="(\w+)"/)?.[1];
      const value = inner.match(/<(?:\w+:)?v>([\s\S]*?)<\/(?:\w+:)?v>/)?.[1] ?? '';
      while (row.length < col) row.push('');
      row[col] = (type === 's' ? shared[Number(value)] ?? '' : type === 'inlineStr' ? texts(inner) : decodeEntities(value)).trim();
    }
    return row;
  }).filter((r) => r.some(Boolean));
}

/** 파일 내용으로 형식을 가린다. 확장자는 사이트마다 틀리게 붙는다. */
export function readRows(buffer) {
  if (buffer.length > 3 && buffer.readUInt32BE(0) === 0x504b0304) return parseXlsx(buffer);
  if (buffer.length > 3 && buffer.readUInt32BE(0) === 0xd0cf11e0) throw new Error('OLD_EXCEL_FORMAT');
  const text = decodeText(buffer).replace(/^\uFEFF/, '');
  return /<table|<tr/i.test(text) ? parseHtmlTable(text) : parseCsv(text);
}

export const toAmount = (value) => {
  const text = String(value ?? '').replace(/[,\s원₩]/g, '');
  return /^-?\d+(\.0+)?$/.test(text) ? Number(text) : null;
};

/** 머리글 줄을 찾아 거래 줄 수와 금액 합계를 낸다. 합계 줄은 거래로 세지 않는다. */
export function summarize(rows) {
  const headerAt = rows.findIndex((r) => r.some((c) => /금액|amount/i.test(c)) && r.filter(Boolean).length >= 3);
  if (headerAt < 0) throw new Error('HEADER_NOT_FOUND');
  const header = rows[headerAt];
  const exact = header.findIndex((c) => /^(승인|거래|이용|매출|결제)?금액$/.test(c.replace(/\s|\(.*?\)/g, '')));
  const amountAt = exact >= 0 ? exact : header.findIndex((c) => /금액|amount/i.test(c));
  const body = rows.slice(headerAt + 1)
    .filter((r) => !r.some((c) => /^(합계|총계|소계|총합계)/.test(c.replace(/\s/g, ''))))
    .filter((r) => toAmount(r[amountAt]) !== null);
  return { header, amountColumn: header[amountAt], rows: body, count: body.length, total: body.reduce((s, r) => s + toAmount(r[amountAt]), 0) };
}

/** 화면에서 본 건수·합계와 파일이 같아야만 저장해도 된다. 화면 값이 없으면 맞았다고 하지 않는다. */
export function compareWithScreen(summary, screen) {
  const count = toAmount(screen?.count);
  const total = toAmount(screen?.total);
  if (count === null || total === null) return { matched: false, reason: 'SCREEN_TOTAL_MISSING' };
  if (count !== summary.count) return { matched: false, reason: 'COUNT_DIFFERENT' };
  if (total !== summary.total) return { matched: false, reason: 'TOTAL_DIFFERENT' };
  return { matched: true };
}
