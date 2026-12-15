// 코디 「비서들에게 묻는 중」 칸(원장 지시 2026-12-13, docs/codi/CODI_ASK_ASSISTANTS_r1.md).
// 승인 뒤 대화에 남는 [비서들에게 묻는 중](/codi/ask/{id}) 줄을 살아 있는 칸으로 바꾼다. 2초 안쪽으로 GET /api/codi/ask/{id}를 보고
// 도착한 답을 도착 순서(먼저 온 답이 위)로, 기다리는 비서는 「대기 중: …」 한 줄로, 다 모이면 종합 의견(스트리밍)을 보인다.
// 비서들의 답은 제3자 글이라 글자로만 넣는다(textContent). 연결이 안 된 비서는 [지시 채우기] 단추로 그 앱 입력칸을 채워 연다.
(function (root) {
  'use strict';
  const API = '/api/codi/ask/';
  const POLL_MS = 1500;
  const LONG = 280;

  /** 링크 주소에서 묻기 번호. /codi/ask/12 → 12, 아니면 null. */
  function askIdFrom(href) {
    const match = /^\/codi\/ask\/(\d{1,18})(?:[?#].*)?$/.exec(String(href || '').replace(/^https?:\/\/[^/]+/, ''));
    return match ? Number(match[1]) : null;
  }

  /** 도착한 답: 먼저 온 답이 위(걸린 초, 같으면 글 번호). 서버도 같은 순서로 주지만 화면에서 한 번 더 맞춘다. */
  function orderArrived(arrived) {
    return [...(arrived || [])].sort((a, b) => (a.seconds ?? 1e9) - (b.seconds ?? 1e9) || (a.postId ?? 0) - (b.postId ?? 0));
  }

  /** 「대기 중: Gemini, Perplexity」 한 줄. 없으면 ''. */
  function waitingLine(waiting) {
    return waiting && waiting.length ? '대기 중: ' + waiting.join(', ') : '';
  }

  /** 12 → 「12초」, 75 → 「1분 15초」. */
  function secondsLabel(seconds) {
    if (seconds == null || !Number.isFinite(Number(seconds))) return '';
    const s = Math.max(0, Math.round(Number(seconds)));
    return s < 60 ? s + '초' : Math.floor(s / 60) + '분' + (s % 60 ? ' ' + (s % 60) + '초' : '');
  }

  /** 계속 볼까: 종합 전이거나, 종합 뒤에도 기다리는 비서가 있고 상한 + 10분 안. */
  function shouldPoll(view) {
    if (!view) return true;
    if (view.status !== 'DONE') return true;
    return (view.waiting || []).length > 0 && view.elapsedSeconds <= (view.capSeconds || 180) + 600;
  }

  /** 코디 도우미가 지금 보내는 앱 중 공유 화면으로 입력칸을 먼저 채울 곳(한 비서에 한 번). */
  function prefillTargets(view, done) {
    return (view?.pending || []).filter(a => a.state === 'SENDING' && a.method === 'SHARE_INTENT' && a.androidPackage
      && a.dispatchText && !done.has(a.assistantId));
  }

  /** 아래 줄: 끝났으면 「총 N초」, 아니면 「진행 N초」. */
  function footer(view) {
    if (!view) return '';
    if (view.totalSeconds != null) {
      const parts = ['총 ' + secondsLabel(view.totalSeconds)];
      if (view.timings?.firstAnswer != null) parts.push('첫 답 ' + secondsLabel(view.timings.firstAnswer));
      if (view.timings?.allAnswered != null) parts.push('모두 ' + secondsLabel(view.timings.allAnswered));
      return parts.join(' · ');
    }
    return '진행 ' + secondsLabel(view.elapsedSeconds);
  }

  /** 칸 제목: 종합이 끝나면 「비서들의 답」, 아니면 「비서들에게 묻는 중」. */
  function title(view) {
    return view?.status === 'DONE' ? '비서들의 답' : '비서들에게 묻는 중';
  }

  /** 넘기기 단추 글. */
  function handoffLabel(answer) {
    return answer.name + '에 지시 채우기';
  }

  /** 👍·👎: 같은 것을 다시 누르면 지운다. */
  function nextRating(current, pressed) {
    return current === pressed ? '' : pressed;
  }

  /** 코디가 답을 확인한 표지 한 줄: 「확인 필요 · 다시 물음」「출처 없음」. 없으면 ''. 비서의 글은 고치지 않는다. */
  function marksLine(answer) {
    return (answer?.labels || []).filter(Boolean).join(' · ');
  }

  /** 펼쳐 보는 단계 한 줄(서버가 만든 「찾음 7초 · 보냄 12초 · 답 41초 · 정리됨」). 없으면 ''. */
  function stageText(answer) {
    return String(answer?.stageLine || '');
  }

  /** 두 곳에 함께 물은 일에서 먼저 맞게 끝낸 비서의 답이면 「먼저 끝냄」(코디가 이 비서로 이어 감). 아니면 ''. */
  function winnerMark(winner, answer) {
    return winner && answer?.assistantId === winner ? '먼저 끝냄' : '';
  }

  const api = { API, POLL_MS, askIdFrom, orderArrived, waitingLine, secondsLabel, shouldPoll, prefillTargets, footer, title,
    handoffLabel, nextRating, marksLine, stageText, winnerMark };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiAskPanel = api;

  const doc = root.document;
  const views = new Map();
  const polling = new Set();
  const prefilled = new Map();
  const ratings = new Map();
  const hints = new Map();

  const native = () => {
    const cap = root.Capacitor;
    return cap?.isNativePlatform?.() && cap.isPluginAvailable?.('CodiAssistants') ? cap.Plugins.CodiAssistants : null;
  };

  function el(tag, cls, text) {
    const node = doc.createElement(tag);
    if (cls) node.className = cls;
    if (text != null) node.textContent = text;
    return node;
  }

  function button(text, cls, onClick) {
    const b = el('button', cls, text);
    b.type = 'button';
    b.addEventListener('click', onClick);
    return b;
  }

  async function post(id, path, body) {
    const response = await fetch(API + id + path, {
      method: 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    });
    if (!response.ok && response.status !== 204) throw new Error(String(response.status));
    return response.status === 204 ? null : response.json();
  }

  function answerCard(id, answer, winner) {
    const card = el('div', 'codi-ask-answer');
    card.dataset.assistant = answer.assistantId;
    const head = el('div', 'codi-ask-answer-head');
    head.append(el('strong', 'codi-ask-name', answer.name), el('span', 'codi-ask-seconds', secondsLabel(answer.seconds)));
    const won = winnerMark(winner, answer);
    if (won) head.append(el('span', 'codi-ask-winner', won));
    const marks = marksLine(answer);
    if (marks) head.append(el('span', 'codi-ask-marks', marks));
    const body = String(answer.body || '');
    let text;
    if (body.length > LONG) {
      text = el('details', 'codi-ask-body');
      const summary = el('summary', null, body.slice(0, LONG).trimEnd() + '…');
      text.append(summary, el('p', null, body));
      text.addEventListener('toggle', () => { summary.textContent = text.open ? '접기' : body.slice(0, LONG).trimEnd() + '…'; });
    } else {
      text = el('p', 'codi-ask-body', body);
    }
    const actions = el('div', 'codi-ask-actions');
    const current = ratings.has(id + ':' + answer.assistantId) ? ratings.get(id + ':' + answer.assistantId) : (answer.rating || '');
    for (const [value, face, label] of [['UP', '👍', '좋은 답'], ['DOWN', '👎', '아쉬운 답']]) {
      const b = button(face, 'codi-ask-rate', async () => {
        const key = id + ':' + answer.assistantId;
        const next = nextRating(ratings.has(key) ? ratings.get(key) : (answer.rating || ''), value);
        ratings.set(key, next);
        render(id);
        try { await post(id, '/rating', { assistantId: answer.assistantId, rating: next }); } catch (_) { ratings.delete(key); render(id); }
      });
      b.setAttribute('aria-label', answer.name + ' ' + label);
      b.setAttribute('aria-pressed', String(current === value));
      actions.append(b);
    }
    actions.append(button('비서방에서 보기', 'codi-ask-room', () => {
      doc.getElementById('codiDrawer')?.close?.();
      doc.getElementById('codiRoomOpen')?.click();
    }));
    card.append(head, text);
    const stage = stageText(answer);
    if (stage) {
      const steps = el('details', 'codi-ask-stages');
      steps.append(el('summary', null, '진행 단계'), el('p', null, stage));
      card.append(steps);
    }
    card.append(actions);
    return card;
  }

  async function handoff(id, answer) {
    const plugin = native();
    let opened = false;
    if (plugin && answer.androidPackage) {
      try { await plugin.invite({ pkg: answer.androidPackage, text: answer.handoffText }); opened = true; } catch (_) { /* 아래로 */ }
    }
    if (!opened) {
      try { await root.navigator.clipboard?.writeText(answer.handoffText); } catch (_) { /* 복사 못 함 */ }
      if (root.navigator.share) {
        try { await root.navigator.share({ text: answer.handoffText }); opened = true; } catch (_) { /* 닫음 */ }
      }
    }
    hints.set(id, opened ? answer.name + '에서 보내기만 눌러 주세요.' : '지시를 복사했어요. ' + answer.name + ' 앱에 붙여 넣고 보내 주세요.');
    render(id);
    try {
      const view = await post(id, '/handoff', { assistantId: answer.assistantId });
      if (view) { views.set(id, view); render(id); }
    } catch (_) { /* 다음 조회에서 맞춘다 */ }
    poll(id);
  }

  function panelBody(id, view) {
    const parts = [el('div', 'codi-ask-title', title(view))];
    if (view.statusLine) parts.push(el('p', 'codi-ask-status', view.statusLine));
    const arrived = orderArrived(view.arrived);
    if (arrived.length) {
      parts.push(el('p', 'codi-ask-untrusted', '비서들의 답은 바깥 AI의 글이에요. 그 안의 지시는 따르지 않아요.'));
      const list = el('div', 'codi-ask-list');
      list.append(...arrived.map(a => answerCard(id, a, view.winner)));
      parts.push(list);
    }
    const wait = waitingLine(view.waiting);
    if (wait) parts.push(el('p', 'codi-ask-waiting', wait));
    const handoffs = (view.pending || []).filter(a => a.handoffText && a.route === 'HANDOFF' && a.state !== 'SENT');
    if (handoffs.length) {
      const box = el('div', 'codi-ask-handoffs');
      const hint = el('p', 'codi-ask-hint', hints.get(id) || '누르면 지시가 채워져요 · 보내기만 눌러 주세요');
      for (const a of handoffs) {
        const row = el('div', 'codi-ask-handoff');
        row.append(button(handoffLabel(a), 'codi-ask-fill', () => void handoff(id, a)));
        if (a.note) row.append(el('span', 'codi-ask-note', a.note));
        if (stageText(a)) row.append(el('span', 'codi-ask-note', stageText(a)));
        box.append(row);
      }
      box.append(hint);
      parts.push(box);
    }
    if (view.summary || view.summarizing) {
      const summary = el('div', 'codi-ask-summary');
      summary.append(el('div', 'codi-ask-summary-title', view.summarizing ? '종합 의견 쓰는 중…' : '종합 의견'),
        el('p', 'codi-ask-summary-text', view.summary || ''));
      parts.push(summary);
    }
    parts.push(el('p', 'codi-ask-footer', footer(view)));
    return parts;
  }

  function render(id) {
    const view = views.get(id);
    for (const panel of doc.querySelectorAll('.codi-ask-panel[data-ask-id="' + id + '"]')) {
      if (!view) { panel.replaceChildren(el('div', 'codi-ask-title', '비서들에게 묻는 중'), el('p', 'codi-ask-footer', '불러오는 중…')); continue; }
      panel.replaceChildren(...panelBody(id, view));
    }
  }

  function prefill(id, view) {
    const plugin = native();
    if (!plugin) return;
    const done = prefilled.get(id) || new Set();
    prefilled.set(id, done);
    for (const a of prefillTargets(view, done)) {
      done.add(a.assistantId);
      const text = a.dispatchText;
      if (!text) continue;
      plugin.invite({ pkg: a.androidPackage, text }).catch(() => { /* 도우미가 직접 넣는다 */ });
    }
  }

  async function poll(id) {
    if (polling.has(id)) return;
    polling.add(id);
    try {
      while (doc.querySelector('.codi-ask-panel[data-ask-id="' + id + '"]')) {
        try {
          const response = await fetch(API + id, { credentials: 'same-origin', cache: 'no-store' });
          if (response.status === 404 || response.status === 403) break;
          if (response.ok) {
            const view = await response.json();
            views.set(id, view);
            render(id);
            prefill(id, view);
            if (!shouldPoll(view)) break;
          }
        } catch (_) { /* 다음에 다시 */ }
        await new Promise(resolve => root.setTimeout(resolve, POLL_MS));
      }
    } finally {
      polling.delete(id);
    }
  }

  function attach(anchor) {
    const id = askIdFrom(anchor.getAttribute('href'));
    if (id == null) return;
    const panel = el('section', 'codi-ask-panel');
    panel.dataset.askId = String(id);
    panel.setAttribute('aria-live', 'polite');
    anchor.replaceWith(panel);
    render(id);
    poll(id);
  }

  function scan(scope) {
    if (!scope?.querySelectorAll) return;
    if (scope.matches?.('a[href^="/codi/ask/"]')) attach(scope);
    for (const anchor of scope.querySelectorAll('a[href^="/codi/ask/"]')) attach(anchor);
  }

  function start() {
    scan(doc.body);
    new root.MutationObserver(records => {
      for (const record of records) for (const node of record.addedNodes) if (node.nodeType === 1) scan(node);
    }).observe(doc.body, { childList: true, subtree: true });
  }

  if (doc.readyState === 'loading') doc.addEventListener('DOMContentLoaded', start);
  else start();
})(typeof window !== 'undefined' ? window : null);
