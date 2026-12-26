(function () {
  'use strict';
  var KEY = 'newstartLastPath';
  var current = window.location.pathname + window.location.search;
  var last = null;
  try {
    last = sessionStorage.getItem(KEY);
    sessionStorage.setItem(KEY, current);
  } catch (e) {
    // 저장소가 막힌 환경(일부 프라이빗 모드)에서는 referrer와 대체 링크만 사용한다.
  }

  var refPath = '';
  try {
    if (document.referrer) refPath = new URL(document.referrer).pathname;
  } catch (e) {
    refPath = '';
  }

  // 직전 화면이 같은 NewStart 흐름일 때만 뒤로가기를 쓴다. 뒤로갈 기록이 없으면(직접 URL 진입,
  // 외부에서 온 경우) href 목적지(홈 또는 목록)로 보내 화면에 갇히지 않게 한다.
  function inNewStartFlow(path) {
    return !!path && path !== current && path.indexOf('/newstart') === 0;
  }
  var useHistory = window.history.length > 1 && (inNewStartFlow(refPath) || inNewStartFlow(last));

  // 회원 앱(F2R 지피지기)에서 열었으면 홈페이지로 새지 않고 앱 첫 화면으로 돌아간다(원장 지시 2026-12-27).
  var fromApp = refPath === '/codi/in';
  try {
    if (fromApp) sessionStorage.setItem('f2rMemberApp', '1');
    fromApp = sessionStorage.getItem('f2rMemberApp') === '1';
  } catch (e) {
    // 저장소가 막히면 앱에서 바로 연 화면에서만 바꾼다.
  }
  if (fromApp) {
    document.querySelectorAll('a[href="/newstart"], a[href^="/newstart#"]').forEach(function (link) {
      var debt = link.getAttribute('href') === '/newstart#ns-status-panel';
      link.setAttribute('href', debt ? '/codi/in#debt' : '/codi/in');
      if (link.classList.contains('newstart-brand')) {
        link.textContent = 'F2R 지피지기';
        link.setAttribute('aria-label', 'F2R 지피지기 처음');
      }
      if (/NewStart/.test(link.textContent)) link.textContent = '← F2R 지피지기';
    });
  }

  document.querySelectorAll('[data-ns-back]').forEach(function (link) {
    if (!useHistory || link.getAttribute('href') === '/codi/in') return;
    link.addEventListener('click', function (event) {
      event.preventDefault();
      window.history.back();
    });
  });
})();
