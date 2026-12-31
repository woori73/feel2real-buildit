/* 화면 이어받기: 휴대폰(또는 전용 웹 화면)의 지금 모습을 계속 받아 보여 주고, 누르기·밀기·글을 그대로 보낸다. */
(function (root) {
  'use strict';

  /** 사진 위의 손가락 자리를 휴대폰의 실제 점으로 바꾼다. 사진 밖이면 null. */
  function point(box, size, x, y) {
    if (!box.width || !box.height || !size) return null;
    var fx = (x - box.left) / box.width, fy = (y - box.top) / box.height;
    if (fx < 0 || fy < 0 || fx > 1 || fy > 1) return null;
    return { x: Math.min(size.width - 1, Math.round(fx * size.width)), y: Math.min(size.height - 1, Math.round(fy * size.height)) };
  }

  /** 손가락을 댔다 뗀 것이 누르기인가, 길게 누르기인가, 밀기인가. moved는 화면 위 거리(px). */
  function gesture(from, to, moved, ms) {
    if (!from || !to) return null;
    if (moved < 10) return { action: ms >= 550 ? 'long_press' : 'tap', x: from.x, y: from.y };
    return { action: 'swipe', x: from.x, y: from.y, x2: to.x, y2: to.y, ms: Math.max(80, Math.min(1500, Math.round(ms))) };
  }

  /** 받은 답으로 화면에 보일 안내. 사진이 있으면 빈 글. */
  function noteOf(frame, web) {
    if (frame.status !== 'OK') return frame.message || '연결이 끊겼어요. 다시 잇고 있어요.';
    if (frame.state === 'closed') return 'AI가 웹 일을 시작하면 여기에 그 화면이 보여요.';
    if (frame.state === 'off') return '휴대폰 화면이 꺼져 있어요.';
    if (frame.state === 'locked') return '휴대폰이 잠겨 있어요. 잠금은 휴대폰에서 풀어 주세요.';
    return frame.image ? '' : '화면을 불러오는 중이에요.';
  }

  var api = { point: point, gesture: gesture, noteOf: noteOf };
  if (typeof module === 'object' && module.exports) { module.exports = api; return; }

  var $ = function (id) { return document.getElementById(id); };
  var web = new URLSearchParams(location.search).get('view') === 'web';
  var size = null, timer = null, turn = 0, busy = Promise.resolve(), saidUntil = 0;

  function post(path, body) {
    var stop = new AbortController(), late = setTimeout(function () { stop.abort(); }, 20000);
    return fetch('/api/codi/phone/take/' + path, { method: 'POST', credentials: 'same-origin', signal: stop.signal,
      headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined })
      .then(function (response) {
        if (response.ok && !response.redirected) return response.json();
        return { status: 'FAILED', message: response.status === 401 || response.redirected ? '로그인이 풀렸어요. 다시 로그인해 주세요.' : '' };
      })
      .catch(function () { return { status: 'FAILED', message: '' }; })
      .finally(function () { clearTimeout(late); });
  }

  function say(text) { $('note').textContent = text; saidUntil = text ? Date.now() + 2500 : 0; }

  function show(frame) {
    var text = noteOf(frame, web);
    if (text || Date.now() > saidUntil) $('note').textContent = text;
    if (frame.width) size = { width: frame.width, height: frame.height };
    if (frame.image) $('screen').src = 'data:image/jpeg;base64,' + frame.image;
    $('screen').hidden = !frame.image;
    $('wake').hidden = frame.state !== 'off';
    $('ask').hidden = !frame.question;
    if (frame.question) $('askText').textContent = frame.question;
  }

  /** 한 장 받고 나서 다음 장을 부른다(겹쳐 부르지 않는다). 이 화면을 보지 않을 때는 멈춘다. */
  function look(wait) {
    clearTimeout(timer);
    var mine = ++turn;
    timer = setTimeout(function () {
      if (document.hidden) return;
      post('frame?web=' + web).then(function (frame) {
        if (mine !== turn) return;
        show(frame);
        look(frame.status === 'OK' && frame.image ? 350 : 2000);
      });
    }, wait);
  }

  function act(body) {
    body.web = web;
    var before = busy;
    busy = before.then(function () { return post('act', body); }).then(function (done) {
      if (done.status !== 'OK') say(done.message || '보내지 못했어요. 다시 해 주세요.');
      if (done.options) pick(done);
      look(120);
      return done;
    });
    return busy;
  }

  function pick(choices) {
    $('pickList').replaceChildren.apply($('pickList'), choices.options.map(function (name) {
      var button = document.createElement('button');
      button.type = 'button';
      button.textContent = name;
      button.onclick = function () { $('pick').hidden = true; act({ action: 'choose', ref: choices.ref, text: name }); };
      return button;
    }));
    $('pick').hidden = false;
  }

  function view(next) {
    web = next;
    size = null;
    $('viewPhone').setAttribute('aria-pressed', String(!web));
    $('viewWeb').setAttribute('aria-pressed', String(web));
    document.querySelectorAll('.phone-only').forEach(function (b) { b.hidden = web; });
    $('screen').hidden = true;
    $('pick').hidden = true;
    saidUntil = 0;
    $('note').textContent = '화면을 불러오는 중이에요.';
    look(0);
  }

  var down = null;
  var picture = $('screen');
  var at = function (e) { return point(picture.getBoundingClientRect(), size, e.clientX, e.clientY); };
  picture.addEventListener('pointerdown', function (e) {
    down = { id: e.pointerId, from: at(e), x: e.clientX, y: e.clientY, t: performance.now() };
    picture.setPointerCapture(e.pointerId);
  });
  picture.addEventListener('pointerup', function (e) {
    if (!down || down.id !== e.pointerId) return;
    var start = down, box = picture.getBoundingClientRect();
    down = null;
    // 사진 밖에서 손을 떼도 가장자리까지 민 것으로 본다.
    var to = point(box, size, Math.max(box.left, Math.min(box.right, e.clientX)), Math.max(box.top, Math.min(box.bottom, e.clientY)));
    var done = gesture(start.from, to, Math.hypot(e.clientX - start.x, e.clientY - start.y), performance.now() - start.t);
    if (done && web && done.action === 'long_press') done.action = 'tap';
    if (done) act(done);
  });
  picture.addEventListener('pointercancel', function () { down = null; });
  picture.addEventListener('contextmenu', function (e) { e.preventDefault(); });
  var wheeled = 0;
  picture.addEventListener('wheel', function (e) {
    e.preventDefault();
    var p = at(e);
    if (!p || Date.now() - wheeled < 350) return;
    wheeled = Date.now();
    var way = Math.round(size.height * 0.3) * (e.deltaY > 0 ? -1 : 1);
    var from = Math.max(size.height * 0.2, Math.min(size.height * 0.8, p.y));
    act({ action: 'swipe', x: p.x, y: Math.round(from), x2: p.x, y2: Math.round(Math.max(10, Math.min(size.height - 10, from + way))), ms: 250 });
  }, { passive: false });

  $('write').addEventListener('submit', function (e) {
    e.preventDefault();
    var words = $('words').value;
    if (!words) return;
    act({ action: 'text', text: words }).then(function (done) { if (done.status === 'OK') $('words').value = ''; });
  });
  $('hide').onclick = function () {
    var on = $('words').classList.toggle('masked');
    $('hide').setAttribute('aria-pressed', String(on));
  };
  document.querySelectorAll('[data-act]').forEach(function (b) { b.onclick = function () { act({ action: b.dataset.act }); }; });
  $('wake').onclick = function () { act({ action: 'wake' }); };
  $('askYes').onclick = function () { $('ask').hidden = true; act({ action: 'answer', enter: true }); };
  $('askNo').onclick = function () { $('ask').hidden = true; act({ action: 'answer', enter: false }); };
  $('pickClose').onclick = function () { $('pick').hidden = true; };
  $('viewPhone').onclick = function () { view(false); };
  $('viewWeb').onclick = function () { view(true); };
  document.addEventListener('visibilitychange', function () { if (!document.hidden) look(0); });
  view(web);
})(this);
