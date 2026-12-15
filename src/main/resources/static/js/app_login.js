// 앱 간편 로그인(크롬 쪽 화면). 시작 화면은 고른 로그인을 바로 시작하고, 끝 화면은 코디 앱을 바로 연다.
(function () {
  function startTarget(doc, via) {
    if (via === 'kakao') return doc.querySelector('form[action="/auth/kakao/quick"]');
    if (via === 'naver') return doc.querySelector('[data-app-login-naver]');
    return doc.querySelector('form[action="/auth/google/quick"]');
  }
  function run(doc, win) {
    var start = doc.querySelector('[data-app-login-start]');
    if (start) {
      var target = startTarget(doc, start.getAttribute('data-via'));
      if (target && target.tagName === 'FORM') target.submit();
      else if (target) win.location.assign(target.getAttribute('href'));
      return 'start';
    }
    var finish = doc.querySelector('[data-app-login-finish]');
    if (finish) {
      win.location.assign(finish.getAttribute('data-intent'));
      return 'finish';
    }
    return null;
  }
  if (typeof module !== 'undefined') module.exports = { run: run, startTarget: startTarget };
  else run(document, window);
})();
