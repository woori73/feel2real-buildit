(() => {
  'use strict';
  // 「코디 금고 화면 하나」: 사이트마다 코디가 어떻게 들어가는지 한 줄씩. 값은 서버가 주지 않는다.
  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  /** 마지막 사용: 「오늘 14:05」 또는 「12/09」. 없으면 빈 글. */
  function used(at, today) {
    if (!at) return '';
    const text = String(at);
    const day = text.slice(0, 10);
    if (day === today) return '오늘 ' + text.slice(11, 16);
    return day.slice(5, 7) + '/' + day.slice(8, 10);
  }

  /** 지우기·끊기 요청. 버튼이 없는 방법은 null. */
  function removeRequest(way) {
    if (!way || !way.removeId) return null;
    const id = encodeURIComponent(way.removeId);
    if (way.remove === 'ITEM') return { url: '/api/codi/vault/items/' + id, method: 'DELETE', button: '지우기', ask: '이 저장을 지울까요?' };
    if (way.remove === 'SESSION') return { url: '/api/codi/vault/sessions?site=' + id, method: 'DELETE', button: '지우기', ask: '로그인 상태를 지울까요?' };
    if (way.remove === 'CONNECTION') return { url: '/api/mcp/connections/' + id + '/revoke', method: 'POST', button: '끊기', ask: '이 연결을 끊을까요?' };
    return null;
  }

  function approval(row) {
    if (row.approvedToday === true) return '<small class="ok">오늘 승인함</small>';
    if (row.approvedToday === false) return '<small>쓰기 전에 승인</small>';
    return '';
  }

  function rowHtml(row, today) {
    const ways = row.ways.map((w, n) => {
      const req = removeRequest(w);
      const meta = [used(w.lastUsedAt, today) && '마지막 ' + used(w.lastUsedAt, today), w.note].filter(Boolean).join(' · ');
      return `<div class="way"><span>${esc(w.method)}${meta ? `<small>${esc(meta)}</small>` : ''}</span>${req
        ? `<button type="button" data-login-remove="${esc(n)}">${esc(req.button)}</button>` : ''}</div>`;
    }).join('');
    return `<li><b>${esc(row.site)}${approval(row)}</b>${ways}</li>`;
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { used, removeRequest, rowHtml }; return; }

  const list = document.getElementById('logins');
  if (!list) return;
  let rows = [];
  const kst = () => new Date(Date.now() + 9 * 3600 * 1000).toISOString().slice(0, 10);

  async function load() {
    try {
      const res = await fetch('/api/codi/vault/logins', { credentials: 'same-origin' });
      if (!res.ok) throw new Error();
      rows = await res.json();
      const today = kst();
      list.innerHTML = rows.length ? rows.map((r, i) => rowHtml(r, today).replace('<li>', `<li data-row="${i}">`)).join('')
        : '<li class="empty">아직 저장된 것이 없어요.</li>';
    } catch {
      list.innerHTML = '<li class="empty">목록을 불러오지 못했어요.</li>';
    }
  }

  list.addEventListener('click', async (ev) => {
    const button = ev.target.closest('[data-login-remove]');
    if (!button) return;
    const row = rows[Number(button.closest('[data-row]').dataset.row)];
    const req = removeRequest(row && row.ways[Number(button.dataset.loginRemove)]);
    if (!req || !confirm(req.ask)) return;
    button.disabled = true;
    try {
      const res = await fetch(req.url, { method: req.method, credentials: 'same-origin' });
      if (!res.ok) throw new Error();
      // 금고 화면 전체가 다시 읽고(codi_settings.js), 다 읽으면 이 목록도 다시 읽는다.
      document.dispatchEvent(new CustomEvent('codi-vault-changed'));
    } catch {
      const msg = document.getElementById('message');
      if (msg) msg.textContent = '처리하지 못했어요. 잠시 뒤 다시 해 주세요.';
      load();
    }
  });
  document.addEventListener('codi-vault-loaded', load);
})();
