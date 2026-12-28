/* F2R 홈 「코디 보기」 접힌 칸 열기(2026-12-25). 예전 주소(/#how, /#short-5, /#proof …)로 들어와도 그 칸을 펴서 보여 준다. */
(function (root) {
  'use strict';

  /** 주소의 #아이디가 접힌 칸 안에 있으면 그 칸을 펴고 요소를 돌려준다. 없으면 null */
  function openFor(doc, hash) {
    var id = String(hash || '').replace(/^#/, '');
    var target = id && doc.getElementById(id);
    var fold = target && target.closest && target.closest('.fr-fold');
    if (!fold) return null;
    fold.open = true;
    return target;
  }

  /** 접힌 칸의 쇼츠 표지는 펼칠 때 받는다: data-fold-poster를 poster로 옮긴다. */
  function showPosters(fold) {
    Array.prototype.forEach.call(fold.querySelectorAll('video[data-fold-poster]'), function (v) {
      v.setAttribute('poster', v.getAttribute('data-fold-poster'));
      v.removeAttribute('data-fold-poster');
    });
  }

  function init(doc) {
    var win = doc.defaultView;
    // 접혀 있던 동안 크기를 못 잰 장면(궤도·모으기)이 다시 재게 한다
    Array.prototype.forEach.call(doc.querySelectorAll('.fr-fold'), function (f) {
      if (f.open) showPosters(f);
      f.addEventListener('toggle', function () { if (f.open) showPosters(f); win.dispatchEvent(new win.Event('resize')); });
    });
    function go(hash) {
      var t = openFor(doc, hash);
      if (t) win.requestAnimationFrame(function () { t.scrollIntoView({ block: 'start' }); });
    }
    doc.addEventListener('click', function (e) {
      var a = e.target.closest && e.target.closest('a[href^="#"]');
      if (!a) return;
      go(a.getAttribute('href'));
      // 「코디 켜기」: 소개 영상을 건너뛰고 코디 화면부터
      if (a.hasAttribute('data-open-codi')) { var s = doc.querySelector('[data-codi-skip-intro]'); if (s) s.click(); }
    });
    win.addEventListener('hashchange', function () { go(win.location.hash); });
    go(win.location.hash);
    watchStart(doc, win);
    topButton(doc, win);
  }

  /** 휴대폰 아래 「앱 시작하기」 단추는 첫 화면의 시작 단추가 보이는 동안 숨긴다. */
  function watchStart(doc, win) {
    var bar = doc.querySelector('.fr-bar'), start = doc.querySelector('#start .fr-act');
    if (!bar || !start || !win.IntersectionObserver) return;
    new win.IntersectionObserver(function (e) { bar.classList.toggle('is-away', e[e.length - 1].isIntersecting); }).observe(start);
  }

  /** 「맨 위로」 화살표: 한 화면 넘게 내려가면 나오고, 누르면 바로 맨 위로 간다(2026-12-28 원장 요청). */
  function topButton(doc, win) {
    var b = doc.querySelector('.fr-top');
    if (!b) return;
    function show() { b.classList.toggle('is-away', win.scrollY < win.innerHeight); }
    b.addEventListener('click', function () { win.scrollTo({ top: 0, behavior: 'instant' }); });
    win.addEventListener('scroll', show, { passive: true });
    show();
  }

  var api = { openFor: openFor, showPosters: showPosters, init: init, watchStart: watchStart, topButton: topButton };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : null);
