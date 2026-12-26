// 카페 감사회원 코디: 지피지기 연결 주소 복사.
(function () {
  'use strict';

  /** 주소를 클립보드에 넣고 안내 글을 돌려준다. 막히면 직접 복사하게 한다. */
  async function copyAddress(address, clipboard, done = '주소를 복사했어요.') {
    try {
      await clipboard.writeText(address.textContent);
      return done;
    } catch (_) {
      return '글을 길게 눌러 복사해 주세요.';
    }
  }

  const KEY = 'codiMemberConnectClosed';
  /** 연결 안내는 처음에 펼쳐 두고, 회원이 접으면 다음부터 접힌 채로 연다. */
  function keepFold(card, storage) {
    try { if (storage.getItem(KEY)) card.open = false; } catch (_) { /* 저장소를 못 쓰면 펼친 채로 둔다 */ }
    card.addEventListener('toggle', () => {
      try { if (card.open) storage.removeItem(KEY); else storage.setItem(KEY, '1'); } catch (_) { /* 기억하지 않는다 */ }
    });
  }

  /** 첫 화면에서 넘긴 질문을 한 번만 꺼낸다. */
  function takeAsk(storage) {
    try {
      const text = storage.getItem('codiMemberAsk');
      storage.removeItem('codiMemberAsk');
      return text || '';
    } catch (_) { return ''; }
  }

  /** 함께 채울 신청 화면을 먼저 열고 질문을 보낸다. 열었으면 이미 열려 있다고 알려 코디가 그 화면을 읽고 시작하게 한다. */
  async function start(storage, open, send, step = () => {}) {
    const text = takeAsk(storage);
    let site = '';
    try { site = storage.getItem('codiMemberAskSite') || ''; storage.removeItem('codiMemberAskSite'); } catch (_) { /* 막힌 저장소 */ }
    if (!text) return;
    let opened = false;
    if (site && open) { try { await open(site); opened = true; step(site.includes('newstartfund') ? 'FUND_START' : 'FSS_START'); } catch (_) { /* 못 열면 코디가 대화에서 연다 */ } }
    send(opened ? text + '\n(신청 화면은 이미 위에 열려 있어요. 지금 화면을 읽고 시작해 주세요.)' : text);
  }

  /** 실증 숫자 한 걸음(무엇을 했는지만, 글은 보내지 않음). 못 보내도 하던 일은 그대로다. */
  function memberStep(kind) {
    fetch('/api/dashboard/codi-agent/member-step', { method: 'POST', credentials: 'same-origin', keepalive: true,
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ kind }) }).catch(() => {});
  }
  if (typeof window !== 'undefined') window.codiMemberStep = memberStep;

  if (typeof module !== 'undefined' && module.exports) module.exports = { copyAddress, keepFold, takeAsk, start };
  if (typeof document === 'undefined') return;
  const card = document.getElementById('codiMemberConnect');
  if (card) { let storage = null; try { storage = window.localStorage; } catch (_) { /* 막힌 저장소 */ } keepFold(card, storage); }
  if (document.getElementById('codiWorkForm')) {
    window.addEventListener('load', () => { let store = null; try { store = window.sessionStorage; } catch (_) { /* 막힌 저장소 */ }
      start(store, window.codiOpenSite, (text) => window.codiSendWhenReady?.(text), memberStep); });
    // 앱 첫 화면에서 왔으면 보던 칸(추심·금감원 대응 등)으로 그대로 돌아간다.
    document.querySelector('.codi-bar a[href="/codi/in"]')?.addEventListener('click', (event) => {
      let from = ''; try { from = new URL(document.referrer).pathname; } catch (_) { /* 바로 연 화면 */ }
      if (from !== '/codi/in' || window.history.length < 2) return;
      event.preventDefault();
      window.history.back();
    });
  }
  const wire = (button, source, done) => document.getElementById(button)?.addEventListener('click', async () => {
    document.getElementById('codiMcpCopied').textContent =
      await copyAddress(document.getElementById(source), navigator.clipboard, done);
  });
  wire('codiMcpCopy', 'codiMcpUrl');
  wire('codiMuseCopy', 'codiMuseAsk', '뮤즈에게 보낼 글을 복사했어요.');
  wire('codiMuseIdCopy', 'codiMuseId', '클라이언트 ID를 복사했어요.');
})();
