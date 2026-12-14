// 코디 「먼저 알리기」: 입력창 위 「코디가 먼저 찾은 일」 카드와 휴대폰 아침 브리핑(?briefing=1).
// 알림은 제안일 뿐이다. 「코디에게 맡기기」는 입력창만 채우고 보내지 않는다. 실행은 원장이 승인한 뒤에만 한다.
(function (root) {
  'use strict';
  const MAX = 4;
  // 맡긴 일 카드(상태·결과)는 일반 알림 수와 따로 센다.
  const LIVE = ['WORK', 'ATASK'];
  const LIVE_MAX = 3;
  const POLL_MS = 30000;
  const FACE = '/img/agents/codi/idle.webp?v=codi-3d-1';
  const KEY = /^[A-Z_]{3,20}(:[a-z0-9-]{1,40})?$/;
  const DEFAULT_HIDES = [{ scope: 'TODAY', label: '다음에' }, { scope: 'KIND', label: '다시 보지 않기' }];
  // ASK 단추가 숨겨 붙이는 연결값(예: 보강 안내문 → 그 학생 결석 id). 화면에는 보이지 않고 다음 대화 요청에만 붙는다.
  const REF = /^[A-Z_]{3,20}:[0-9]{1,18}(-[0-9]{1,18}){0,19}$/;
  let pendingRef = null;

  // 서버가 준 목록에서 그릴 수 있는 것만 남긴다. 링크는 같은 사이트 경로나 https만.
  function normalize(list) {
    return (Array.isArray(list) ? list : [])
      .filter(a => a && typeof a.title === 'string' && a.title.trim() && KEY.test(a.hideKey || ''))
      .filter(limiter())
      .map(a => ({
        kind: String(a.kind || ''),
        title: a.title.trim(),
        detail: typeof a.detail === 'string' ? a.detail.trim() : '',
        hideKey: a.hideKey,
        more: (Array.isArray(a.more) ? a.more : []).filter(m => typeof m === 'string' && m.trim()).slice(0, 4).map(m => m.trim()),
        actions: (Array.isArray(a.actions) ? a.actions : [])
          .filter(x => x && (x.type === 'ASK' && typeof x.value === 'string' && x.value.trim()
            || x.type === 'OPEN' && safeHref(x.value)))
          .slice(0, 3)
          .map(x => ({ type: x.type, label: String(x.label || (x.type === 'ASK' ? '코디에게 맡기기' : '열기')), value: x.value.trim(),
            ...(x.type === 'ASK' && typeof x.ref === 'string' && REF.test(x.ref) ? { ref: x.ref } : {}) })),
        hides: hideButtons(a.actions)
      }));
  }

  function limiter() {
    let live = 0, rest = 0;
    return a => LIVE.includes(a.kind) ? ++live <= LIVE_MAX : ++rest <= MAX;
  }

  // 서버가 HIDE 동작(ITEM 「이번 건만 넘기기」·KIND 「이 알림 끄기」)을 주면 그 단추를, 없으면 기본 「다음에」·「다시 보지 않기」.
  function hideButtons(actions) {
    const custom = (Array.isArray(actions) ? actions : [])
      .filter(x => x && x.type === 'HIDE' && (x.value === 'ITEM' || x.value === 'KIND')
        && typeof x.label === 'string' && x.label.trim())
      .slice(0, 2)
      .map(x => ({ scope: x.value, label: x.label.trim() }));
    return custom.length ? custom : DEFAULT_HIDES;
  }

  function safeHref(href) {
    return typeof href === 'string' && (/^\/(?!\/)[A-Za-z0-9/_#?=&.-]*$/.test(href) || /^https:\/\/[A-Za-z0-9./_#?=&-]+$/.test(href));
  }

  function wantsBriefing(search) {
    return new URLSearchParams(search || '').get('briefing') === '1';
  }

  function el(doc, tag, className, text) {
    const node = doc.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function face(doc, className) {
    const img = el(doc, 'img', className);
    img.src = FACE; img.alt = ''; img.width = 24; img.height = 24;
    return img;
  }

  // box: <details>. briefing이 있으면 제목·첫 줄을 맨 위에 보여 준다.
  function render(box, alerts, opts = {}) {
    if (!box) return;
    const doc = box.ownerDocument;
    const items = normalize(alerts);
    const lead = opts.briefing && typeof opts.briefing.title === 'string' ? opts.briefing : null;
    box.replaceChildren();
    if (!items.length && !lead) { box.hidden = true; return; }
    const summary = el(doc, 'summary', 'codi-alerts-head');
    summary.append(face(doc, 'codi-alert-face'), el(doc, 'span', '', lead ? lead.title : '코디가 먼저 찾은 일'));
    if (items.length) summary.append(el(doc, 'span', 'codi-alerts-count', String(items.length)));
    box.append(summary);
    if (lead) {
      const extra = (Array.isArray(lead.items) ? lead.items : []).filter(line => typeof line === 'string'
        && !items.some(a => line === a.title || a.title.endsWith(line))).slice(0, 2);
      for (const line of extra) box.append(el(doc, 'p', 'codi-alerts-lead', line));
    }
    const list = el(doc, 'ul', 'codi-alert-list');
    for (const alert of items) list.append(card(doc, alert, opts));
    box.append(list);
    box.hidden = false;
    box.open = true;
  }

  function card(doc, alert, opts) {
    const row = el(doc, 'li', 'codi-alert');
    row.dataset.kind = alert.kind;
    const body = el(doc, 'div', 'codi-alert-body');
    body.append(el(doc, 'strong', '', alert.title));
    if (alert.detail) body.append(el(doc, 'p', '', alert.detail));
    if (alert.more && alert.more.length) {
      // 금액·작업 번호 같은 줄은 펼쳐야 보인다.
      const more = el(doc, 'details', 'codi-alert-more');
      more.append(el(doc, 'summary', '', '자세히'));
      for (const line of alert.more) more.append(el(doc, 'p', '', line));
      body.append(more);
    }
    const actions = el(doc, 'div', 'codi-alert-actions');
    for (const action of alert.actions) {
      if (action.type === 'OPEN') {
        const link = el(doc, 'a', 'codi-alert-open', action.label);
        link.href = action.value;
        actions.append(link);
      } else {
        const ask = el(doc, 'button', 'codi-alert-ask', action.label);
        ask.type = 'button';
        ask.addEventListener('click', () => {
          pendingRef = action.ref || null;
          // 카드 단추 한 번으로 바로 보낸다(입력창에 채운 뒤 화살표를 또 누르지 않게).
          const filled = (opts.fill || root?.codiNextSteps?.fill)?.(opts.input, action.value);
          if (filled !== false) (opts.submit || (() => opts.input?.form?.requestSubmit?.()))();
        });
        actions.append(ask);
      }
    }
    for (const { scope, label } of alert.hides || DEFAULT_HIDES) {
      const hide = el(doc, 'button', 'codi-alert-hide', label);
      hide.type = 'button';
      hide.addEventListener('click', () => {
        row.remove();
        const box = opts.box;
        if (box && !box.querySelector('.codi-alert')) box.hidden = true;
        opts.onHide?.(alert.hideKey, scope);
      });
      actions.append(hide);
    }
    body.append(actions);
    row.append(face(doc, 'codi-alert-face'), body);
    return row;
  }

  // 단추로 채운 요청을 보낼 때 그 단추의 연결값을 한 번만 돌려준다. 보낼 글이 없으면 붙이지 않는다.
  function takeRef(message) {
    const ref = pendingRef;
    pendingRef = null;
    return ref && typeof message === 'string' && message.trim() ? ref : null;
  }

  // 입력창을 비우면 단추로 시작한 일이 아니므로 연결값을 버린다.
  function dropRef() { pendingRef = null; }

  // 화면 연결: 처음 들어왔을 때·새 대화에서 불러오고, 원장이 보내면 접어서 대화를 밀지 않는다.
  function bind(win, doc) {
    const box = doc.getElementById('codiAlerts');
    const input = doc.getElementById('codiWorkCommand');
    if (!box) return null;
    const json = { credentials: 'same-origin', cache: 'no-store' };
    const hide = (key, scope) => win.fetch('/api/dashboard/codi-agent/alerts/hide', {
      ...json, method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ key, scope })
    }).catch(() => {});
    let epoch = 0;
    let last = null;
    async function refresh(opts = {}) {
      const mine = ++epoch;
      try {
        const briefing = wantsBriefing(win.location.search);
        const response = await win.fetch(briefing ? '/api/dashboard/codi-agent/briefing' : '/api/dashboard/codi-agent/alerts', json);
        if (!response.ok || mine !== epoch) return;
        const data = await response.json();
        if (mine !== epoch) return;
        const sig = JSON.stringify(data.alerts || []);
        if (opts.quiet && sig === last) return;
        last = sig;
        render(box, data.alerts, { input, box, onHide: hide, briefing: briefing ? data : null });
        if (briefing) {
          const url = new URL(win.location.href);
          url.searchParams.delete('briefing');
          win.history.replaceState(win.history.state, '', url.pathname + url.search + url.hash);
        }
      } catch (_) {
        // 알림은 선택 기능이다. 실패해도 대화는 그대로 쓴다.
      }
    }
    doc.getElementById('codiWorkForm')?.addEventListener('submit', () => { box.open = false; });
    input?.addEventListener('input', () => { if (!input.value.trim()) dropRef(); });
    startPolling(win, doc, () => refresh({ quiet: true }));
    return { refresh, collapse() { box.open = false; }, takeRef };
  }

  // 맡긴 일 상태가 바뀌면 카드도 바뀌도록, 화면이 보일 때만 주기적으로 다시 읽는다(바뀐 것이 없으면 그리지 않음).
  function startPolling(win, doc, tick, every = POLL_MS) {
    if (!win || typeof win.setInterval !== 'function') return null;
    const visible = () => !doc || doc.visibilityState !== 'hidden';
    const timer = win.setInterval(() => { if (visible()) tick(); }, every);
    doc?.addEventListener?.('visibilitychange', () => { if (visible()) tick(); });
    return timer;
  }

  const api = { normalize, hideButtons, safeHref, wantsBriefing, render, bind, takeRef, dropRef, startPolling, MAX, LIVE_MAX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.document) root.codiAlerts = bind(root, root.document) || api;
})(typeof window !== 'undefined' ? window : null);
