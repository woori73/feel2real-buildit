/* F2R 홈 첫 화면 「별빛포구」(2027-01-02 원장 지시): 목록이나 건물을 누르면 코디가 그 건물로 걸어간 뒤 그 쪽이 열린다.
   걸음 그림(images/home/harbor/codi.webp)은 home_town/codi.js·moves.js로 그린 것: 가로 9칸(서 있기 1, 걷기 8), 세로 8방향(앞부터 시계 반대쪽). */
(function (root) {
  'use strict';

  // 건물마다 코디가 설 자리(그림 너비·높이에 대한 비율)
  var SPOTS = { ebs: [.655, .68], grade1: [.775, .42], high: [.49, .8], english: [.245, .76], math: [.285, .44], test: [.497, .345] };
  var HOME = [.49, .56], RATIO = 642 / 1014;

  // 홈에 있다가 다른 쪽으로 옮겨 간 칸. 예전 주소로 들어와도 바로 그 쪽으로 간다.
  var MOVED = {
    high: '/study/high/ebs', 'high-title': '/study/high/ebs', 'high-short': '/study/high/ebs#high-short', 'high-plan': '/study/high/ebs#high-plan',
    'high-korean': '/study/high/korean', 'high-zero': '/study/high/zero', 'high-math': '/study/high/math',
    weekly: '/study/w/1-1', board: '/study/w/1-1', grade1: '/study/high/grade1', lecture: '/study/middle/math',
    'middle-ibt': '/study/middle/toefl', 'middle-ibt-link': '/study/middle/toefl#middle-ibt-link', 'middle-ibt-video': '/study/middle/toefl#middle-ibt-video',
    'high-sat-ap': '/study/high/sat-ap', 'high-sat-ap-link': '/study/high/sat-ap#high-sat-ap-link', students: '#harbor'
  };

  /** 예전 #주소가 옮겨 간 곳. 옮기지 않은 칸이면 null */
  function movedTo(hash) {
    var id = String(hash || '').replace(/^#/, '');
    return Object.prototype.hasOwnProperty.call(MOVED, id) ? MOVED[id] : null;
  }

  /** 걷는 쪽에 맞는 걸음 그림 줄(0~7) */
  function facing(dx, dy) { return (Math.round(Math.atan2(dx, dy) / (Math.PI / 4)) + 8) % 8; }

  /** 걷는 시간(ms). 멀수록 길지만 1.1초를 넘지 않는다. */
  function walkTime(dx, dy) { return Math.min(1100, Math.hypot(dx, dy) * 2600); }

  function init(doc) {
    var win = doc.defaultView, map = doc.getElementById('fb-map');
    function follow() { var to = movedTo(win.location.hash); if (to) win.location.replace(to); }
    win.addEventListener('hashchange', follow);
    follow();
    if (!map) return;
    var codi = map.querySelector('.fb-codi'), shade = map.querySelector('.fb-shade');
    var rows = Array.prototype.slice.call(doc.querySelectorAll('.fb-row')), pins = Array.prototype.slice.call(map.querySelectorAll('.fb-pin'));
    var x = HOME[0], y = HOME[1], row = 0, frame = 0, going = null;

    function put(col) {
      var w = map.clientWidth, h = map.clientHeight, size = .78 + .34 * y;
      codi.style.transform = 'translate(' + (x * w - codi.offsetWidth / 2) + 'px,' + (y * h - codi.offsetHeight * .92) + 'px) scale(' + size + ')';
      shade.style.transform = 'translate(' + (x * w - shade.offsetWidth / 2) + 'px,' + (y * h - shade.offsetHeight / 2) + 'px) scale(' + size + ')';
      codi.style.backgroundPosition = col * 12.5 + '% ' + row * 100 / 7 + '%';
    }
    function walk(to, done) {
      win.cancelAnimationFrame(frame);
      var sx = x, sy = y, dx = to[0] - x, dy = to[1] - y, t0 = null;
      var still = win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches;
      var time = still ? 0 : walkTime(dx, dy * RATIO);
      if (time > 30) row = facing(dx, dy * RATIO);
      function tick(now) {
        if (t0 === null) t0 = now;
        var k = time > 30 ? Math.min(1, (now - t0) / time) : 1;
        x = sx + dx * k; y = sy + dy * k;
        if (k < 1) { put(1 + Math.floor((now - t0) / 55) % 8); frame = win.requestAnimationFrame(tick); return; }
        row = 0; put(0); done();
      }
      frame = win.requestAnimationFrame(tick);
    }
    function mark(place, link) {
      pins.forEach(function (p) { p.classList.toggle('is-on', p.dataset.place === place); });
      rows.forEach(function (r) { r.classList.toggle('is-on', r === link); });
    }
    /** 그 건물로 걸어간 뒤 연다. 걷는 동안 같은 줄을 한 번 더 누르면 바로 연다. */
    function visit(link) {
      var place = link.dataset.place, href = link.getAttribute('href');
      if (going === link) { win.location.assign(href); return; }
      going = link;
      mark(place, link);
      walk(SPOTS[place], function () { if (going === link) win.location.assign(href); });
    }
    rows.forEach(function (r) {
      r.addEventListener('click', function (e) {
        // 새 창으로 열기는 브라우저에 맡긴다
        if (e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
        e.preventDefault();
        visit(r);
      });
    });
    pins.forEach(function (p) {
      p.addEventListener('click', function () {
        var place = p.dataset.place, mine = rows.filter(function (r) { return r.dataset.place === place; });
        if (mine.length === 1) { visit(mine[0]); return; }
        going = null;
        mark(place);
        walk(SPOTS[place], function () {
          doc.querySelector('.fb-group[data-place="' + place + '"]').scrollIntoView({ behavior: 'smooth', block: 'start' });
        });
      });
    });
    // 뒤로 가기로 돌아오면 처음 모습으로
    win.addEventListener('pageshow', function (e) { if (e.persisted) { going = null; mark(null); put(0); } });
    win.addEventListener('resize', function () { put(0); });
    put(0);
  }

  var api = { SPOTS: SPOTS, MOVED: MOVED, movedTo: movedTo, facing: facing, walkTime: walkTime, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
  else init(root.document);
})(typeof window !== 'undefined' ? window : null);
