/* 업무 대시보드 "코디로 바로 하기": 클로드를 시작 문구와 함께 연다.
   화면이 업무를 처리하지 않는다. 처리·승인은 클로드 + F2R 커넥터에서 한다. */
(function () {
  'use strict';
  var CLAUDE_NEW = 'https://claude.ai/new';

  function claudeUrl(prompt) {
    var text = typeof prompt === 'string' ? prompt.trim() : '';
    return text ? CLAUDE_NEW + '?q=' + encodeURIComponent(text) : CLAUDE_NEW;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { claudeUrl: claudeUrl, CLAUDE_NEW: CLAUDE_NEW };
  if (typeof document === 'undefined') return;

  function ready(fn) {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', fn);
    else fn();
  }

  ready(function () {
    var buttons = document.querySelectorAll('[data-codi-prompt]');
    var status = document.getElementById('ahCodiQuickStatus');
    Array.prototype.forEach.call(buttons, function (button) {
      var prompt = button.getAttribute('data-codi-prompt');
      button.href = claudeUrl(prompt);
      button.addEventListener('click', function () {
        // 앱에서 문구가 안 들어가는 경우를 위해 같은 문구를 복사해 둔다.
        try {
          if (navigator.clipboard) navigator.clipboard.writeText(prompt).catch(function () {});
        } catch (_) { /* 복사는 보조 기능이다 */ }
        if (status) status.textContent = '클로드를 엽니다. 문구가 비어 있으면 붙여넣기 하세요.';
      });
    });
  });
})();
