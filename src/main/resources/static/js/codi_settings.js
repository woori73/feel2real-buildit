(() => {
  'use strict';
  const $ = (s) => document.querySelector(s);
  const say = (t) => { $('#message').textContent = t || ''; };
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

  const time = (v) => (v ? String(v).replace('T', ' ').slice(0, 16) : '');
  const STATUS = { PENDING: '기다리는 중', APPROVED: '승인', DENIED: '거절', EXPIRED: '15분 무응답' };

  const lgForm = $('#lgKeyForm');
  if (lgForm) lgForm.addEventListener('submit', async event => {
    event.preventDefault();
    const input = lgForm.elements.pat;
    const button = lgForm.querySelector('button');
    if (button.disabled) return;
    const request = json('PUT', {pat: input.value.trim()});
    input.value = '';
    button.disabled = true;
    try {
      await api('/lg-thinq', request);
      await load();
    } catch {
      $('#lgKeyStatus').textContent = '저장하지 못했어요. 금고 상태와 열쇠를 확인해 주세요.';
    } finally {
      button.disabled = false;
    }
  });

  function render(o) {
    if (lgForm) {
      const item = o.items.find(i => i.kind === 'LG_PAT');
      $('#lgKeyStatus').textContent = item ? item.hint : '설정에서 LG 열쇠를 붙여 넣어 주세요';
      lgForm.querySelector('button').disabled = !o.ready;
    }
    $('#notReady').hidden = o.ready;
    $('#vaultSummary').textContent = `저장된 것 ${o.savedCount ?? o.items.length}개` + (o.usedToday ? ` · 오늘 코디가 ${o.usedToday}번 썼어요` : '');
    for (const box of document.querySelectorAll('[data-switch]')) box.checked = !!o.switches[box.dataset.switch];
    $('#passwordBox').hidden = !o.switches.password;
    $('#cardBox').hidden = !o.switches.card;
    $('#certificateBox').hidden = !o.switches.certificate;
    $('#alerts').innerHTML = o.alerts.map((a) => `<p>${esc(a.message)}</p>`).join('');
    $('#items').innerHTML = o.items.length ? o.items.map((i) => `<li class="${i.enabled ? '' : 'off'}"><span><b>${esc(i.label)} · ${esc(i.kindLabel)}</b>
      <small>${i.siteLabel ? esc(i.siteLabel) + ' · ' : ''}${esc(i.hint)}${i.expiresOn ? ' · 만료 ' + esc(day(i.expiresOn)) + ` (${esc(i.daysLeft)}일)` : ''}${i.enabled ? '' : ' · 사용 꺼짐'}</small></span>
      <button type="button" data-delete="${esc(i.id)}">삭제</button></li>`).join('') : '<li>저장된 항목이 없습니다.</li>';
    $('#devices').innerHTML = o.devices.length ? o.devices.map((d) => `<li><span><b>${esc(d.name)}</b><small>연결 ${esc(day(d.createdAt))}${d.lastUsedAt ? ' · 최근 사용 ' + esc(day(d.lastUsedAt)) : ''}</small></span>
      <button type="button" data-device="${esc(d.id)}">연결 해제</button></li>`).join('') : '<li>연결된 PC가 없습니다.</li>';
  }

  async function load() {
    try {
      render(await api(''));
      const events = await api('/events');
      $('#events').innerHTML = events.length ? events.map((e) => `<li><span>${esc(e.actionLabel)}${e.label ? ' · ' + esc(e.label) : ''}${e.kindLabel ? ' ' + esc(e.kindLabel) : ''}
        <small>${esc(String(e.at).replace('T', ' ').slice(0, 16))}${e.purpose && e.action === 'USE' ? ' · ' + esc(e.purpose) : ''}</small></span></li>`).join('') : '<li>기록이 없습니다.</li>';
      const approvals = await api('/approvals');
      $('#approvals').innerHTML = approvals.length ? approvals.map((a) => `<li><span>${esc(time(a.createdAt))} · ${esc(a.siteLabel)} · ${esc(a.purposeLabel)}
        <small>${a.autoApproved ? '자동 승인(오늘 승인됨)' : esc(STATUS[a.status] || a.status)}${a.decidedAt && !a.autoApproved ? ' ' + esc(time(a.decidedAt).slice(11)) : ''}</small></span></li>`).join('') : '<li>승인 기록이 없습니다.</li>';
    } catch (e) { say(e.message); }
    document.dispatchEvent(new CustomEvent('codi-vault-loaded'));
  }
  document.addEventListener('codi-vault-changed', load);
  // 지운 뒤에는 금고 화면 전체(맨 위 목록·요약·로그인 유지·열쇠 한곳)가 다시 읽는다.
  const changed = () => document.dispatchEvent(new CustomEvent('codi-vault-changed'));

  document.addEventListener('change', async (ev) => {
    const box = ev.target.closest('[data-switch]');
    if (!box) return;
    try { await api('/settings', json('PUT', { [box.dataset.switch]: box.checked })); say(''); } catch (e) { say(e.message); }
    load();
  });

  document.addEventListener('click', async (ev) => {
    const del = ev.target.closest('[data-delete]');
    const dev = ev.target.closest('[data-device]');
    try {
      if (del && confirm('이 항목을 삭제할까요?')) { await api('/items/' + encodeURIComponent(del.dataset.delete), { method: 'DELETE' }); changed(); }
      if (dev && confirm('이 PC 연결을 끊을까요?')) { await api('/devices/' + encodeURIComponent(dev.dataset.device), { method: 'DELETE' }); changed(); }
    } catch (e) { say(e.message); }
  });

  function submitter(id, send) {
    $(id).addEventListener('submit', async (ev) => {
      ev.preventDefault();
      const form = ev.target;
      try {
        await send(form);
        // 「열쇠 한곳」에서 바꾸기로 연 경우: 새 값을 저장한 뒤 예전 항목을 지운다.
        const old = form.dataset.replaces;
        delete form.dataset.replaces;
        if (old) await api('/items/' + encodeURIComponent(old), { method: 'DELETE' });
        form.reset(); say('저장했습니다.'); load();
        document.dispatchEvent(new CustomEvent('codi-vault-changed'));
      } catch (e) { say(e.message); }
    });
  }
  const fields = (form) => Object.fromEntries(new FormData(form).entries());
  submitter('#passwordForm', (f) => api('/passwords', json('POST', fields(f))));
  submitter('#cardForm', (f) => api('/cards', json('POST', fields(f))));
  submitter('#certificateForm', (f) => {
    const data = new FormData(f);
    if (!data.get('expiresOn')) data.delete('expiresOn');
    return api('/certificates', { method: 'POST', body: data });
  });
  $('#deviceForm').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    try {
      const issued = await api('/devices', json('POST', fields(ev.target)));
      ev.target.reset();
      const out = $('#deviceToken');
      out.hidden = false;
      out.textContent = `${issued.notice}\n${issued.token}`;
      load();
    } catch (e) { say(e.message); }
  });
  $('#deleteAll').addEventListener('click', async () => {
    if (!confirm('금고의 비밀번호·카드·인증서·LG 열쇠·내 정보·로그인 유지를 모두 지우고 PC 연결도 끊습니다. 되돌릴 수 없습니다. 계속할까요?')) return;
    try { const r = await api('?confirm=ALL', { method: 'DELETE' }); say(`${r.deleted}개를 삭제했습니다.`); changed(); } catch (e) { say(e.message); }
  });
  load();
})();
