// 코디 사이드 메뉴 「권장 비서」(원장 지시 2026-12-12): 비서방 아래에 권장 비서와 상태를 보이고, 한 번 누르면 다음 일로 이어 간다.
// 활동 중(비서방에 들어와 일함) · 사용(이 휴대폰에 설치됨) · 표시 없음(설치 안 됨) · 곧(아직 안 나옴).
// 설치 안 됨 → 스토어 화면을 열고(코디 도우미가 연결돼 있으면 「설치」까지 맡김), 코디로 돌아오면 설치를 다시 확인해 비서방 초대를 이어 간다.
// 설치됨 → 「사용」: 누르면 그 비서 앱을 바로 연다(원장 2026-12-12 — 퍼플렉시티를 누르면 비서방으로 가던 것을 고침).
//   비서방은 줄 오른쪽 작은 「비서방」(이미 활동 중) 또는 「초대」(아직 방에 없음, 기존 codi_assistant_gather.js 초대 흐름)로 따로 간다.
// 설치 여부를 모르는 웹에서 활동 중 → 비서방. 목록·초대는 서버에서만 받는다.
// 초대 뒤 코디로 돌아왔는데 그 비서가 아직 들어오지 않았으면(첫 화면 때문에 지시문이 빠진 경우) [다시 보내기] 줄을 보인다.
// 읽기만 하는 비서(join READ, 예: 퍼플렉시티)는 그 앱의 답을 붙여 넣으면 코디가 비서방에 「· 코디 전달」로 옮긴다(2026-12-12 실기기).
// 코디 첫 화면 비서 목록(codi_home_assistants.js, 원장 2026-12-13)도 이 흐름을 그대로 쓴다: 목록·설치 여부는 'codi-assistants' 이벤트로,
// 줄 안내는 'codi-assistant-note' 이벤트로 함께 보내고, 누름은 codiMenuAssistants.act로 받는다.
// 코디 도우미가 뒤에서 설치·초대하는 동안에는 목록을 몇 초마다 다시 받아 서버의 진행 한 줄(progress)을 보인다.
(function (root) {
  'use strict';
  const API = '/api/dashboard/codi-agent/assistant-catalog';
  const MAX_ROWS = 6;

  /**
   * 줄 상태: installed · none · active · unknown · coming.
   * 휴대폰이 설치 여부를 알면 그것이 먼저다(설치된 비서는 활동 중이어도 「사용」 = 앱 열기). 2026-12-12 원장: 활동 중(ACTIVE)이
   * 설치보다 앞서 퍼플렉시티를 누르면 비서방으로 갔다. 설치 여부를 모르는 웹·아이폰에서만 활동 중(→ 비서방)·모름을 쓴다.
   */
  function rowState(item, installed) {
    if (item?.status !== 'AVAILABLE') return 'coming';
    const pkg = item.androidPackage;
    if (pkg && installed && Object.prototype.hasOwnProperty.call(installed, pkg)) return installed[pkg] ? 'installed' : 'none';
    return item.state === 'ACTIVE' ? 'active' : 'unknown';
  }

  /** 오른쪽 표시 글. 설치 안 됨·모름은 표시 없음. */
  function mark(state) {
    return { active: '활동 중', installed: '사용', coming: '곧' }[state] || '';
  }

  /** 한 번 눌렀을 때 할 일: 설치됨은 그 앱 열기. 모르면 비서 모으기 화면(설치·초대 단추가 함께 있음). */
  function tapAction(state) {
    return { active: 'room', installed: 'open', none: 'install', unknown: 'gather' }[state] || null;
  }

  /**
   * 줄 오른쪽 작은 단추(비서방은 따로): 이미 비서방에서 활동 중이면 「비서방」(방 열기),
   * 설치됐지만 아직 방에 없으면 「초대」(비서방 초대). 줄 자체가 비서방으로 가는 활동 중(웹)·곧·설치 안 됨은 없음.
   */
  function secondary(item, state) {
    if (state !== 'installed' && state !== 'none') return null;
    if (item?.join === 'RELAY') return null; // 코디가 대신 묻는 비서는 초대가 없다
    if (item?.state === 'ACTIVE') return { action: 'room', label: '비서방' };
    return state === 'installed' ? { action: 'invite', label: '초대' } : null;
  }

  /** 지금 부를 수 있는 비서 먼저, 최대 MAX_ROWS줄. 넘치면 more. */
  function visibleRows(items, max = MAX_ROWS) {
    const list = Array.isArray(items) ? items : [];
    const ordered = [...list.filter(i => i?.status === 'AVAILABLE'), ...list.filter(i => i?.status !== 'AVAILABLE')];
    return { rows: ordered.slice(0, max), more: ordered.length > max };
  }

  /**
   * 설치를 기다리던 비서 가운데 지금 설치된 것(돌아오면 초대를 이어 간다). 휴대폰이 설치를 알려 주거나,
   * 설치 여부를 모르는 웹에서는 코디 도우미가 설치를 마쳤다고 서버가 알려 줄 때(progress INSTALLED).
   */
  function newlyInstalled(waiting, items, installed) {
    return (items || []).filter(i => waiting.has(i.id)
      && (i.androidPackage && installed?.[i.androidPackage] === true || i.progress?.stage === 'INSTALLED'));
  }

  /** 코디 도우미가 아직 뒤에서 일하는 중인가(목록을 다시 받아 진행 한 줄을 고칠 때). */
  function working(item) {
    return item?.progress?.stage === 'INSTALLING' || item?.progress?.stage === 'INVITING';
  }

  /** 줄 아래 작은 글: 잘하는 일, 읽기만 하는 비서는 방에서 하는 일을 한 줄로 덧붙인다. */
  function subline(item) {
    if (item?.join === 'RELAY') return (item.goodAt ? item.goodAt + ' · ' : '') + '코디가 대신 묻고 답을 옮겨요';
    return item?.join === 'READ' ? (item.goodAt ? item.goodAt + ' · ' : '') + '읽고 답하면 코디가 옮겨요' : item?.goodAt || '';
  }

  /**
   * 초대한 뒤 돌아왔을 때 이어 갈 일: 읽기만 하는 비서는 답 가져오기(relay), 그 밖에 아직 활동 중이 아니면 다시 보내기(retry),
   * 활동 중이면 끝(done).
   */
  function followUp(item) {
    if (!item) return 'done';
    if (item.join === 'READ') return 'relay';
    return item.state === 'ACTIVE' ? 'done' : 'retry';
  }

  /** 다시 보내기 안내 한 줄. */
  function retryText(item) {
    const name = item?.name || '비서';
    return name + ' 첫 화면 때문에 지시문이 안 들어갔다면 [다시 보내기]를 눌러 주세요. 입력칸에 붙여넣기 하면 돼요.';
  }

  const POLL_MS = 3000, POLL_LIMIT = 80;
  const api = { API, MAX_ROWS, POLL_MS, POLL_LIMIT, rowState, mark, tapAction, secondary, visibleRows, newlyInstalled, working,
    subline, followUp, retryText };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiMenuAssistants = api;

  const doc = root.document;
  const $ = id => doc.getElementById(id);
  const list = $('codiMenuAssistants');
  if (!list) return;
  const gather = () => root.codiAssistantGather;
  const waiting = new Set(), invited = new Set(), watched = new Set();
  const notes = new Map(); // id → { text, actions } — 다시 그려도 안내가 남게
  const shown = new Map(); // id → 마지막으로 보인 서버 진행 한 줄
  let items = [], installed = {}, helper = false, loading = null, polls = 0, pollTimer = null;
  let inviting = 0, resumedWhileInviting = false; // 초대가 끝나기 전에 돌아오면 기억했다가 끝난 뒤 이어 간다

  function line(id, text, actions = []) {
    if (text) notes.set(id, { text, actions }); else notes.delete(id);
    paint(id);
    root.dispatchEvent(new CustomEvent('codi-assistant-note', { detail: { id, text: text || '' } }));
  }

  function announce() {
    root.dispatchEvent(new CustomEvent('codi-assistants', { detail: { items, installed, helper } }));
  }

  function paint(id) {
    const note = list.querySelector('[data-note="' + id + '"]');
    if (!note) return;
    const saved = notes.get(id);
    note.replaceChildren();
    note.hidden = !saved;
    if (!saved) return;
    const text = doc.createElement('span');
    text.textContent = saved.text;
    note.append(text);
    for (const node of saved.actions) note.append(node);
  }

  function small(label, onClick) {
    const b = doc.createElement('button');
    b.type = 'button'; b.className = 'codi-assist-act'; b.textContent = label;
    b.addEventListener('click', onClick);
    return b;
  }

  async function sendInvite(item) {
    inviting++;
    try {
      const made = await gather()?.invite?.(item, text => line(item.id, text));
      if (made) invited.add(item.id);
      if (made?.helper) watch(item.id);
    } finally { inviting--; }
    if (!inviting && resumedWhileInviting) { resumedWhileInviting = false; void resumed(); }
  }

  // 코디 도우미가 뒤에서 하는 일: 끝날 때까지(또는 POLL_LIMIT번) 목록을 다시 받아 진행 한 줄을 고치고, 설치가 끝나면 초대를 이어 간다.
  function watch(id) {
    watched.add(id);
    polls = 0;
    if (!pollTimer) pollTimer = root.setTimeout(poll, POLL_MS);
  }

  async function poll() {
    pollTimer = null;
    try { if (await fetchMine()) { render(); await progressed(); } } catch (_) { /* 다음에 다시 */ }
    if (watched.size && ++polls < POLL_LIMIT) pollTimer = root.setTimeout(poll, POLL_MS);
  }

  async function progressed() {
    for (const item of items) {
      const text = item.progress?.text || '';
      if (text && shown.get(item.id) !== text) { shown.set(item.id, text); line(item.id, text); }
      if (!working(item)) watched.delete(item.id);
    }
    for (const item of newlyInstalled(waiting, items, installed)) {
      waiting.delete(item.id);
      await sendInvite(item);
    }
  }

  // 읽기만 하는 비서의 답 가져오기: 붙여 넣은 답을 사용자가 「비서방에 올리기」로 누르면 RELAYED로 올린다.
  async function relayForm(item) {
    const box = doc.createElement('textarea');
    box.className = 'codi-assist-relay';
    box.rows = 4; box.maxLength = 4000;
    box.setAttribute('aria-label', item.name + ' 답 붙여넣기');
    box.placeholder = item.name + ' 답을 길게 눌러 복사한 뒤 여기에 붙여 넣으세요';
    try { const copied = await root.navigator.clipboard?.readText?.(); if (copied && !copied.includes('/r/')) box.value = copied; } catch (_) { /* 직접 붙여넣기 */ }
    const send = small('비서방에 올리기', async () => {
      const body = box.value.trim();
      if (!body) { box.focus(); return; }
      send.disabled = true;
      try {
        const response = await fetch(API + '/' + encodeURIComponent(item.id) + '/relay', { method: 'POST', credentials: 'same-origin',
          cache: 'no-store', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ requestId: 'relay-' + item.id + '-' + Date.now(), body }) });
        if (!response.ok) throw new Error();
        invited.delete(item.id);
        line(item.id, item.name + ' 답을 비서방에 옮겼어요.');
      } catch (_) { send.disabled = false; line(item.id, '옮기지 못했어요. 잠시 후 다시 눌러 주세요.', [box, send]); }
    });
    line(item.id, item.name + ' 답을 붙여 넣고 올려 주세요.', [box, send]);
    box.focus();
  }

  function offerFollowUp(item) {
    const next = followUp(item);
    if (next === 'done') { invited.delete(item.id); line(item.id, ''); return; }
    if (next === 'relay') {
      line(item.id, item.name + '가 답했으면 그 답을 코디로 가져와 비서방에 옮겨요.',
        [small('답 가져오기', () => void relayForm(item)), small('다시 보내기', () => void sendInvite(item))]);
      return;
    }
    line(item.id, retryText(item), [small('다시 보내기', () => void sendInvite(item))]);
  }

  async function openStore(item, plan) {
    const plugin = gather()?.native?.();
    if (plugin && item.androidPackage) {
      try { await plugin.openStore({ pkg: item.androidPackage }); return; } catch (_) { /* 아래로 */ }
    }
    const url = gather()?.storeUrl?.(item, gather()?.platformOf?.(root.navigator?.userAgent)) || item.playUrl || item.iosUrl;
    if (url) root.open(url, '_blank', 'noopener');
  }

  async function install(item) {
    let plan = null;
    try {
      const response = await fetch(API + '/' + encodeURIComponent(item.id) + '/install',
        { method: 'POST', credentials: 'same-origin', cache: 'no-store' });
      if (response.ok) plan = await response.json();
    } catch (_) { /* 스토어는 그대로 연다 */ }
    waiting.add(item.id);
    line(item.id, plan?.note || '설치를 누르면 코디가 이어서 연결해요');
    if (plan?.route === 'HELPER') watch(item.id);
    // 웹에서 도우미가 맡으면 휴대폰이 Play 화면을 직접 연다(이 컴퓨터에 스토어를 열 까닭이 없다).
    if (plan?.route === 'HELPER' && !gather()?.native?.()) return;
    await openStore(item, plan);
  }

  function openRoom() {
    $('codiDrawer')?.close();
    $('codiRoomOpen')?.click();
  }

  // 「사용」: 그 비서 앱을 바로 연다(코디 앱의 CodiAssistants.openApp — 앱 실행 intent). 열지 못하면 한 줄 안내와 「초대」.
  async function openApp(item) {
    const plugin = gather()?.native?.();
    if (plugin?.openApp && item.androidPackage) {
      try { await plugin.openApp({ pkg: item.androidPackage }); line(item.id, ''); return; } catch (_) { /* 아래 안내 */ }
    }
    line(item.id, item.name + ' 앱을 열지 못했어요. 휴대폰에서 직접 열어 주세요.', [small('비서방 초대', () => void sendInvite(item))]);
  }

  function act(item, action) {
    if (action === 'room') openRoom();
    else if (action === 'open') void openApp(item);
    else if (action === 'invite') void sendInvite(item);
    else if (action === 'install') void install(item);
    else if (action === 'gather') $('codiGatherOpen')?.click();
  }

  function tap(item, state) { act(item, tapAction(state)); }
  api.act = act;

  function render() {
    const { rows, more } = visibleRows(items);
    list.replaceChildren();
    for (const item of rows) {
      const state = rowState(item, installed);
      const li = doc.createElement('li');
      const button = doc.createElement('button');
      button.type = 'button';
      button.className = 'codi-assist-row';
      button.dataset.state = state;
      button.dataset.assistant = item.id;
      if (state === 'coming') button.disabled = true;
      const text = doc.createElement('span');
      text.className = 'codi-assist-text';
      const name = doc.createElement('strong'); name.textContent = item.name;
      const good = doc.createElement('small'); good.textContent = subline(item);
      text.append(name, good);
      button.append(text);
      const label = mark(state);
      if (label) {
        const chip = doc.createElement('span');
        chip.className = 'codi-assist-mark';
        chip.textContent = label;
        button.append(chip);
      }
      button.addEventListener('click', () => tap(item, state));
      const side = secondary(item, state);
      const top = doc.createElement('div');
      top.className = 'codi-assist-line';
      top.append(button);
      if (side) {
        const link = doc.createElement('button');
        link.type = 'button';
        link.className = 'codi-assist-side';
        link.dataset.action = side.action;
        link.textContent = side.label;
        link.setAttribute('aria-label', item.name + ' ' + (side.action === 'room' ? '비서방 열기' : '비서방에 초대'));
        link.addEventListener('click', () => act(item, side.action));
        top.append(link);
      }
      const note = doc.createElement('div');
      note.className = 'codi-assist-note';
      note.dataset.note = item.id;
      note.setAttribute('role', 'status');
      note.hidden = true;
      li.append(top, note);
      list.append(li);
      paint(item.id);
    }
    if (more) {
      const li = doc.createElement('li');
      const button = doc.createElement('button');
      button.type = 'button';
      button.className = 'codi-assist-more';
      button.textContent = '더 보기';
      button.addEventListener('click', () => $('codiGatherOpen')?.click());
      li.append(button);
      list.append(li);
    }
    list.hidden = rows.length === 0;
    announce();
  }

  async function checkInstalled() {
    installed = (await gather()?.installedMap?.(items)) || {};
  }

  async function fetchMine() {
    const response = await fetch(API + '/mine', { credentials: 'same-origin', cache: 'no-store' });
    if (!response.ok) return false;
    const mine = await response.json();
    items = mine?.assistants || [];
    helper = Boolean(mine?.helper);
    return true;
  }

  async function load() {
    try {
      if (!(await fetchMine())) return;
      await checkInstalled();
      render();
      // 앱을 다시 열었을 때도 도우미가 하던 일(진행 중이거나 멈춘 까닭)을 이어 보인다.
      for (const item of items) {
        if (!item.progress?.text || shown.get(item.id) === item.progress.text) continue;
        shown.set(item.id, item.progress.text);
        line(item.id, item.progress.text);
        if (working(item)) watch(item.id);
      }
    } catch (_) { /* 목록이 없으면 줄을 숨긴 채 둔다 */ }
  }

  // 스토어에서 돌아오면 설치를 다시 확인하고, 막 설치된 비서는 「사용」으로 바꾼 뒤 비서방 초대를 이어 간다.
  // 초대한 비서 앱에서 돌아오면 활동을 다시 확인해, 아직 안 들어왔으면 [다시 보내기]·[답 가져오기]를 보인다.
  async function resumed() {
    if (doc.hidden) return;
    if (inviting) { resumedWhileInviting = true; return; }
    if (!waiting.size && !invited.size) return;
    if (invited.size) { try { await fetchMine(); } catch (_) { /* 그대로 */ } }
    await checkInstalled();
    const ready = newlyInstalled(waiting, items, installed);
    render();
    const follow = items.filter(item => invited.has(item.id) && !ready.includes(item));
    for (const item of follow) offerFollowUp(item);
    // 이어 갈 일이 있으면 서랍을 열어 그 줄을 바로 보이게 한다(돌아오면 서랍이 닫혀 있을 수 있다).
    if (follow.some(item => invited.has(item.id)) && !$('codiDrawer')?.open) $('codiMenuButton')?.click();
    for (const item of ready) waiting.delete(item.id); // 초대 사이에 다시 돌아와도 같은 비서를 두 번 부르지 않게 먼저 뺀다
    for (const item of ready) await sendInvite(item);
  }

  doc.addEventListener('visibilitychange', () => void resumed());
  doc.addEventListener('resume', () => void resumed());
  // 서랍을 열 때마다 새로 그린다(다른 곳에서 비서가 들어왔을 수 있다).
  $('codiMenuButton')?.addEventListener('click', () => { loading = loading || load().finally(() => { loading = null; }); });
  loading = load().finally(() => { loading = null; });
})(typeof window !== 'undefined' ? window : null);
