/* PC 코디 연결: 단추 한 번으로 일회용 코드를 이 PC(127.0.0.1)의 코디에 돌려준다. */
(function (root) {
  'use strict';

  /** 주소의 port·state·challenge를 읽는다. */
  function linkFrom(search) {
    const p = new URLSearchParams(search);
    return { port: Number(p.get('port')), state: p.get('state') || '', challenge: p.get('challenge') || '' };
  }

  /** 이 PC로 돌아가는 주소인지 확인한다. */
  function isLocal(url) {
    return /^http:\/\/127\.0\.0\.1:\d{4,5}\/codi\?/.test(String(url || ''));
  }

  async function connect(search, fetcher, go) {
    const r = await fetcher('/api/codi/pc/link', {
      method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(linkFrom(search)),
    });
    const body = r.ok ? await r.json() : null;
    if (!body || !isLocal(body.url)) throw new Error('link');
    go(body.url);
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { linkFrom, isLocal, connect }; return; }
  const button = root.document.getElementById('pcAllow');
  if (!button) return;
  const message = root.document.getElementById('pcMessage');
  button.addEventListener('click', async () => {
    button.disabled = true;
    try {
      await connect(root.location.search, root.fetch.bind(root), (url) => root.location.replace(url));
    } catch (e) {
      message.textContent = '연결하지 못했어요. PC 코디에서 「F2R로 로그인」을 다시 눌러 주세요.';
      button.disabled = false;
    }
  });
})(typeof window !== 'undefined' ? window : globalThis);
