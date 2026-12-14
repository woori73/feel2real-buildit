// 「코디 금고」의 내 정보·로그인 유지 칸. 응답에는 가린 힌트만 있고, 입력한 값은 저장 직후 칸에서 지운다.
(() => {
  'use strict';
  const $ = (s) => document.querySelector(s);
  const say = (t) => { const m = $('#message'); if (m) m.textContent = t || ''; };
  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const day = (v) => (v ? String(v).slice(0, 10) : '');

  async function api(path, options = {}) {
    const res = await fetch('/api/codi/vault' + path, { credentials: 'same-origin', ...options });
    if (!res.ok) {
      let text = await res.text();
      try { text = JSON.parse(text).message || JSON.parse(text).detail || text; } catch (e) { /* 평문 응답 */ }
      throw new Error(text || '요청을 처리하지 못했습니다.');
    }
    return res.status === 204 || res.headers.get('content-length') === '0' ? null : res.json().catch(() => null);
  }
  const json = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

  function row(field, value) {
    const id = value ? esc(value.itemId) : '';
    const hint = value ? esc(value.hint) : '아직 없음';
    const name = field.multiple && value ? esc(value.label) : esc(field.label);
    return `<li><span><b>${name}</b><small>${hint}</small></span>
      <form class="row" data-field="${esc(field.field)}" data-item="${id}" autocomplete="off">
        <input name="value" required maxlength="300" aria-label="${name} 새 값" placeholder="${value ? '새 값으로 덮어쓰기' : '입력'}">
        <button>${value ? '덮어쓰기' : '저장'}</button>${field.multiple && value ? `<button type="button" data-remove="${id}">삭제</button>` : ''}
      </form></li>`;
  }

  function render(m) {
    const list = [];
    for (const f of m.profile) {
      if (f.multiple) f.values.forEach((v) => list.push(row(f, v)));
      else list.push(row(f, f.values[0]));
    }
    $('#profileFields').innerHTML = list.join('');
    $('#shippingAdd').hidden = false;
    $('#sites').innerHTML = m.sites.length ? m.sites.map((s) => `<li class="${s.keepLogin ? '' : 'off'}"><span><b>${esc(s.label)}</b>
      <small>${esc(s.site)} · ${s.dropAfterJob ? '지금 작업이 끝나면 지워요' : s.saved ? esc(day(s.expiresAt)) + '까지 유지' : (s.keepLogin ? '저장된 로그인 없음' : '로그인 유지 꺼짐')}${s.lastUsedAt ? ' · 최근 사용 ' + esc(day(s.lastUsedAt)) : ''}</small></span>
      <label class="switch"><input type="checkbox" data-keep="${esc(s.site)}"${s.keepLogin ? ' checked' : ''}> 유지</label>
      ${s.saved ? `<button type="button" data-forget="${esc(s.site)}">지우기</button>` : ''}</li>`).join('') : '<li>아직 학원 PC가 로그인한 사이트가 없습니다.</li>';
  }

  async function load() {
    try { render(await api('/memory')); } catch (e) { say(e.message); }
  }
  // 바꾸거나 지우면 금고 화면 전체(맨 위 목록·요약 포함)가 다시 읽는다. 이 칸도 같은 신호로 다시 읽는다.
  const changed = () => document.dispatchEvent(new CustomEvent('codi-vault-changed'));
  document.addEventListener('codi-vault-changed', load);

  document.addEventListener('submit', async (ev) => {
    const form = ev.target.closest('form[data-field]');
    if (!form) return;
    ev.preventDefault();
    const value = form.elements.value.value;
    try {
      await api('/profile', json('PUT', { field: form.dataset.field, value, itemId: form.dataset.item || null }));
      say('저장했습니다.');
      changed();
    } catch (e) { say(e.message); }
    form.reset();
  });

  document.addEventListener('change', async (ev) => {
    const box = ev.target.closest('[data-keep]');
    if (!box) return;
    if (!box.checked && !confirm('이 사이트 로그인 유지를 끄고 저장된 로그인 상태를 지울까요?')) { box.checked = true; return; }
    try { await api('/sites', json('PUT', { site: box.dataset.keep, keepLogin: box.checked })); say(''); } catch (e) { say(e.message); }
    changed();
  });

  document.addEventListener('click', async (ev) => {
    const forget = ev.target.closest('[data-forget]');
    const remove = ev.target.closest('[data-remove]');
    try {
      if (forget && confirm('저장된 로그인 상태를 지울까요? 다음 작업 때 다시 로그인합니다.')) {
        await api('/sessions?site=' + encodeURIComponent(forget.dataset.forget), { method: 'DELETE' });
        changed();
      }
      if (remove && confirm('이 배송지를 지울까요?')) {
        await api('/items/' + encodeURIComponent(remove.dataset.remove), { method: 'DELETE' });
        changed();
      }
    } catch (e) { say(e.message); }
  });

  $('#shippingAdd').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const f = ev.target;
    try {
      await api('/profile', json('PUT', { field: 'SHIPPING_ADDRESS', value: f.elements.value.value, label: f.elements.label.value || null }));
      say('배송지를 더했습니다.');
      changed();
    } catch (e) { say(e.message); }
    f.reset();
  });

  load();
})();
