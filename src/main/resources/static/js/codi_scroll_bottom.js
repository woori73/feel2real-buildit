// 대화가 길 때 「맨 아래로」 화살표. 최신 메시지에서 멀어지면 보이고, 누르면 맨 아래로 내려간다.
(function () {
  'use strict';
  const THRESHOLD = 160; // 맨 아래에서 이만큼(px) 이상 떨어지면 화살표를 보인다.

  function farFromBottom(scrollHeight, scrollTop, clientHeight) {
    return scrollHeight - scrollTop - clientHeight > THRESHOLD;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { farFromBottom, THRESHOLD };
  if (typeof document === 'undefined') return;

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
  }

  document.addEventListener('DOMContentLoaded', () => {
    const log = document.getElementById('codiWorkLog');
    if (log && log.parentElement) attach(log);
  });
})();
