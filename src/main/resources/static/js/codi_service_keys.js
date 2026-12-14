// 「열쇠 한곳」: 서버 열쇠(관리자만)와 금고의 웹사이트 로그인·카드·인증서를 한 목록에 보여 준다. 값은 어디에도 보이지 않는다.
(() => {
  'use strict';
  const box = document.getElementById('keysOnePlace');
  if (!box) return;
  const admin = box.dataset.admin === 'true';
  const $ = (s) => document.querySelector(s);
  const say = (t) => { const m = $('#message'); if (m) m.textContent = t || ''; };
  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const day = (v) => (v ? String(v).slice(0, 10) : '');
  const FORM_BY_KIND = { PASSWORD: '#passwordForm', CARD: '#cardForm', CERTIFICATE: '#certificateForm', LG_PAT: '#lgKeyForm' };
  const BOX_BY_KIND = { PASSWORD: '#passwordBox', CARD: '#cardBox', CERTIFICATE: '#certificateBox' };
  let serverKeys = [];

  async function call(url, options = {}) {
    const res = await fetch(url, { credentials: 'same-origin', ...options });
    if (!res.ok) {
      let text = await res.text();
      try { const j = JSON.parse(text); text = j.message || j.detail || text; } catch (e) { /* 평문 응답 */ }
      throw new Error(text || '요청을 처리하지 못했습니다.');
    }
    return res.status === 204 ? null : res.json().catch(() => null);
  }
  const keyApi = (path, options) => call('/api/admin/service-keys' + path, options);
  const json = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

  function serverRow(k) {
    const meta = [k.usedFor, k.statusLabel, k.updatedAt ? '바꾼 날 ' + day(k.updatedAt) : '', k.apply, k.note].filter(Boolean).map(esc).join(' · ');
    return `<li data-key-row="${esc(k.name)}"><span><b>${esc(k.label)}</b><small>${meta}</small></span>
      <span class="actions"><button type="button" data-key-change="${esc(k.name)}">바꾸기</button>
      ${k.status === 'SET' ? `<button type="button" data-key-clear="${esc(k.name)}">지우기</button>` : ''}</span></li>`;
  }

  function itemRow(i) {
    const meta = [i.siteLabel || i.kindLabel, '넣음', i.createdAt ? '바꾼 날 ' + day(i.createdAt) : '',
      i.expiresOn ? '만료 ' + day(i.expiresOn) : '', i.enabled ? '' : '사용 꺼짐'].filter(Boolean).map(esc).join(' · ');
    const change = FORM_BY_KIND[i.kind] ? `<button type="button" data-item-change="${esc(i.id)}" data-kind="${esc(i.kind)}"
      data-label="${esc(i.label)}" data-site="${esc(i.site || '')}">바꾸기</button>` : '';
    return `<li><span><b>${esc(i.label)} · ${esc(i.kindLabel)}</b><small>${meta}</small></span><span class="actions">${change}</span></li>`;
  }

  async function load() {
    const parts = [];
    try {
      if (admin) {
        const listing = await keyApi('');
        serverKeys = listing.keys;
        parts.push(...serverKeys.map(serverRow));
        $('#backupBox').hidden = false;
        $('#backupStatus').textContent = `${listing.backup.repo} · ${listing.backup.status}`;
      }
      const vault = await call('/api/codi/vault');
      parts.push(...(vault.items || []).map(itemRow));
      $('#keyRows').innerHTML = parts.length ? parts.join('') : '<li>아직 넣은 열쇠가 없습니다.</li>';
    } catch (e) { say(e.message); }
  }

  function openChange(name) {
    const li = box.querySelector(`[data-key-row="${CSS.escape(name)}"]`);
    if (!li || li.querySelector('form')) return;
    const k = serverKeys.find((x) => x.name === name) || {};
    const form = document.createElement('form');
    form.className = 'row';
    form.autocomplete = 'off';
    form.innerHTML = `${k.warning ? `<p class="warn">${esc(k.warning)}</p>` : ''}
      <input name="value" type="password" autocomplete="new-password" spellcheck="false" required maxlength="8192" aria-label="${esc(k.label)} 새 값">
      <button class="primary">저장</button><button type="button" data-cancel>취소</button>`;
    form.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      const input = form.elements.value;
      if (name === 'JWT_SECRET' && !confirm('로그인 서명 열쇠를 바꾸면 다음 서버 재시작 때 모든 사람이 로그아웃됩니다. 계속할까요?')) return;
      const request = json('PUT', { value: input.value });
      input.value = '';
      try { await keyApi('/' + encodeURIComponent(name), request); say('넣었습니다.'); load(); } catch (e) { say(e.message); }
    });
    form.querySelector('[data-cancel]').addEventListener('click', () => form.remove());
    li.appendChild(form);
    form.elements.value.focus();
  }

  function openItemChange(btn) {
    const kind = btn.dataset.kind;
    const panel = BOX_BY_KIND[kind] && $(BOX_BY_KIND[kind]);
    if (panel) panel.hidden = false;
    const form = $(FORM_BY_KIND[kind]);
    if (!form) return;
    if (kind !== 'LG_PAT') form.dataset.replaces = btn.dataset.itemChange;
    if (form.elements.label) form.elements.label.value = btn.dataset.label;
    if (form.elements.site && btn.dataset.site) form.elements.site.value = btn.dataset.site;
    form.scrollIntoView({ behavior: 'smooth', block: 'center' });
    say('새 값을 넣고 저장하면 예전 값은 지워집니다.');
  }

  box.addEventListener('click', async (ev) => {
    const change = ev.target.closest('[data-key-change]');
    const clear = ev.target.closest('[data-key-clear]');
    const item = ev.target.closest('[data-item-change]');
    if (change) openChange(change.dataset.keyChange);
    if (item) openItemChange(item);
    if (clear && confirm('금고 값을 지우고 서버 설정으로 돌아갈까요?')) {
      try { await keyApi('/' + encodeURIComponent(clear.dataset.keyClear), { method: 'DELETE' }); say('지웠습니다.'); load(); } catch (e) { say(e.message); }
    }
  });

  const backupNow = $('#backupNow');
  if (backupNow) backupNow.addEventListener('click', async () => {
    try { const r = await keyApi('/backup', { method: 'POST' }); say(r.status); load(); } catch (e) { say(e.message); }
  });
  const restoreOpen = $('#restoreOpen');
  if (restoreOpen) restoreOpen.addEventListener('click', () => { $('#restoreForm').hidden = false; });
  const restoreForm = $('#restoreForm');
  if (restoreForm) restoreForm.addEventListener('submit', async (ev) => {
    ev.preventDefault();
    if (!confirm('백업에 있는 열쇠 중 지금 없는 것만 넣습니다(있는 값은 그대로). 계속할까요?')) return;
    const request = json('POST', { githubToken: restoreForm.elements.githubToken.value });
    restoreForm.reset();
    try {
      const r = await keyApi('/restore', request);
      say(`되살렸습니다: 서버 열쇠 ${r.serviceKeys}개 · 금고 항목 ${r.vaultItems}개 (이미 있어 건너뜀 ${r.skipped}개)`);
      restoreForm.hidden = true;
      load();
    } catch (e) { say(e.message); }
  });

  document.addEventListener('codi-vault-changed', load);
  load();
})();
