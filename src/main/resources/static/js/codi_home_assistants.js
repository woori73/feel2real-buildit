// 코디 첫 화면 「연결할 수 있는 비서」(원장 지시 2026-12-13): 빈 대화에서 코디와 이어지는 주요 비서 앱을 잘하는 일·아쉬운 점 한 줄씩과 함께
// 보이고, 단추 하나로 다음 일을 한다 — 설치 안 됨 「받기」 · 설치됐지만 비서방에 없음 「비서방에 들이기」 · 비서방에 있음 「사용」.
// 글은 모두 서버 목록(assistant-catalog.json)에서 온다. 목록·설치 여부·누름·진행 안내는 사이드 메뉴 권장 비서(codi_menu_assistants.js)와
// 같은 흐름을 쓴다(그 스크립트가 'codi-assistants'·'codi-assistant-note' 이벤트를 보내고, 누름은 codiMenuAssistants.act로 넘긴다).
// 「받기」: 코디 도우미가 연결돼 있으면 Play 상세 화면에서 무료 「설치」를 누르고, 설치가 끝나면 비서방 초대까지 이어 간다.
// 연결이 없으면 Play 화면을 열고, 코디로 돌아와 설치가 확인되면 비서방 초대를 이어 간다. 비서 앱 안 로그인은 언제나 사용자가 한다.
(function (root) {
  'use strict';
  const OPEN_KEY = 'codi-home-assistants-open';

  /** 카드 상태: coming(곧 나옴) · joined(비서방에 있음) · installed(이 휴대폰에 설치됨) · missing(설치 안 됨 또는 웹에서 모름). */
  function homeState(item, installed) {
    if (item?.status !== 'AVAILABLE') return 'coming';
    const pkg = item.androidPackage;
    const known = pkg && installed && Object.prototype.hasOwnProperty.call(installed, pkg);
    if (known && !installed[pkg]) return 'missing';
    if (item.state === 'ACTIVE') return 'joined';
    return known ? 'installed' : 'missing';
  }

  /** 카드의 단추 하나. 곧 나올 비서는 단추가 없다. */
  function homeButton(state) {
    return { missing: { action: 'install', label: '받기' }, installed: { action: 'invite', label: '비서방에 들이기' },
      joined: { action: 'use', label: '사용' } }[state] || null;
  }

  /** 「사용」을 누르면: 이 휴대폰에 설치된 비서는 그 앱을 열고, 설치 여부를 모르면(웹) 비서방을 연다. */
  function useAction(item, installed) {
    return item?.androidPackage && installed?.[item.androidPackage] === true ? 'open' : 'room';
  }

  /** 이름 옆 작은 표시. */
  function chip(item, state) {
    if (state === 'coming') {
      const m = /^\d{4}-(\d{2})-(\d{2})/.exec(String(item?.availableFrom || ''));
      return m ? Number(m[1]) + '월 ' + Number(m[2]) + '일부터' : '곧 나와요';
    }
    return { joined: '비서방에 있어요', installed: '설치됨' }[state] || '';
  }

  /** 지금 부를 수 있는 비서 먼저, 같은 순서 유지. */
  function homeRows(items) {
    const list = Array.isArray(items) ? items.filter(Boolean) : [];
    return [...list.filter(i => i.status === 'AVAILABLE'), ...list.filter(i => i.status !== 'AVAILABLE')];
  }

  /** 첫 화면인가: 사용자가 아직 아무 말도 하지 않은 대화(코디 인사만 있어도 첫 화면). */
  function emptyConversation(log) {
    return !log || !log.querySelector('.codi-question');
  }

  const api = { OPEN_KEY, homeState, homeButton, useAction, chip, homeRows, emptyConversation };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiHomeAssistants = api;

  const doc = root.document;
  const box = doc.getElementById('codiHomeAssistants'), list = doc.getElementById('codiHomeAssistantList');
  const log = doc.getElementById('codiWorkLog');
  if (!box || !list) return;
  const notes = new Map();
  let items = [], installed = {};

  function remembered() {
    try { return root.localStorage.getItem(OPEN_KEY) !== 'closed'; } catch (_) { return true; }
  }
  box.open = remembered();
  box.addEventListener('toggle', () => {
    try { root.localStorage.setItem(OPEN_KEY, box.open ? 'open' : 'closed'); } catch (_) { /* 이 기기에서만 기억 */ }
  });

  function act(item, action) {
    const menu = root.codiMenuAssistants;
    if (!menu?.act) return;
    menu.act(item, action === 'use' ? useAction(item, installed) : action);
  }

  function paintNote(id) {
    const note = list.querySelector('[data-home-note="' + CSS.escape(id) + '"]');
    if (!note) return;
    note.textContent = notes.get(id) || '';
    note.hidden = !note.textContent;
  }

  function text(tag, className, value) {
    const node = doc.createElement(tag);
    node.className = className;
    node.textContent = value;
    return node;
  }

  function render() {
    const rows = homeRows(items);
    list.replaceChildren();
    for (const item of rows) {
      const state = homeState(item, installed);
      const li = doc.createElement('li');
      li.className = 'codi-home-card';
      li.dataset.assistant = item.id;
      li.dataset.state = state;
      const body = doc.createElement('div');
      body.className = 'codi-home-body';
      const head = doc.createElement('p');
      head.className = 'codi-home-name';
      head.append(text('strong', '', item.name));
      const mark = chip(item, state);
      if (mark) head.append(text('span', 'codi-home-chip', mark));
      body.append(head, text('p', 'codi-home-good', item.goodAt || ''));
      if (item.weakAt) body.append(text('p', 'codi-home-weak', item.weakAt));
      li.append(body);
      const button = homeButton(state);
      if (button) {
        const b = doc.createElement('button');
        b.type = 'button';
        b.className = 'codi-home-act';
        b.dataset.action = button.action;
        b.textContent = button.label;
        b.setAttribute('aria-label', item.name + ' ' + button.label);
        b.addEventListener('click', () => act(item, button.action));
        li.append(b);
      }
      const note = text('p', 'codi-home-note', '');
      note.dataset.homeNote = item.id;
      note.setAttribute('role', 'status');
      note.hidden = true;
      li.append(note);
      list.append(li);
      paintNote(item.id);
    }
    toggle();
  }

  function toggle() {
    box.hidden = !items.length || !emptyConversation(log);
  }

  root.addEventListener('codi-assistants', event => {
    items = event.detail?.items || [];
    installed = event.detail?.installed || {};
    render();
  });
  root.addEventListener('codi-assistant-note', event => {
    const id = event.detail?.id;
    if (!id) return;
    if (event.detail.text) notes.set(id, event.detail.text); else notes.delete(id);
    paintNote(id);
  });
  // 사용자가 말을 하면 접고(대화가 첫 화면을 밀어내지 않게), 「새 대화」로 비우면 다시 보인다.
  if (log && root.MutationObserver) new root.MutationObserver(toggle).observe(log, { childList: true, subtree: true });
})(typeof window !== 'undefined' ? window : null);
