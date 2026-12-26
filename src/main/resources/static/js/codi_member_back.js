// 회원 앱(F2R 지피지기)에서 연 우리 화면에는 맨 위에 앱으로 돌아가는 줄을 붙인다(원장 지시 2026-12-27 「링크가 되면 앱으로 못 돌아옴」).
// 안드로이드 앱은 모든 화면에 이 파일을 넣고(?app=1), 웹에서는 회원 앱 첫 화면을 거쳐 온 때만 붙인다.
(function () {
  'use strict';
  /** 앱 첫 화면과 대화(/codi, /codi/…)에는 이미 돌아가는 표시가 있다. */
  function needsBar(path) {
    return path !== '/codi' && path.indexOf('/codi/') !== 0;
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { needsBar: needsBar };
  if (typeof document === 'undefined') return;
  var app = /[?&]app=1/.test((document.currentScript && document.currentScript.src) || '');
  try {
    if (app) sessionStorage.setItem('f2rMemberApp', '1');
    app = app || sessionStorage.getItem('f2rMemberApp') === '1';
  } catch (e) { /* 저장소가 막히면 앱이 직접 넣은 때만 붙인다 */ }
  if (!app || !needsBar(location.pathname) || document.getElementById('f2rAppBack')) return;
  // 맨 위에 이미 앱으로 가는 링크가 보이면 또 붙이지 않는다.
  var there = Array.prototype.some.call(document.querySelectorAll('a[href^="/codi/in"]'), function (a) {
    var box = a.getBoundingClientRect();
    return box.height > 0 && box.top + window.scrollY < 160;
  });
  if (there) return;
  var bar = document.createElement('a');
  bar.id = 'f2rAppBack';
  bar.href = '/codi/in';
  bar.textContent = '‹ F2R 지피지기로 돌아가기';
  bar.style.cssText = 'position:sticky;top:0;z-index:2147483000;display:flex;align-items:center;min-height:48px;padding:0 16px;'
    + 'background:#fff;border-bottom:1px solid #E1E6ED;color:#2D6590;font-weight:700;font-size:16px;text-decoration:none';
  document.body.insertBefore(bar, document.body.firstChild);
})();
