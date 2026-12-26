// 원장 앱 「휴대폰 정리」: 코디 앱과 같은 일을 코디 손에게 바로 시킨다. 지우기 전 확인은 휴대폰 화면의 코디 말풍선이 묻는다.
// 코디 손이 연결된 휴대폰을 가진 원장에게만 보인다(코디 손이 없으면 할 수 없는 일이라 단추도 없다).
(function () {
  'use strict';
  const NOW = '/api/codi/phone/now';

  function wire(doc, hands, http, later) {
    const button = doc.getElementById('taTidy'), line = doc.getElementById('taTidyLine');
    if (!button) return Promise.resolve();
    const goal = hands.STARTERS.find((card) => card.id === 'tidy').goal;
    const say = (text) => { line.textContent = text; };

    async function watch() {
      const now = await http(NOW);
      const view = hands.nowView(now);
      const running = view.mode !== 'done' && view.mode !== 'idle';
      button.disabled = running;
      if (running) say(view.mode === 'run' ? '정리하고 있어요.' : view.line);
      else if (now) { say(view.mode === 'done' ? now.result : '정리가 끝났어요.'); return; }
      later(watch, 3000);
    }

    button.addEventListener('click', async () => {
      button.disabled = true;
      say('코디 손을 부르고 있어요.');
      const reply = await http(NOW + '/start', { method: 'POST', body: new URLSearchParams({ text: goal }) });
      if (reply && reply.started) { await watch(); return; }
      say((reply && reply.line) || '지금은 휴대폰을 움직일 수 없어요. 잠시 뒤 다시 눌러 주세요.');
      button.disabled = false;
    });

    return http('/api/codi/phone').then((status) => { button.hidden = hands.handState(status).tone === 'off'; });
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { wire }; return; }
  const http = (url, options) => fetch(url, Object.assign({ credentials: 'same-origin', cache: 'no-store' }, options))
    .then((r) => (r.ok ? r.json() : null)).catch(() => null);
  wire(document, window.CodiHands, http, setTimeout);
})();
