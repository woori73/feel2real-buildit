// 코디 설정 「비서 고르기」(원장 결정 2026-12-15): 고정 비서 7곳은 보이기만(아직 안 나온 네이버 버드는 「(곧)」), 선택 비서(ChatGPT dots·Claude 듀엣·그록)는 켜기/끄기,
// 그 밖의 비서는 원장이 이름과 닿는 길(비서방 링크 또는 휴대폰 앱)을 적어 추가·고치기·지우기(지우면 바로 사라짐).
// 코디는 일마다 고정 비서와 켠 비서 중 가장 잘할 두 곳에 함께 묻고 먼저 맞게 끝낸 답으로 이어 간다.
(function (root) {
  'use strict';
  const API = '/api/dashboard/codi-agent/assistant-catalog/lineup';

  /** 설정 줄 오른쪽 회색 값: 「고정 6 · 켠 비서 2」(아직 안 나온 비서는 세지 않음). */
  function summaryText(view) {
    const fixed = Array.isArray(view?.fixed) ? view.fixed.filter(r => !r.coming).length : 0;
    const on = [...(view?.optional || []), ...(view?.added || [])].filter(r => r?.enabled).length;
    return `고정 ${fixed}` + (on ? ` · 켠 비서 ${on}` : '');
  }

  /** 고정 비서 이름 줄: 아직 안 나온 비서는 「(곧)」을 붙여 함께 보인다. */
  function fixedText(view) {
    return (Array.isArray(view?.fixed) ? view.fixed : []).map(r => r.label + (r.coming ? ' (곧)' : '')).join(' · ');
  }

  /** 닿는 길 한 줄. */
  function reachText(row) {
    if (row?.reach === 'APP') return '휴대폰 앱' + (row.appName ? ` · ${row.appName}` : row.androidPackage ? ` · ${row.androidPackage}` : '');
    return '비서방 링크';
  }

  /** 추가·고치기 폼 값 → 서버 본문. 빈 칸은 null(서버가 앞뒤 공백을 자르고 검사한다). */
  function formBody(fields) {
    const value = key => {
      const v = typeof fields?.[key] === 'string' ? fields[key].trim() : '';
      return v || null;
    };
    return { name: value('name'), reach: fields?.reach === 'APP' ? 'APP' : 'ROOM_LINK', androidPackage: value('androidPackage'),
      appName: value('appName'), goodAt: value('goodAt') };
  }

  /** 서버 오류 본문에서 한국어 안내만(영어 오류 문구는 「저장하지 못했어요.」). */
  function errorText(body) {
    let text = String(body ?? '');
    try { const j = JSON.parse(text); text = j.message || j.detail || j.reason || ''; } catch (e) { /* 평문 */ }
    return /[가-힣]/.test(text) && !/[A-Za-z]{4,}/.test(text) ? text : '저장하지 못했어요.';
  }

  const api = { summaryText, fixedText, reachText, formBody, errorText };
  if (typeof module !== 'undefined' && module.exports) { module.exports = api; return; }
  root.codiAssistantLineup = api;

  const open = document.getElementById('codiLineupOpen');
  const panel = document.getElementById('codiLineup');
  if (!open || !panel) return;
  const value = document.getElementById('codiLineupValue');
  const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const status = panel.querySelector('[data-lineup-status]');
  let editing = null;

  async function call(path, method, body) {
    const res = await fetch(API + path, { method: method || 'GET', credentials: 'same-origin',
      headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined });
    if (!res.ok) throw new Error(errorText(await res.text()));
    return res.json();
  }

  function render(view) {
    if (value) value.textContent = summaryText(view);
    panel.querySelector('[data-lineup-fixed]').textContent = fixedText(view);
    panel.querySelector('[data-lineup-optional]').innerHTML = (view.optional || []).map(r => `<label class="codi-lineup-item">
      <span><b>${esc(r.label)}</b><small>${esc(r.goodAt)}</small></span>
      <input type="checkbox" data-optional="${esc(r.id)}" ${r.enabled ? 'checked' : ''} aria-label="${esc(r.label)} 켜기"></label>`).join('');
    panel.querySelector('[data-lineup-added]').innerHTML = (view.added || []).length ? view.added.map(r => `<div class="codi-lineup-item">
      <span><b>${esc(r.label)}</b><small>${esc(reachText(r))}${r.goodAt ? ' · ' + esc(r.goodAt) : ''}</small></span>
      <input type="checkbox" data-added-switch="${esc(r.id)}" ${r.enabled ? 'checked' : ''} aria-label="${esc(r.label)} 켜기">
      <button type="button" data-edit="${esc(r.id)}">고치기</button>
      <button type="button" data-delete="${esc(r.id)}">지우기</button></div>`).join('') : '<p class="codi-lineup-empty">추가한 비서가 없어요.</p>';
    panel._view = view;
  }

  async function load() {
    try { render(await call('')); } catch (e) { status.textContent = e.message; }
  }

  open.addEventListener('click', () => {
    panel.hidden = !panel.hidden;
    open.setAttribute('aria-expanded', String(!panel.hidden));
    if (!panel.hidden) load();
  });

  panel.addEventListener('change', async event => {
    const box = event.target;
    try {
      if (box.dataset.optional) render(await call('/optional/' + encodeURIComponent(box.dataset.optional), 'PUT', { enabled: box.checked }));
      if (box.dataset.addedSwitch) {
        const row = (panel._view?.added || []).find(r => r.id === box.dataset.addedSwitch);
        if (row) render(await call('/added/' + encodeURIComponent(row.id), 'PUT', { ...formBody(row), reach: row.reach, enabled: box.checked }));
      }
      status.textContent = '';
    } catch (e) { box.checked = !box.checked; status.textContent = e.message; }
  });

  const form = panel.querySelector('form');
  panel.addEventListener('click', async event => {
    const edit = event.target.closest('[data-edit]');
    const del = event.target.closest('[data-delete]');
    if (edit) {
      const row = (panel._view?.added || []).find(r => r.id === edit.dataset.edit);
      if (!row) return;
      editing = row.id;
      for (const k of ['name', 'androidPackage', 'appName', 'goodAt']) form.elements[k].value = row[k === 'name' ? 'label' : k] || '';
      form.elements.reach.value = row.reach || 'ROOM_LINK';
      form.querySelector('button').textContent = '고치기 저장';
      form.elements.name.focus();
    }
    if (del) {
      try { render(await call('/added/' + encodeURIComponent(del.dataset.delete), 'DELETE')); status.textContent = '지웠어요.'; }
      catch (e) { status.textContent = e.message; }
    }
  });

  form.addEventListener('submit', async event => {
    event.preventDefault();
    const body = formBody(Object.fromEntries(new FormData(form)));
    try {
      render(editing ? await call('/added/' + encodeURIComponent(editing), 'PUT', body) : await call('/added', 'POST', body));
      status.textContent = editing ? '고쳤어요.' : '추가했어요.';
      editing = null;
      form.reset();
      form.querySelector('button').textContent = '비서 추가';
    } catch (e) { status.textContent = e.message; }
  });
})(typeof window !== 'undefined' ? window : globalThis);
