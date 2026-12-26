// F2R 코디 15초 영상 카드: 누를 때만 영상을 받아 소리와 함께 틀고, 닫으면 멈춘다.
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
  function wire(card) {
    const box = card.querySelector('dialog'), video = box.querySelector('video');
    card.querySelector('[data-app-ad]').addEventListener('click', () => open(box, video));
    box.querySelector('.app-ad-close').addEventListener('click', () => box.close());
    box.addEventListener('close', () => video.pause());   // 휴대폰 「뒤로」로 닫아도 소리가 멈춘다
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { wire }; return; }
  document.querySelectorAll('.app-ad').forEach(wire);
})();
