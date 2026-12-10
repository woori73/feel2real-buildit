// 코디 답 아래 작은 도구(Claude 앱처럼): 답한 날짜·시각(「처리 내역」 안)과 작은 「복사」 버튼.
(function () {
  'use strict';

  // 「12월 10일 오후 8:38」처럼 휴대폰 현지 시각으로. 저장된 시각(turn.at)이 없으면 받은 시각(now)을 쓴다.
  function replyTime(at, now = new Date(), timeZone) {
    const parsed = at ? new Date(at) : null;
    const when = parsed && !Number.isNaN(parsed.getTime()) ? parsed : now;
    // 기기마다 한국어 날짜 데이터가 달라(「PM」으로 나오는 기기도 있음) 숫자만 받아 직접 쓴다.
    const parts = Object.fromEntries(new Intl.DateTimeFormat('en-US', { month: 'numeric', day: 'numeric', hour: 'numeric', hourCycle: 'h23',
      minute: '2-digit', ...(timeZone ? { timeZone } : {}) }).formatToParts(when).map(p => [p.type, p.value]));
    const hour = Number(parts.hour) % 24;
    return `${Number(parts.month)}월 ${Number(parts.day)}일 ${hour < 12 ? '오전' : '오후'} ${hour % 12 || 12}:${parts.minute}`;
  }

  // 글자만 복사한다(화면 꾸밈 없이). 안드로이드 WebView 처럼 clipboard API 가 막히면 숨은 글상자 + execCommand 로.
  async function copyText(text, nav = globalThis.navigator, doc = globalThis.document) {
    const plain = String(text || '').trim();
    if (!plain) return false;
    try {
      if (nav?.clipboard?.writeText) { await nav.clipboard.writeText(plain); return true; }
    } catch (_) { /* 아래 방법으로 한 번 더 */ }
    if (!doc?.createElement || !doc.execCommand) return false;
    const box = doc.createElement('textarea');
    box.value = plain;
    box.setAttribute('readonly', '');
    box.style.position = 'fixed'; box.style.opacity = '0'; box.style.inset = '0 auto auto 0';
    doc.body.append(box);
    box.select();
    let done = false;
    try { done = doc.execCommand('copy'); } catch (_) { done = false; }
    box.remove();
    return done;
  }

  const COPY_ICON = '<svg aria-hidden="true" viewBox="0 0 24 24"><rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15V5a2 2 0 0 1 2-2h8"/></svg>';
  const DONE_ICON = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m5 12 5 5 9-10"/></svg>';

  // 답 글을 읽어 오는 함수(read)를 받아 작은 아이콘 버튼을 만든다. 누르면 잠깐 「복사했어요」로 바뀐다.
  function copyButton(read, doc = globalThis.document, copy = copyText, later = (fn, ms) => setTimeout(fn, ms)) {
    const button = doc.createElement('button');
    button.type = 'button';
    button.className = 'codi-copy';
    button.setAttribute('aria-label', '답 복사');
    button.innerHTML = COPY_ICON;
    button.addEventListener('click', async () => {
      const ok = await copy(read());
      button.innerHTML = ok ? DONE_ICON + '<span>복사했어요</span>' : '<span>길게 눌러 복사해 주세요</span>';
      button.setAttribute('aria-label', ok ? '복사했어요' : '복사하지 못했어요');
      later(() => { button.innerHTML = COPY_ICON; button.setAttribute('aria-label', '답 복사'); }, 1800);
    });
    return button;
  }

  const api = { replyTime, copyText, copyButton };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof window !== 'undefined') window.codiReplyTools = api;
})();
