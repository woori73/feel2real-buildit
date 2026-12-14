// 대화가 길 때 「맨 아래로」 화살표. 최신 메시지에서 멀어지면 보이고, 누르면 맨 아래로 내려간다.
// 다른 앱에 갔다 오면 화면이 대화를 서버 기준으로 다시 그린다(codi_chat.js가 숨을 때 세션을 끊고 돌아오면 다시 붙음).
// 그때 대화 칸이 비었다 채워져 맨 위로 가던 일(원장 2026-12-11)을 막으려고, 읽던 자리를 기억했다가 다시 그린 뒤 되돌린다.
(function () {
  'use strict';
  const THRESHOLD = 160; // 맨 아래에서 이만큼(px) 이상 떨어지면 화살표를 보인다.
  const SETTLE_MS = 400; // 다시 그린 뒤 이만큼 조용하면 되돌리기를 마친다.

  function farFromBottom(scrollHeight, scrollTop, clientHeight) {
    return scrollHeight - scrollTop - clientHeight > THRESHOLD;
  }

  /**
   * 다시 그린 대화를 어디에 둘지.
   * saved: 떠나기 전 기억(없으면 처음 연 것). answers: 다시 그린 뒤 답 개수.
   * 처음 열면 맨 아래(최신 답), 자리를 비운 사이 새 답이 왔으면 새 질문의 시작, 맨 아래에 있었으면 맨 아래, 아니면 읽던 자리.
   */
  function restoreTarget(saved, answers) {
    if (!saved) return 'bottom';
    if (answers > saved.answers) return 'newest';
    if (saved.atBottom) return 'bottom';
    return 'anchor';
  }

  // 맨 아래에 붙어 있던 대화의 글·표가 그린 뒤에 커지면(늦게 그린 글꼴·마크업 등) 맨 아래를 지킨다. 붙어 있지 않으면 그대로 둔다.
  function stickTop(stuck, scrollHeight, clientHeight, scrollTop) {
    return stuck && scrollHeight - scrollTop - clientHeight > 0 ? scrollHeight : null;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { farFromBottom, restoreTarget, stickTop, THRESHOLD };
  if (typeof document === 'undefined') return;

  const MESSAGES = '.codi-question, .codi-answer, .codi-first-message';
  const KEY = 'codi-scroll';

  function attach(log) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'codi-scroll-bottom';
    button.setAttribute('aria-label', '최신 메시지로 내려가기');
    button.hidden = true;
    button.innerHTML = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="M12 5v14M6 13l6 6 6-6"/></svg>';
    log.parentElement.appendChild(button);
    let frame = 0;
    const update = () => {
      if (frame) return;
      frame = requestAnimationFrame(() => {
        frame = 0;
        button.hidden = !farFromBottom(log.scrollHeight, log.scrollTop, log.clientHeight);
      });
    };
    log.addEventListener('scroll', update, { passive: true });
    new MutationObserver(update).observe(log, { childList: true, subtree: true });
    if (typeof ResizeObserver === 'function') new ResizeObserver(update).observe(log);
    button.addEventListener('click', () => log.scrollTo({ top: log.scrollHeight, behavior: 'smooth' }));
    update();
    keepPlace(log);
  }

  // ---------- 읽던 자리 지키기 ----------
  function keepPlace(log) {
    let owner = null, saved = null, restoring = true, settle = 0, until = 0, stuck = false;
    // 새로고침(앱 업데이트 등)에도 자리를 잃지 않게 탭 안에만 둔다. 다른 계정이면 쓰지 않는다.
    try { saved = JSON.parse(sessionStorage.getItem(KEY) || 'null'); } catch (_) { saved = null; }
    const messages = () => log.querySelectorAll(MESSAGES);
    const answers = () => log.querySelectorAll('.codi-answer').length;

    function remember() {
      if (restoring || !owner) return;
      const list = messages();
      if (!list.length) return;
      const top = log.getBoundingClientRect().top;
      let index = list.length - 1;
      for (let i = 0; i < list.length; i++) if (list[i].getBoundingClientRect().bottom > top) { index = i; break; }
      saved = { owner, index, offset: Math.round(list[index].getBoundingClientRect().top - top),
        top: log.scrollTop, answers: answers(), atBottom: !farFromBottom(log.scrollHeight, log.scrollTop, log.clientHeight) };
      stuck = log.scrollHeight - log.scrollTop - log.clientHeight < 4;
      try { sessionStorage.setItem(KEY, JSON.stringify(saved)); } catch (_) {}
    }
    function place() {
      const list = messages();
      if (!list.length) return false;
      const mine = saved && saved.owner === owner ? saved : null;
      const target = restoreTarget(mine, answers());
      stuck = target === 'bottom';
      if (stuck) log.scrollTop = log.scrollHeight;
      else if (target === 'newest') {
        const questions = log.querySelectorAll('.codi-question');
        const start = questions[questions.length - 1] || list[list.length - 1];
        log.scrollTop += start.getBoundingClientRect().top - log.getBoundingClientRect().top;
      } else {
        const anchor = list[Math.min(mine.index, list.length - 1)];
        log.scrollTop += anchor.getBoundingClientRect().top - log.getBoundingClientRect().top - mine.offset;
      }
      return true;
    }
    function finish() { restoring = false; settle = 0; remember(); }
    // 그린 뒤 DOM 변화 없이 글·표 높이만 바뀌어도(글꼴·마크업이 늦게 자리 잡음) 맨 아래에 붙어 있었으면 맨 아래를 지킨다.
    if (typeof ResizeObserver === 'function') {
      const sizes = new ResizeObserver(() => {
        const top = stickTop(stuck, log.scrollHeight, log.clientHeight, log.scrollTop);
        if (top !== null) log.scrollTop = top;
      });
      const watch = () => { for (const node of messages()) sizes.observe(node); };
      new MutationObserver(watch).observe(log, { childList: true, subtree: true });
      watch();
    }
    // 다시 그리는 동안(사진·카드가 늦게 붙어도) 그리기 바로 뒤, 화면에 보이기 전에 자리를 맞춘다.
    new MutationObserver(() => {
      if (!restoring || !owner) return;
      if (Date.now() > until) { finish(); return; } // 다시 그리기가 오지 않으면(실패·빈 대화) 새로 보내는 답을 건드리지 않는다.
      if (!place()) return;
      clearTimeout(settle);
      settle = setTimeout(finish, SETTLE_MS);
    }).observe(log, { childList: true, subtree: true });
    // 사용자가 직접 움직이거나 입력·보내기를 하면 되돌리기를 멈춘다(새로 보낸 질문은 codi_work_agent.js가 맞춘다).
    const stop = () => { if (restoring && owner) { clearTimeout(settle); finish(); } };
    for (const type of ['touchstart', 'wheel', 'keydown', 'pointerdown', 'submit', 'input'])
      document.addEventListener(type, stop, { capture: true, passive: true });
    log.addEventListener('scroll', remember, { passive: true });
    new MutationObserver(remember).observe(log, { childList: true, subtree: true, characterData: true });
    window.addEventListener('codi-session', event => {
      const next = event.detail?.principal || null;
      if (!next) { restoring = true; clearTimeout(settle); settle = 0; return; } // 숨는 중: 지운 화면을 기억하지 않는다.
      if (saved && saved.owner !== next) saved = null;
      owner = next;
      restoring = true; until = Date.now() + 10000;
      if (messages().length && place()) { clearTimeout(settle); settle = setTimeout(finish, SETTLE_MS); }
    });
  }

  document.addEventListener('DOMContentLoaded', () => {
    const log = document.getElementById('codiWorkLog');
    if (log && log.parentElement) attach(log);
  });
})();
