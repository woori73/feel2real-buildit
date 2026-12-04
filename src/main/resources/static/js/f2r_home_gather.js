/* F2R 홈 「흩어진 일이 코디 하나로」 장면 (2026-12-04 원장 지시: 게스탈트 분위기를 우리 소재로 시도).
 * - #gather 칸을 아래로 내리면: 학원 서류 카드가 흩어져 있다가 → 한 더미로 모이고 → 코디가 자라고 → 잎이 날아오른다.
 * - 3D 실시간 계산 없이 카드·잎의 transform만 바꾼다(휴대폰 부담 적게). 칸이 화면에 보일 때만 계산한다.
 * - 움직임 줄이기 설정이거나 JS가 꺼져 있으면 마지막 장면(코디 + 마지막 문장)만 보인다. */
(function (root) {
  'use strict';

  var DOCS = [['출석부 12월', '16:02 등원'], ['채점지', '34 / 40'], ['12월 수납', '미납 3명'], ['학부모 공지', '초안'],
    ['시간표', '월·수·금'], ['내신 직보', '중2 8과'], ['상담 메모', '김○수'], ['장부', '11월 마감'],
    ['단원평가', '18번까지'], ['보강 일정', '토 10시'], ['교재 주문', '12권'], ['성적표', '2학기'],
    ['숙제 확인', '8명'], ['시험 범위', '7·8과']];
  var LINES = [[0, '원장님 일은 여기저기 흩어져 있어요', '출석부, 채점지, 수납, 공지…'],
    [0.3, '말 한마디면 한곳으로', '「김민수 출석」 「채점해 줘」'],
    [0.58, '코디가 하나로 모아요', '기록·채점·수납을 코디가 챙겨요'],
    [0.8, '이제 코디에게 말하세요', '학원에서 시작해 여러 일터로']];
  var LEAF = ['#f2b866', '#f2b866', '#e9a94a', '#1a7a6a', '#7cc4a8'];

  function clamp01(a, b, v) { return Math.min(1, Math.max(0, (v - a) / (b - a))); }
  function ease(t) { return t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2; }
  function lerp(a, b, t) { return a + (b - a) * t; }

  /** 칸 안에서 얼마나 내려왔는지(0~1). top = 칸 윗변의 화면 위치(음수면 지나감), height = 칸 높이, vh = 화면 높이 */
  function progressOf(top, height, vh) {
    var len = height - vh;
    return len > 0 ? clamp01(0, len, -top) : 1;
  }

  /** 장면 단계: gather(모임) · fold(작아짐) · codi(코디 자람) · leaves(잎) — 모두 0~1 */
  function phases(p) {
    return { gather: ease(clamp01(0.2, 0.52, p)), fold: ease(clamp01(0.52, 0.66, p)),
      codi: ease(clamp01(0.56, 0.74, p)), leaves: clamp01(0.7, 1, p) };
  }

  /** p 위치의 문장 [제목, 작은 글] */
  function lineAt(p) {
    var cur = LINES[0];
    for (var i = 0; i < LINES.length; i++) if (p >= LINES[i][0]) cur = LINES[i];
    return [cur[1], cur[2]];
  }

  function init(doc) {
    var sec = doc.querySelector('[data-gather]');
    if (!sec) return null;
    var win = doc.defaultView || {};
    var stage = sec.querySelector('[data-gather-stage]');
    var codi = sec.querySelector('[data-gather-codi]');
    var title = sec.querySelector('[data-gather-title]');
    var sub = sec.querySelector('[data-gather-sub]');
    var go = sec.querySelector('[data-gather-go]');
    if (go) go.addEventListener('click', function (e) {
      var skip = doc.querySelector('[data-codi-skip-intro]');
      var intro = doc.getElementById('intro');
      if (!skip || !intro) return;
      e.preventDefault();
      skip.click();
      intro.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
    var still = !!(win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    if (still || !stage || !win.requestAnimationFrame) return { still: true };

    sec.classList.add('is-live');
    var seed = 73;
    function rnd() { seed = seed * 16807 % 2147483647; return seed / 2147483647; }
    var cardBox = doc.createElement('div');
    cardBox.className = 'f2r-gather-cards';
    cardBox.setAttribute('aria-hidden', 'true');
    var cards = DOCS.map(function (d, i) {
      var el = doc.createElement('div');
      el.className = 'f2r-gather-card';
      el.innerHTML = '<b></b><i></i><i></i><i></i><i></i><em></em>';
      el.querySelector('b').textContent = d[0];
      el.querySelector('em').textContent = d[1];
      cardBox.appendChild(el);
      return { el: el, x: rnd(), y: rnd(), r: (rnd() - 0.5) * 50, d: (rnd() - 0.5) * 0.08, sr: (rnd() - 0.5) * 8, i: i };
    });
    var leafBox = doc.createElement('div');
    leafBox.className = 'f2r-gather-leaves';
    leafBox.setAttribute('aria-hidden', 'true');
    var leaves = [];
    for (var n = 0; n < 40; n++) {
      var lf = doc.createElement('span');
      lf.style.background = LEAF[n % LEAF.length];
      leafBox.appendChild(lf);
      leaves.push({ el: lf, x: (rnd() - 0.5) * 1.1, t: rnd() * 0.35, s: 0.6 + rnd() * 0.9, w: rnd() * 6.28 });
    }
    stage.insertBefore(cardBox, codi);
    stage.appendChild(leafBox);

    var lastLine = '';
    function draw() {
      var rect = sec.getBoundingClientRect();
      var p = progressOf(rect.top, rect.height, win.innerHeight || 800);
      var W = stage.clientWidth, H = stage.clientHeight;
      var cw = cards[0].el.offsetWidth, ch = cw * 4 / 3, cx = W / 2, cy = H * 0.58;
      var ph = phases(p), drift = p * 0.6;
      cards.forEach(function (c) {
        var sx = lerp(0.04, 0.96, c.x) * W - cw / 2 + Math.sin(drift * 6 + c.i) * 14;
        var sy = lerp(0.3, 0.92, c.y) * H - ch / 2 + c.d * H * drift * 4;
        var x = lerp(sx, cx - cw / 2 + (c.i % 3 - 1) * 3, ph.gather), y = lerp(sy, cy - ch / 2 - c.i * 2.2, ph.gather);
        var r = lerp(c.r + drift * 200 * c.d, c.sr, ph.gather), s = 1, o = 1;
        if (ph.fold > 0) { x = lerp(x, cx - cw / 2, ph.fold); y = lerp(y, cy - ch / 2, ph.fold); s = lerp(1, 0.15, ph.fold); o = 1 - ph.fold; r = lerp(r, 0, ph.fold); }
        c.el.style.transform = 'translate(' + x.toFixed(1) + 'px,' + y.toFixed(1) + 'px) rotate(' + r.toFixed(1) + 'deg) scale(' + s.toFixed(3) + ')';
        c.el.style.opacity = o.toFixed(3);
      });
      codi.style.opacity = ph.codi.toFixed(3);
      codi.style.transform = 'translate(-50%,-50%) scale(' + lerp(0.2, 1, ph.codi).toFixed(3) + ')';
      stage.style.setProperty('--gather-glow', (ph.codi * 0.9).toFixed(3));
      leaves.forEach(function (l) {
        var t = ph.leaves > 0 ? (ph.leaves * 1.6 + l.t * 2.8) % 1 : 0;
        var x = cx + l.x * W * t + Math.sin(l.w + t * 9) * 20, y = cy - 40 - t * H * 0.75;
        l.el.style.opacity = (t > 0 ? Math.min(1, t * 6, ph.leaves * 4) * (1 - clamp01(0.7, 1, t)) : 0).toFixed(3);
        l.el.style.transform = 'translate(' + x.toFixed(1) + 'px,' + y.toFixed(1) + 'px) rotate(' + (l.w * 60 + t * 300).toFixed(0) + 'deg) scale(' + l.s.toFixed(2) + ')';
      });
      var line = lineAt(p);
      if (line[0] !== lastLine) { lastLine = line[0]; title.textContent = line[0]; sub.textContent = line[1]; }
    }
    var visible = false, queued = false;
    function tick() { queued = false; if (visible) draw(); }
    function request() { if (!queued) { queued = true; win.requestAnimationFrame(tick); } }
    if (win.IntersectionObserver) {
      var io = new win.IntersectionObserver(function (es) { visible = es[0].isIntersecting; if (visible) request(); });
      io.observe(sec);
    } else visible = true;
    win.addEventListener('scroll', request, { passive: true });
    win.addEventListener('resize', request);
    draw();
    return { draw: draw };
  }

  var api = { DOCS: DOCS, LINES: LINES, progressOf: progressOf, phases: phases, lineAt: lineAt, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : null);
