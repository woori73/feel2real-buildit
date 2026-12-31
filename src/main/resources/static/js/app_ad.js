// F2R 코디 영상 카드: 작은 칸은 화면에 보이는 동안 소리 없이 저절로 나오고, 누르면 전체 영상을 소리와 함께 튼다.
(function () {
  'use strict';
  /** 영상을 처음 누를 때 주소를 넣고 처음부터 튼다. 자동 재생이 막히면 재생 단추가 보인다. */
  function open(box, video) {
    if (!video.src) video.src = video.dataset.src;
    video.currentTime = 0;
    box.showModal();
    const playing = video.play();
    if (playing && playing.catch) playing.catch(() => {});
  }
  /** 작은 칸: 보이면 이어서 틀고 안 보이면 멈춘다. 세 번 나오면 마지막 장면(문구)에서 쉰다. 저절로 틀 수 없는 휴대폰에서는 그림이 보인다. */
  function mini(video, seen) {
    let left = 3;
    video.addEventListener('ended', () => { left -= 1; if (left > 0) play(); });
    const play = () => { const p = video.play(); if (p && p.catch) p.catch(() => {}); };
    seen(video, visible => {
      if (!visible) { video.pause(); return; }
      if (left <= 0) return;
      if (!video.src) video.src = video.dataset.src;
      play();
    });
  }
  function onScreen(el, run) { new IntersectionObserver(list => run(list[list.length - 1].isIntersecting), { threshold: .5 }).observe(el); }
  function wire(card) {
    const box = card.querySelector('dialog'), video = box.querySelector('video');
    card.querySelector('[data-app-ad]').addEventListener('click', () => open(box, video));
    box.querySelector('.app-ad-close').addEventListener('click', () => box.close());
    box.addEventListener('close', () => video.pause());   // 휴대폰 「뒤로」로 닫아도 소리가 멈춘다
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { wire, mini }; return; }
  document.querySelectorAll('.app-ad').forEach(wire);
  if (!matchMedia('(prefers-reduced-motion: reduce)').matches) document.querySelectorAll('.app-ad-mini').forEach(v => mini(v, onScreen));
})();
