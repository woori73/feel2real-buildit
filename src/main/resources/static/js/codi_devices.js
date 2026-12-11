// 학원 기기 화면: 기기마다 카드 하나. 저장·수정은 코디 대화의 승인 카드로 하고, 여기서는 보기와 [지우기]만 한다.
(function (root) {
  'use strict';
  const API = '/api/dashboard/codi-agent/devices';
  const FACTS = [['serviceContact', 'A/S'], ['warrantyUntil', '보증 끝'], ['installedOn', '설치·구입'], ['vaultItemName', '코디 금고']];
  const NOTES = [['troubleshootingNote', '고장 났을 때'], ['usageNote', '사용법'], ['contractNote', '계정·계약 메모']];

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  /** 기기 한 대 → 카드(li). 값은 모두 textContent로만 넣는다. */
  function card(d) {
    const li = el('li', 'cd-card');
    li.dataset.id = d.deviceId;
    const head = el('div', 'cd-head');
    head.append(el('h2', null, d.name));
    if (d.kind) head.append(el('span', 'cd-kind', d.kind));
    li.append(head);
    const meta = [d.makerModel, d.location].filter(Boolean).join(' · ');
    if (meta) li.append(el('p', 'cd-meta', meta));
    const facts = el('dl', 'cd-facts');
    for (const [key, label] of FACTS) {
      if (!d[key]) continue;
      const row = el('div');
      row.append(el('dt', null, label), el('dd', null, d[key]));
      facts.append(row);
    }
    if (facts.childElementCount) li.append(facts);
    for (const [key, label] of NOTES) {
      if (!d[key]) continue;
      const details = el('details');
      details.append(el('summary', null, label), el('p', 'cd-note', d[key]));
      li.append(details);
    }
    const files = (d.attachmentIds || []).filter(id => /^[0-9a-f-]{36}$/.test(id));
    if (files.length) {
      const box = el('p', 'cd-files');
      files.forEach((id, i) => {
        const a = el('a', null, '첨부 ' + (i + 1));
        a.href = '/codi/inbox/' + id + '/file';
        box.append(a);
      });
      li.append(box);
    }
    const foot = el('div', 'cd-foot');
    foot.append(el('small', 'cd-source', d.sourceLabels && d.sourceLabels.length ? '출처 · ' + d.sourceLabels.join(' · ') : ''));
    const remove = el('button', 'cd-delete', '지우기');
    remove.type = 'button';
    remove.dataset.name = d.name;
    foot.append(remove);
    li.append(foot);
    return li;
  }

  const api = { card };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || typeof document === 'undefined') return;

  const list = document.getElementById('cdList'), empty = document.getElementById('cdEmpty');
  const status = document.getElementById('cdStatus');

  function showEmpty() {
    empty.hidden = list.childElementCount > 0;
  }

  async function load() {
    try {
      const response = await fetch(API, { credentials: 'same-origin', cache: 'no-store' });
      if (!response.ok) throw Error();
      const devices = await response.json();
      list.replaceChildren(...devices.map(card));
      showEmpty();
    } catch (e) {
      status.textContent = '학원 기기를 불러오지 못했어요. 다시 열어 주세요.';
    }
  }

  list.addEventListener('click', async event => {
    const button = event.target.closest('.cd-delete');
    if (!button) return;
    const item = button.closest('[data-id]');
    if (!item || !window.confirm(`「${button.dataset.name}」을(를) 학원 기기에서 지울까요?`)) return;
    button.disabled = true;
    try {
      const response = await fetch(API + '/' + encodeURIComponent(item.dataset.id), { method: 'DELETE', credentials: 'same-origin' });
      if (!response.ok) throw Error();
      item.remove();
      showEmpty();
      status.textContent = '지웠어요.';
    } catch (e) {
      button.disabled = false;
      status.textContent = '지우지 못했어요. 다시 해 주세요.';
    }
  });
  load();
})(typeof window !== 'undefined' ? window : null);
