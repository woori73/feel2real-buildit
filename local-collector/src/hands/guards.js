// 손이 눌러도 되는 곳과 안 되는 곳. 로그인은 사람만, 그 뒤 조회·내려받기만 손이 한다.
const OFFICIAL_HOSTS = [
  'cardsales.or.kr', 'crefia.or.kr', 'hometax.go.kr', 'shinhan.com', 'shinhancard.com', 'kbstar.com', 'kbcard.com',
];
const DANGER = /이체|송금|결제|납부|입금하기|출금|해지|탈퇴|환불|한도|대출|가입|신청|변경|삭제|등록|비밀번호|인증서|동의/;
const LOOK_ONLY = /내역|조회|현황|목록/;

export function assertAllowedUrl(value, { allowLoopback = false } = {}) {
  const url = new URL(value);
  if (allowLoopback && ['127.0.0.1', 'localhost'].includes(url.hostname)) return url.href;
  const official = OFFICIAL_HOSTS.some((h) => url.hostname === h || url.hostname.endsWith(`.${h}`));
  if (url.protocol !== 'https:' || !official || url.username || url.password) throw new Error('NOT_OFFICIAL_SITE');
  return url.href;
}

export function isDangerous(label) {
  const text = String(label || '').replace(/\s/g, '');
  return DANGER.test(text) && !LOOK_ONLY.test(text);
}

/** 카드·계좌번호처럼 긴 숫자는 끝 4자리만 남긴다. 쉼표가 든 금액과 날짜는 그대로 둔다. */
export function maskNumbers(text) {
  return String(text).replace(/\d[\d*-]{8,}\d/g, (m) => {
    if (/^\d{4}-\d{2}-\d{2}$/.test(m)) return m;
    return `****${m.replace(/\D/g, '').slice(-4)}`;
  });
}

export function isDownloadQuestion(message) {
  return /내려\s*받|다운로드|엑셀|excel/i.test(message) && !isDangerous(message.replace(/저장/g, ''));
}
