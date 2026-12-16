// 앱 간편 로그인. 크롬 쪽: 시작 화면은 고른 로그인을 바로 시작하고, 끝 화면은 코디 앱을 바로 연다.
// 코디 앱 안(WebView): 구글·카카오·네이버 단추를 누르면 앱 판·표시와 상관없이 크롬에서 앱 간편 로그인을 연다(원장 2026-12-16 실사용:
// 앱 표시가 서버에 닿지 않아 예전 단추가 보이고 로그인이 안 됨).
(function () {
  var START = '/auth/app-login/start?via=';
  function inApp(win) {
    var cap = win.Capacitor;
    return !!(cap && cap.isNativePlatform && cap.isNativePlatform());
  }
  function openOutside(win, url) {
    var launcher = win.Capacitor && win.Capacitor.Plugins && win.Capacitor.Plugins.AppLauncher;
    if (launcher && launcher.openUrl) {
      return Promise.resolve(launcher.openUrl({ url: url })).catch(function () { win.location.assign(url); });
    }
    win.location.assign(url);
  }
  function socialVia(target) {
    if (!target || !target.getAttribute) return null;
    var action = target.getAttribute('action');
    if (action === '/auth/google/quick') return 'google';
    if (action === '/auth/kakao/quick') return 'kakao';
    return null;
  }
  function linkVia(link) {
    if (!link || !link.getAttribute) return null;
    if (link.hasAttribute && link.hasAttribute('data-naver-login')) return 'naver';
    var href = link.getAttribute('href') || '';
    return href.indexOf(START) === 0 ? (href.slice(START.length) || 'google') : null;
  }
  function nativePlugin(win) {
    return win.Capacitor && win.Capacitor.Plugins && win.Capacitor.Plugins.CodiLogin;
  }
  function say(win, text) {
    if (win.alert) win.alert(text);
  }
  /**
   * 휴대폰 기본 로그인(원장 2026-12-16): 구글 = 휴대폰 계정 고르기, 카카오 = 카카오톡. 받은 확인값을 이 화면에서 서버로 보내
   * 홈페이지와 같은 계정으로 로그인한다(크롬 왕복 없음). 이 휴대폰에서 안 되면 예전 크롬 왕복으로 돌아간다.
   * 결과: 'in'(로그인됨), 'cancelled', 'outside'(크롬으로), 'refused'(서버가 거절, 안내 표시).
   */
  function nativeLogin(win, via) {
    var plugin = nativePlugin(win);
    var fallback = function () { openOutside(win, win.location.origin + START + via); return 'outside'; };
    return win.fetch('/auth/app-login/native/config', { credentials: 'same-origin', cache: 'no-store' })
      .then(function (r) { return r.json(); })
      .then(function (config) {
        if (via === 'google' && config.google) return plugin.google({ clientId: config.google });
        if (via === 'kakao' && config.kakao) return plugin.kakao({ appKey: config.kakao });
        throw { code: 'unavailable' };
      })
      .then(function (got) {
        return win.fetch('/auth/app-login/native', {
          method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ provider: via, token: got.token })
        }).then(function (r) {
          return r.json().then(function (body) {
            if (r.ok) { win.location.assign(body.next || '/codi'); return 'in'; }
            say(win, body.message || '로그인하지 못했어요. 다시 눌러 주세요.');
            return 'refused';
          });
        });
      }, function (e) {
        if (e && e.code === 'cancelled') return 'cancelled';
        return fallback();
      });
  }
  /** 카카오 간편 로그인을 이 화면 안에서 시작한다. 새 양식을 form.submit()으로 보내 가로채기(submit 이벤트)를 다시 타지 않는다. */
  function kakaoHere(doc) {
    var form = doc.createElement('form');
    form.method = 'post';
    form.action = '/auth/kakao/quick';
    var agree = doc.createElement('input');
    agree.type = 'hidden';
    agree.name = 'confirm14';
    agree.value = 'true';
    form.appendChild(agree);
    doc.body.appendChild(form);
    form.submit();
    return form;
  }
  /** 앱 안이면 간편 로그인 단추를 가로챈다: 새 앱은 휴대폰 기본 로그인(네이버는 이 화면 안), 예전 앱은 크롬 왕복. 걸었으면 true. */
  function wireApp(doc, win) {
    if (!inApp(win)) return false;
    function go(event, via) {
      event.preventDefault();
      event.stopPropagation();
      if (nativePlugin(win) && via === 'naver') { win.location.assign('/auth/naver/start'); return; }
      // 카카오는 앱 화면 안에서 웹 로그인으로 한다(홈페이지와 같은 등록을 그대로 씀, 원장 2026-12-16 「키받고 등록하는 거 안 함」).
      if (nativePlugin(win) && via === 'kakao') { kakaoHere(doc); return; }
      if (nativePlugin(win)) { nativeLogin(win, via); return; }
      openOutside(win, win.location.origin + START + via);
    }
    doc.addEventListener('submit', function (event) {
      var via = socialVia(event.target);
      if (via) go(event, via);
    }, true);
    doc.addEventListener('click', function (event) {
      var link = event.target && event.target.closest ? event.target.closest('a') : null;
      var via = linkVia(link);
      if (via) go(event, via);
    }, true);
    return true;
  }
  function startTarget(doc, via) {
    if (via === 'kakao') return doc.querySelector('form[action="/auth/kakao/quick"]');
    if (via === 'naver') return doc.querySelector('[data-app-login-naver]');
    return doc.querySelector('form[action="/auth/google/quick"]');
  }
  /** 양식의 로그인 단추를 누른다(단추의 confirm14=true가 같이 가야 서버가 바로 로그인한다. form.submit()은 단추 값을 빼먹는다). */
  function submitQuick(form) {
    var button = form.querySelector && form.querySelector('button[type="submit"]');
    if (button && button.click) button.click();
    else form.submit();
  }
  function run(doc, win) {
    var start = doc.querySelector('[data-app-login-start]');
    if (start && inApp(win)) {
      // 예전 앱이 시작 화면을 앱 안에서 열었다: 크롬에서 다시 연다(로그인 표시는 크롬에 있어야 앱으로 돌아온다).
      openOutside(win, win.location.origin + START + (start.getAttribute('data-via') || 'google'));
      return 'outside';
    }
    if (start) {
      var target = startTarget(doc, start.getAttribute('data-via'));
      if (target && target.tagName === 'FORM') submitQuick(target);
      else if (target) win.location.assign(target.getAttribute('href'));
      return 'start';
    }
    var finish = doc.querySelector('[data-app-login-finish]');
    if (finish) {
      win.location.assign(finish.getAttribute('data-intent'));
      return 'finish';
    }
    return wireApp(doc, win) ? 'app' : null;
  }
  if (typeof module !== 'undefined') module.exports = { run: run, submitQuick: submitQuick, nativeLogin: nativeLogin, kakaoHere: kakaoHere, startTarget: startTarget, wireApp: wireApp, linkVia: linkVia };
  else run(document, window);
})();
