// 코디 앱(안드로이드 WebView)은 다른 앱에 갔다 와도 페이지를 새로 읽지 않는다. 그래서 배포 전에 열어 둔 화면은
// 옛 화면 코드를 계속 쓴다(2026-12-11: 지운 「소리로 듣기」 단추가 배포 뒤에도 보임). 돌아올 때 서버 화면의
// 스크립트·스타일 판(?v=)이 바뀌었으면, 하던 일을 잃지 않는 때에만 한 번 새로 읽는다. 입력 초안과 대화는 새로 읽어도 남는다.
(function () {
  'use strict';
  const ASSET = /(?:src|href)="(\/(?:js|css)\/[^"?#]+\?v=[^"#]*)"/g;
  const CHECK_EVERY_MS = 60000;
  const PICKER_MS = 10 * 60000;

  /** 화면이 쓰는 같은 사이트 스크립트·스타일 중 판(?v=)이 붙은 주소들. */
  function assetsIn(html) {
    const found = new Set();
    for (const match of String(html).matchAll(ASSET)) found.add(match[1].replaceAll('&amp;', '&'));
    return found;
  }
  /** 지금 화면의 판과 서버 화면의 판이 다르면 true. 서버 화면에서 판을 하나도 못 찾으면(로그인 화면 등) 바꾸지 않는다. */
  function outdated(current, served) {
    if (!served.size || !current.size) return false;
    if (served.size !== current.size) return true;
    for (const url of served) if (!current.has(url)) return true;
    return false;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { assetsIn, outdated };
  if (typeof document === 'undefined') return;

  function currentAssets() {
    const found = new Set();
    for (const node of document.querySelectorAll('script[src], link[rel=stylesheet][href]')) {
      const raw = node.getAttribute('src') || node.getAttribute('href');
      if (/^\/(?:js|css)\/[^?#]+\?v=/.test(raw)) found.add(raw);
    }
    return found;
  }
  let owner = null, checked = 0, picking = 0, busy = false;
  window.addEventListener('codi-session', event => { if (event.detail?.principal) owner = event.detail.principal; });
  // 사진·파일 고르기 창은 앱을 잠깐 숨긴다. 고르는 중에 새로 읽으면 고른 파일을 잃으므로 그동안은 미룬다.
  document.addEventListener('click', event => {
    if (event.target.closest?.('input[type=file], label[for], #codiCapture')) picking = Date.now();
  }, true);
  document.addEventListener('change', event => { if (event.target.matches?.('input[type=file]')) picking = 0; }, true);
  document.addEventListener('cancel', event => { if (event.target.matches?.('input[type=file]')) picking = 0; }, true);

  async function check() {
    if (busy || document.hidden || Date.now() - checked < CHECK_EVERY_MS || Date.now() - picking < PICKER_MS) return;
    busy = true; checked = Date.now();
    try {
      const response = await fetch(location.pathname, { credentials: 'same-origin', cache: 'no-store', redirect: 'manual' });
      if (!response.ok || !(response.headers.get('Content-Type') || '').includes('text/html')) return;
      if (!outdated(currentAssets(), assetsIn(await response.text()))) return;
      // 답을 기다리던 요청(사진 올리는 중 포함)이 있으면 끊지 않는다. 다음에 돌아올 때 다시 본다.
      const turn = owner ? await window.codiLocalAttachments?.read(owner, 'turn').catch(() => null) : null;
      if (turn || document.hidden || Date.now() - picking < PICKER_MS) { checked = 0; return; }
      if (document.getElementById('codiChat')?.matches('.voice-active, .talk-active')) { checked = 0; return; }
      location.reload();
    } catch (_) {
      // 확인을 못 해도 화면은 그대로 쓴다.
    } finally { busy = false; }
  }
  document.addEventListener('visibilitychange', () => { if (!document.hidden) setTimeout(check, 1500); });
  window.addEventListener('pageshow', event => { if (event.persisted) setTimeout(check, 1500); });
  window.Capacitor?.Plugins?.App?.addListener?.('appStateChange', event => { if (event.isActive) setTimeout(check, 1500); });
})();
