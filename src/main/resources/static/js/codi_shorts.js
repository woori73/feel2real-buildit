// 홈 「코디 사용 설명서」 쇼츠 칸: 화면에 보이는 칸만 대화 장면을 한 줄씩 재생하고 반복한다.
// 영상 칸(data-short-video)은 보일 때만 재생. 움직임 줄이기 설정이면 장면을 한 번에 다 보여 준다.
(function () {
  // 쇼츠 묶음이 여러 개(사용 설명서·원천기술)여도 모든 칸을 같은 규칙으로 돌린다
  var cards = document.querySelectorAll('[data-codi-shorts] .f2r-short');
  if (!cards.length) return;
  var still = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function wait(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  function setupScene(card) {
    var chat = card.querySelector('.f2r-short-chat');
    var lines = Array.prototype.slice.call(card.querySelector('template').content.children);
    var bar = document.createElement('span');
    bar.className = 'f2r-short-progress';
    card.appendChild(bar);
    var state = { visible: false, running: false };

    async function play() {
      if (state.running) return;
      state.running = true;
      while (state.visible) {
        chat.textContent = '';
        for (var i = 0; i < lines.length && state.visible; i++) {
          var line = lines[i];
          if (line.classList.contains('codi') && !still) {
            var dots = document.createElement('p');
            dots.className = 'codi typing';
            dots.innerHTML = '<i></i><i></i><i></i>';
            chat.appendChild(dots);
            await wait(900);
            dots.remove();
          }
          var node = line.cloneNode(true);
          chat.appendChild(node);
          chat.scrollTop = chat.scrollHeight;
          bar.style.width = Math.round(((i + 1) / lines.length) * 100) + '%';
          if (!still) await wait(line.classList.contains('me') ? 1100 : 1500);
        }
        if (still) break;
        await wait(3200);
      }
      state.running = false;
    }

    if (still) { state.visible = true; play(); state.visible = false; }
    return function (visible) {
      state.visible = visible;
      if (visible && !still) play();
    };
  }

  function setupVideo(card) {
    var video = card.querySelector('[data-short-video]');
    var sound = card.querySelector('[data-short-sound]');
    if (sound) {
      sound.addEventListener('click', function () {
        video.muted = !video.muted;
        sound.setAttribute('aria-pressed', String(!video.muted));
        sound.textContent = video.muted ? '소리 켜기' : '소리 끄기';
        if (video.paused) video.play().catch(function () {});
      });
    }
    return function (visible) {
      if (visible && !still) { video.play().catch(function () {}); }
      else { video.pause(); }
    };
  }

  var handlers = new Map();
  cards.forEach(function (card) {
    handlers.set(card, card.hasAttribute('data-scene') ? setupScene(card) : setupVideo(card));
  });

  if (!('IntersectionObserver' in window)) {
    handlers.forEach(function (h) { h(true); });
    return;
  }
  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (e) { handlers.get(e.target)(e.isIntersecting); });
  }, { threshold: 0.55 });
  cards.forEach(function (card) { io.observe(card); });
})();
