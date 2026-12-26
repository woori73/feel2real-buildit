// 코디 앱 안 브라우저 중계(2026-12-14). 코디 앱(안드로이드)의 대화 화면이 서버 wss://…/ws/codi-browser에 붙어,
// 서버가 보낸 명령 {id, method, params}를 앱의 CodiBrowser 플러그인에 넘기고 답 {id, status, result|error}를 돌려준다.
// 대화 모델이 도구(browser_open·browser_read 등)로 휴대폰 안 브라우저를 직접 다루는 길이다. 플러그인이 없는 옛 앱·PC 웹에서는 붙지 않는다.
(function (root) {
  'use strict';
  const PATH = '/ws/codi-browser';
  const DONE = '다 했어요. 지금 열린 화면을 읽고 이어서 해 주세요.';
  const METHODS = ['open', 'read', 'click', 'type', 'back', 'screenshot'];

  /** 지금 페이지 주소에서 같은 호스트의 WebSocket 주소. */
  function socketUrl(location) {
    return (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host + PATH;
  }

  /** 서버 글을 명령으로 읽는다. 아는 동작이 아니거나 모양이 다르면 null. */
  function parseCommand(text) {
    let command;
    try { command = JSON.parse(text); } catch (e) { return null; }
    if (!command || typeof command.id !== 'string' || !METHODS.includes(command.method)) return null;
    const params = command.params && typeof command.params === 'object' ? command.params : {};
    return { id: command.id, method: command.method, params };
  }

  function success(id, result) {
    return JSON.stringify({ id, status: 'success', result: result ?? {} });
  }

  function failure(id, error) {
    const message = (error && (error.message || error.code)) || String(error || 'browser_error');
    return JSON.stringify({ id, status: 'error', error: String(message).slice(0, 200) });
  }

  /** 다시 붙기까지 기다릴 시간: 1초부터 두 배씩, 최대 30초. */
  function backoff(attempt) {
    return Math.min(30000, 1000 * 2 ** Math.max(0, attempt));
  }

  /** 웹 화면이 차지하는 위쪽 비율(앱 BrowserScript.panelHeight와 같은 값). */
  const PANEL = 0.42;
  /** 0.4.79까지의 앱은 위쪽 62%를 덮는다. */
  const OLD_PANEL = 0.62;

  /**
   * 웹 화면이 대화 위쪽을 덮는 동안의 대화 자리. 승인 카드가 있으면 맨 아래(카드), 없으면 마지막 답의 첫머리가 웹 화면 바로 아래에 오게 한다.
   * card: 아직 누르지 않은 승인 카드가 있나, answerTop: 마지막 답의 화면 위치(없으면 null), height: 화면 높이.
   */
  function followTop({ scrollTop, scrollHeight, card, answerTop, height, panel = PANEL }) {
    if (card || answerTop === null) return scrollHeight;
    return Math.max(0, scrollTop + answerTop - height * panel - 8);
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { socketUrl, parseCommand, success, failure, backoff, followTop, METHODS, DONE };
  if (!root || typeof root.WebSocket === 'undefined') return;
  const plugin = () => (root.Capacitor?.isPluginAvailable?.('CodiBrowser') ? root.Capacitor.Plugins.CodiBrowser : null);
  if (!plugin()) return;

  const log = root.document.getElementById('codiWorkLog');
  let open = false;
  const known = (root.Capacitor.PluginHeaders || []).find(h => h.name === 'CodiBrowser')?.methods || [];
  const panel = known.some(m => m.name === 'guide') ? PANEL : OLD_PANEL;
  function follow() {
    if (!open || !log) return;
    const turn = log.querySelector('.codi-turn.current');
    const answers = (turn || log).querySelectorAll('.codi-answer');
    const answer = answers[answers.length - 1];
    log.scrollTop = followTop({ scrollTop: log.scrollTop, scrollHeight: log.scrollHeight, height: root.innerHeight, panel,
      card: Boolean(turn?.querySelector('[data-codi-review]')), answerTop: answer ? answer.getBoundingClientRect().top : null });
  }
  // codi_work_agent.js가 새 답의 첫머리로 옮긴 뒤에 맞추도록 다음 그리기 때 한다.
  if (log) new root.MutationObserver(() => root.requestAnimationFrame(follow)).observe(log, { childList: true, subtree: true });

  // 신청 화면에서 「막혔어요」를 눌러 왔으면 그 화면이 이미 위에 열려 있다(codi_member_home.js).
  plugin().read?.().then(() => { open = true; follow(); }, () => {});

  let attempt = 0;
  function connect() {
    const socket = new root.WebSocket(socketUrl(root.location));
    socket.onopen = () => { attempt = 0; };
    socket.onmessage = async event => {
      const command = parseCommand(event.data);
      if (!command) return;
      try {
        const result = await plugin()[command.method](command.params);
        open = true;
        follow();
        socket.send(success(command.id, result));
      } catch (error) {
        socket.send(failure(command.id, error));
      }
    };
    socket.onclose = () => { root.setTimeout(connect, backoff(attempt++)); };
  }
  connect();
  // 본인인증처럼 직접 한 일을 마치고 「다 했어요」를 누르면 코디가 지금 화면을 읽고 이어 한다.
  plugin().addListener?.('closed', () => { open = false; });
  plugin().addListener?.('userDone', () => root.codiSendWhenReady?.(DONE));
})(typeof window !== 'undefined' ? window : null);
