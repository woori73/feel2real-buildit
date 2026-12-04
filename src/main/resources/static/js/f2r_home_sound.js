/* F2R 홈 영상 소리 (2026-12-04 원장 지시: 「한 번 누르면 계속 소리」).
 * - 브라우저는 방문객이 화면을 한 번도 누르기 전에는 소리 나는 자동 재생을 막는다. 그래서 처음엔 소리 없이 돈다.
 * - 방문객이 홈 어디든 한 번 누르면(세계관 영상 「건너뛰기」 포함) 그때부터 첫 화면 영상·쇼츠·크게 보기가 소리와 함께 나온다.
 * - 소리는 한 번에 한 영상만: 새 영상이 재생되면 그 영상만 소리를 켜고 나머지는 끈다(겹쳐 들리지 않게).
 * - 「소리 끄기」를 누르면 이번 방문 동안 자동으로 다시 켜지 않는다. 「소리 켜기」를 누르면 다시 계속 소리.
 * - 기존 영상별 「소리 켜기/끄기」 버튼(세계관 영상 f2r_home_world.js·home_gate.js·codi_shorts.js·크게 보기)은 그대로 두고 글자만 맞춘다. */
(function (root) {
  'use strict';

  var KEY = 'f2r.homeSound';
  var VIDEO_SEL = '[data-world-intro] video, [data-gate-promo] video, .f2r-short [data-short-video], .codi-viewer video';
  var BUTTON_SEL = '[data-world-sound], [data-gate-sound], [data-short-sound], .codi-viewer-sound';

  /** 저장된 선택(on/off/없음)과 지금 누른 것인지로 소리를 켤지 정한다: 「끄기」를 고른 사람에겐 켜지 않는다 */
  function shouldUnmute(pref, gestured) { return pref === 'on' || (pref !== 'off' && !!gestured); }

  /** 영상 옆 소리 버튼 찾기: 같은 칸(첫 화면 영상·쇼츠 카드·크게 보기) 안의 버튼 */
  function buttonFor(video) {
    var box = video.closest('[data-world-intro], [data-gate-promo], .f2r-short, .codi-viewer');
    return box ? box.querySelector(BUTTON_SEL) : null;
  }

  function syncButton(video) {
    var b = buttonFor(video);
    if (!b) return;
    b.setAttribute('aria-pressed', String(!video.muted));
    b.textContent = video.muted ? '소리 켜기' : '소리 끄기';
  }

  function init(doc) {
    var win = doc.defaultView || {};
    var pref = null, gestured = false;
    try { pref = win.sessionStorage.getItem(KEY); } catch (e) { /* 저장 불가면 이번 화면에서만 */ }
    function save(v) { pref = v; try { win.sessionStorage.setItem(KEY, v); } catch (e) { /* 무시 */ } }
    function videos() { return Array.prototype.slice.call(doc.querySelectorAll(VIDEO_SEL)); }

    // 이 영상만 소리를 켜고 나머지는 끈다
    function soloSound(target) {
      videos().forEach(function (v) {
        var on = v === target;
        if (v.muted === !on) return;
        v.muted = !on;
        syncButton(v);
      });
    }
    // 지금 재생 중인 영상 중 하나(크게 보기 우선)에 소리를 켠다
    function applyToPlaying() {
      var playing = videos().filter(function (v) { return !v.paused; });
      // 화면을 덮는 영상(세계관 영상·크게 보기)이 떠 있으면 그 영상이 먼저
      var viewer = playing.filter(function (v) { return v.closest('[data-world-intro], .codi-viewer'); })[0];
      var target = viewer || playing[0];
      if (target) soloSound(target);
    }

    function onGesture(e) {
      if (gestured) return;
      // 소리 버튼을 처음 누른 경우는 그 버튼이 알아서 켠다(여기서 먼저 켜면 버튼이 다시 꺼 버림)
      if (e && e.target && e.target.closest && e.target.closest(BUTTON_SEL)) { gestured = true; return; }
      gestured = true;
      if (!shouldUnmute(pref, true)) return;
      save('on');
      applyToPlaying();
    }
    ['click', 'touchend', 'keydown'].forEach(function (t) { doc.addEventListener(t, onGesture, true); });

    // 새 영상이 재생되면: 계속 소리 상태면 그 영상만 소리
    doc.addEventListener('play', function (e) {
      var v = e.target;
      if (!v || !v.matches || !v.matches(VIDEO_SEL)) return;
      if (gestured && shouldUnmute(pref, false)) soloSound(v);
    }, true);

    // 소리 나던 영상이 멈추면(세계관 영상 닫힘·다른 편으로 넘어감) 재생 중인 다른 영상이 소리를 이어받는다
    doc.addEventListener('pause', function (e) {
      var v = e.target;
      if (!v || !v.matches || !v.matches(VIDEO_SEL) || v.muted) return;
      if (gestured && shouldUnmute(pref, false)) setTimeout(applyToPlaying, 0);
    }, true);

    // 방문객이 소리 버튼을 직접 누르면 그 결과를 기억한다(버튼 자체 동작이 끝난 뒤 읽음)
    doc.addEventListener('click', function (e) {
      var b = e.target && e.target.closest && e.target.closest(BUTTON_SEL);
      if (!b) return;
      setTimeout(function () {
        var on = b.getAttribute('aria-pressed') === 'true';
        save(on ? 'on' : 'off');
        if (on) {
          var box = b.closest('[data-world-intro], [data-gate-promo], .f2r-short, .codi-viewer');
          var v = box && box.querySelector('video');
          if (v) soloSound(v);
        }
      }, 0);
    });
    return { soloSound: soloSound, applyToPlaying: applyToPlaying };
  }

  var api = { KEY: KEY, shouldUnmute: shouldUnmute, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : null);
