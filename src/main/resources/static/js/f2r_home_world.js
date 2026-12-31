/* F2R 홈 세계관 영상 틀 (2026-12-04 원장 지시: 「제안대로 하기」).
 * - 2026-12-25부터 저절로 열지 않는다(버튼으로만). data-world-auto를 붙이면 예전처럼 방문마다 처음 한 번, 홈 위에 세계관 영상을 화면 가득 재생한다:
 *   1인칭 구름 돌파 → 카오스 차원(학원 문제 빌런) → 코디·세븐 → 평온한 차원. 끝나면 지금 첫 화면(쇼츠)으로 이어진다.
 * - 영상은 차원연산2가 GPU로 만든다. 파일이 아직 없으면 아무것도 보이지 않는다(주소를 먼저 확인).
 * - 배경음·효과음이 들어 있다(2026-12-05). 처음 자동 재생은 음소거(브라우저가 소리 자동 재생을 막음) + 「소리 켜기」, 다시 보기 버튼으로 열면 소리와 함께.
 *   /video/world/world-intro-wide.mp4·.jpg (16:9, PC), /video/world/world-intro-tall.mp4·.jpg (9:16, 휴대폰)
 * - 「건너뛰기」로 바로 홈. 첫 화면의 「세계관 영상 다시 보기」(data-world-replay)로 언제든 다시 본다. 움직임 줄이기 설정이면 영상 대신 표지 한 장 + 「홈으로」. */
(function (root) {
  'use strict';

  var KEY = 'f2r.worldIntroSeen';

  /** 화면 모양에 맞는 영상 주소(확장자 없이): 세로 화면이면 tall, 아니면 wide */
  function pickSrc(base, w, h) { return base + (h > w ? '-tall' : '-wide'); }

  /** 소리 버튼 글자: 음소거면 「소리 켜기」, 아니면 「소리 끄기」 */
  function soundLabel(muted) { return muted ? '소리 켜기' : '소리 끄기'; }

  /** 보여 줄지: 이번 방문에 아직 안 봤고, 자동 검사 브라우저(webdriver)가 아닐 때만 — 검사 클릭을 가리지 않게 */
  function shouldShow(seen, automated) { return !seen && !automated; }

  function init(doc) {
    var box = doc.querySelector('[data-world-intro]');
    var win = doc.defaultView || {};
    if (!box || !win.fetch) return null;
    var seen = false;
    try { seen = win.sessionStorage.getItem(KEY) === '1'; } catch (e) { /* 저장 불가면 보여 준다 */ }
    // 2026-12-25 원장 승인: 저절로 열지 않는다. data-world-auto를 붙일 때만 첫 방문에 연다.
    var auto = box.hasAttribute('data-world-auto') && shouldShow(seen, !!(win.navigator && win.navigator.webdriver));
    var replays = doc.querySelectorAll('[data-world-replay]');
    var still = !!(win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    var src = pickSrc(box.getAttribute('data-world-intro'), win.innerWidth || 390, win.innerHeight || 844);
    var video = box.querySelector('video'), poster = box.querySelector('img'), skip = box.querySelector('[data-world-skip]');
    var sound = box.querySelector('[data-world-sound]');
    var lastFocus = null;

    function close() {
      if (box.hidden) return;
      try { win.sessionStorage.setItem(KEY, '1'); } catch (e) { /* 다음에도 나올 뿐 */ }
      if (video.pause) video.pause();
      box.classList.add('is-leaving');
      doc.documentElement.classList.remove('world-intro-open');
      setTimeout(function () { box.hidden = true; box.classList.remove('is-leaving'); }, 600);
      if (lastFocus && lastFocus.focus) lastFocus.focus({ preventScroll: true });
    }
    function setMuted(m) {
      video.muted = m;
      if (sound) { sound.textContent = soundLabel(m); sound.setAttribute('aria-pressed', m ? 'false' : 'true'); }
    }
    function open(withSound) {
      lastFocus = doc.activeElement;
      poster.src = src + '.jpg';
      box.hidden = false;
      doc.documentElement.classList.add('world-intro-open');
      if (still) {
        box.classList.add('is-still');
        skip.textContent = '홈으로';
      } else {
        video.poster = src + '.jpg';
        video.src = src + '.mp4';
        try { video.currentTime = 0; } catch (e) { /* 처음부터 */ }
        setMuted(!withSound);
        var pr = video.play && video.play();
        if (pr && pr.catch) pr.catch(function () {
          if (!video.muted) { setMuted(true); var p2 = video.play(); if (p2 && p2.catch) p2.catch(function () { box.classList.add('is-still'); skip.textContent = '홈으로'; }); return; }
          box.classList.add('is-still'); skip.textContent = '홈으로';
        });
      }
      skip.focus({ preventScroll: true });
    }

    skip.addEventListener('click', close);
    if (sound) sound.addEventListener('click', function () { setMuted(!video.muted); });
    video.addEventListener('ended', close);
    video.addEventListener('error', close);
    doc.addEventListener('keydown', function (e) { if (e.key === 'Escape') close(); });
    // 「세계관 영상 다시 보기」 버튼: 누르면 언제든 다시 연다 (2026-12-04 원장 지시)
    Array.prototype.forEach.call(replays, function (b) { b.addEventListener('click', function (e) { e.preventDefault(); open(true); }); });
    // 파일이 있을 때만 다시 보기 버튼을 보이고, 처음 방문이면 연다(아직 영상이 없으면 홈이 그대로)
    win.fetch(src + (still ? '.jpg' : '.mp4'), { method: 'HEAD' })
      .then(function (r) {
        if (!r.ok) return;
        Array.prototype.forEach.call(replays, function (b) { b.hidden = false; });
        if (auto) open(false);
      })
      .catch(function () { /* 없음 */ });
    return { open: open, close: close, src: src };
  }

  var api = { KEY: KEY, pickSrc: pickSrc, soundLabel: soundLabel, shouldShow: shouldShow, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : null);
