/**
 * 공용 로그인 창의 「네이버 로그인」 버튼. 누르면 지금 보던 화면으로 돌아오도록 복귀 주소를 붙여
 * 기존 네이버 로그인 시작점(/auth/naver/start)으로 보낸다. 서버가 복귀 주소를 다시 검사한다.
 * 순수 함수는 Node 테스트에서 module.exports로 쓴다.
 */
(function (root, factory) {
  var api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.F2RNaverLogin = api;
})(typeof self !== 'undefined' ? self : this, function () {
  /** 로그인 뒤 돌아가면 어색하거나 막힌 화면 — 이런 곳에서 누르면 첫 화면으로 돌아간다. */
  var BLOCKED = ['/admin', '/api', '/auth', '/login', '/oauth2', '/account', '/signin', '/logout', '/register', '/error'];

  function isSafeInternal(url) {
    if (!url || typeof url !== 'string') return false;
    if (url.charAt(0) !== '/' || url.indexOf('//') === 0) return false;
    if (url.indexOf('..') >= 0 || url.indexOf('\\') >= 0) return false;
    return !/[\u0000-\u001f\u007f]/.test(url);
  }

  function isBlocked(path) {
    return BLOCKED.some(function (p) { return path === p || path.indexOf(p + '/') === 0; });
  }

  /**
   * 로그인 뒤 돌아갈 주소. 첫 화면이 넘겨 둔 복귀 주소(pending — 「로그인 필요」 안내로 들어온 경우)나
   * 첫 화면의 ?returnUrl=이 있으면 그 주소를 쓰고, 없으면 지금 보던 화면.
   */
  function targetUrl(pathname, search, pending) {
    var path = pathname || '/';
    var params;
    try { params = new URLSearchParams(search || ''); } catch (e) { params = null; }
    var candidate;
    if (pending) {
      candidate = pending;
    } else if (path === '/' && params && params.get('returnUrl')) {
      candidate = params.get('returnUrl');
    } else {
      if (params) { params.delete('login'); params.delete('returnUrl'); }
      var q = params ? params.toString() : '';
      candidate = path + (q ? '?' + q : '');
    }
    if (!isSafeInternal(candidate)) return '/';
    var candidatePath = candidate.split('?')[0];
    return isBlocked(candidatePath) ? '/' : candidate;
  }

  /** role이 'tutor'면 처음 가입할 때 강사 계정으로 만든다(회원가입 화면 「강사」 탭). 이미 가입한 회원은 그대로. */
  function startHref(target, role) {
    return '/auth/naver/start?returnUrl=' + encodeURIComponent(target || '/') + (role === 'tutor' ? '&role=tutor' : '');
  }

  /** 원장님·선생님 앱이나 초대 링크로 돌아갈 사람은 처음 가입할 때 강사 계정이 된다. 그 밖에는 화면에서 고른 자리. */
  function roleFor(target, chosen) {
    if (/^\/(teacher|t)(\/|\?|$)/.test(target || '')) return 'tutor';
    return chosen === 'tutor' ? 'tutor' : '';
  }

  /** 구글·카카오 단추 양식에 돌아갈 주소와 자리를 채운다. 초대 링크처럼 이미 채워진 양식은 그대로 둔다. */
  function fillSocial(form, target, chosen) {
    var url = form.elements.returnUrl, role = form.elements.role;
    if (!url || url.value) return;
    url.value = target;
    if (role) role.value = roleFor(target, chosen);
  }

  if (typeof document !== 'undefined') {
    document.addEventListener('submit', function (event) {
      var form = event.target;
      if (!form.getAttribute || !/^\/auth\/(google|kakao)\/quick$/.test(form.getAttribute('action'))) return;
      var picked = document.querySelector('[data-naver-role]');
      fillSocial(form, targetUrl(location.pathname, location.search, window.__f2rLoginReturnUrl), picked && picked.getAttribute('data-naver-role'));
    }, true);
    document.addEventListener('click', function (event) {
      var btn = event.target.closest && event.target.closest('[data-naver-login]');
      if (!btn) return;
      event.preventDefault();
      var target = targetUrl(location.pathname, location.search, window.__f2rLoginReturnUrl);
      location.href = startHref(target, roleFor(target, btn.getAttribute('data-naver-role')));
    });
  }

  return { targetUrl: targetUrl, startHref: startHref, roleFor: roleFor, fillSocial: fillSocial, isSafeInternal: isSafeInternal };
});
