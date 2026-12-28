/* F2R 홈 대문 영상(2026-11-25). 대문 섹션(#study-entry)에 data-gate-video가 있을 때만 켠다 — 지금은 꺼 둔 상태.
 * - 영상 칸(hidden)을 열고 data-poster/data-src를 진짜 poster/src로 옮긴다(꺼져 있을 땐 파일 요청 0).
 * - 움직임 줄이기·데이터 절약이면 포스터만 보여 주고 영상은 받지 않는다.
 * - 화면에 보일 때만 재생, 벗어나면 멈춘다(IntersectionObserver). 없으면 포스터만.
 * - 전체 영상(data-gate-promo)은 「소리 켜기」 버튼으로 소리를 켜고 끈다.
 * - data-gate-playlist="promo,codi"면 한 영상이 끝날 때 다음 영상으로 이어서 재생(반복). 같은 폴더·확장자의 파일명만 바꾼다.
 *   '/'로 시작하는 항목(예: /video/shorts/ep01-attend)은 그 경로의 .mp4·.jpg를 쓴다(webm 없음).
 * JS가 꺼져 있으면 영상 칸은 hidden 그대로라 지금 디자인만 보인다. */
(function () {
  'use strict';

  function isEnabled(section) {
    return !!(section && section.hasAttribute && section.hasAttribute('data-gate-video'));
  }

  // 포스터만 보여 줄지: 움직임 줄이기 설정 또는 데이터 절약 모드
  function prefersStill(win) {
    var reduced = !!(win && win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    var conn = win && win.navigator && win.navigator.connection;
    return reduced || !!(conn && conn.saveData);
  }

  // 영상 하나 준비: 포스터는 언제나, 영상 주소는 still이 아닐 때만 넣는다
  function prepareVideo(video, still) {
    var poster = video.getAttribute('data-poster');
    if (poster) video.setAttribute('poster', poster);
    if (still) return false;
    var sources = video.querySelectorAll('source[data-src]');
    for (var i = 0; i < sources.length; i++) sources[i].setAttribute('src', sources[i].getAttribute('data-src'));
    if (typeof video.load === 'function') video.load();
    return true;
  }

  // 소리 버튼: 누를 때마다 muted를 바꾸고 버튼 글자·aria-pressed를 맞춘다
  function toggleSound(video, button) {
    video.muted = !video.muted;
    var on = !video.muted;
    button.setAttribute('aria-pressed', on ? 'true' : 'false');
    button.textContent = on ? '소리 끄기' : '소리 켜기';
    return on;
  }

  function playSafe(video) {
    var p = video.play && video.play();
    if (p && typeof p.catch === 'function') p.catch(function () {});
  }

  // 플레이리스트: 영상이 끝나면 같은 폴더의 다음 파일명으로 바꿔 이어서 재생(반복). 소리 상태는 그대로 유지.
  function playlistOf(video) {
    var raw = video && video.getAttribute && video.getAttribute('data-gate-playlist');
    if (!raw) return null;
    var clips = raw.split(',').map(function (s) { return s.trim(); }).filter(Boolean);
    return clips.length > 1 ? clips : null;
  }
  function swapClip(video, clip) {
    var full = clip.charAt(0) === '/'; // 다른 폴더의 영상(쇼츠): mp4만 있다
    var sources = video.querySelectorAll('source[data-src]');
    for (var i = 0; i < sources.length; i++) {
      var ds = sources[i].getAttribute('data-src');
      if (!ds) continue;
      if (!full) sources[i].setAttribute('src', ds.replace(/[^/]+\.(webm|mp4)$/i, clip + '.$1'));
      else if (/\.mp4$/i.test(ds)) sources[i].setAttribute('src', clip + '.mp4');
      else sources[i].removeAttribute('src'); // 주소 없는 source는 건너뛴다
    }
    var poster = video.getAttribute('data-poster');
    if (full) video.setAttribute('poster', clip + '.jpg');
    else if (poster) video.setAttribute('poster', poster.replace(/[^/]+\.(jpe?g|png)$/i, clip + '.$1'));
    if (typeof video.load === 'function') video.load();
  }
  function enablePlaylist(video) {
    var clips = playlistOf(video);
    if (!clips || typeof video.addEventListener !== 'function') return;
    video.loop = false; // 반복은 플레이리스트가 맡는다
    var idx = 0;
    swapClip(video, clips[0]); // 첫 클립부터 플레이리스트 순서를 따른다
    video.addEventListener('ended', function () {
      idx = (idx + 1) % clips.length;
      swapClip(video, clips[idx]);
      playSafe(video);
    });
  }

  function init(doc, win) {
    var section = doc && doc.getElementById && doc.getElementById('study-entry');
    if (!isEnabled(section)) return [];
    // 접힌 칸 안이면 펼칠 때 한 번만 준비한다(2026-12-28: 첫 화면에서 안 보이는 영상을 받지 않게)
    var fold = section.closest && section.closest('details');
    if (fold && !fold.open) {
      fold.addEventListener('toggle', function () { init(doc, win); }, { once: true });
      return [];
    }
    var still = prefersStill(win);
    // data-gate-video 값으로 켤 범위를 고른다: "promo"=전체 영상만, "card(s)"=4칸 배경만, 빈 값=둘 다.
    var scope = (section.getAttribute && section.getAttribute('data-gate-video')) || '';
    var wantPromo = scope === '' || scope.indexOf('promo') >= 0;
    var wantCards = scope === '' || scope.indexOf('card') >= 0;
    var slots = section.querySelectorAll('[data-gate-promo], [data-gate-media]');
    var videos = [];
    for (var i = 0; i < slots.length; i++) {
      var slot = slots[i];
      var isMedia = slot.hasAttribute && slot.hasAttribute('data-gate-media');
      if (isMedia ? !wantCards : !wantPromo) continue;
      var video = slot.querySelector('video');
      if (!video) continue;
      slot.hidden = false;
      if (slot.hasAttribute('data-gate-media') && slot.parentNode && slot.parentNode.classList) slot.parentNode.classList.add('has-video');
      if (prepareVideo(video, still)) videos.push(video);
    }
    var promo = section.querySelector('[data-gate-promo]');
    var sound = promo && promo.querySelector('[data-gate-sound]');
    var promoVideo = promo && promo.querySelector('video');
    if (sound && promoVideo) {
      if (still) sound.hidden = true;
      else sound.addEventListener('click', function () { toggleSound(promoVideo, sound); });
    }
    if (promoVideo && !still) enablePlaylist(promoVideo);
    if (!videos.length || !win || typeof win.IntersectionObserver !== 'function') return videos;
    var io = new win.IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) playSafe(e.target);
        else if (e.target.pause) e.target.pause();
      });
    }, { threshold: 0.25 });
    videos.forEach(function (v) { io.observe(v); });
    return videos;
  }

  var api = { init: init, isEnabled: isEnabled, prefersStill: prefersStill, prepareVideo: prepareVideo, toggleSound: toggleSound, playlistOf: playlistOf, swapClip: swapClip, enablePlaylist: enablePlaylist };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document !== 'undefined') {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', function () { init(document, window); });
    else init(document, window);
  }
})();
