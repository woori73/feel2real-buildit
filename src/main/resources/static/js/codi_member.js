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

  if (typeof module !== 'undefined' && module.exports) module.exports = { copyAddress, keepFold, takeAsk };
  if (typeof document === 'undefined') return;
  const card = document.getElementById('codiMemberConnect');
  if (card) { let storage = null; try { storage = window.localStorage; } catch (_) { /* 막힌 저장소 */ } keepFold(card, storage); }
  if (document.getElementById('codiWorkForm')) {
    window.addEventListener('load', () => { let store = null; try { store = window.sessionStorage; } catch (_) { /* 막힌 저장소 */ }
      const text = takeAsk(store); if (text) window.codiSendWhenReady?.(text); });
  }
  const wire = (button, source, done) => document.getElementById(button)?.addEventListener('click', async () => {
    document.getElementById('codiMcpCopied').textContent =
      await copyAddress(document.getElementById(source), navigator.clipboard, done);
  });
  wire('codiMcpCopy', 'codiMcpUrl');
  wire('codiMuseCopy', 'codiMuseAsk', '뮤즈에게 보낼 글을 복사했어요.');
  wire('codiMuseIdCopy', 'codiMuseId', '클라이언트 ID를 복사했어요.');
})();
