// 철마다 바뀌는 화면 꾸밈(원장 지시 2026-12-24: 클로드 듀엣 화면이 바뀌면 코디도 같은 분위기로).
// 꾸밈은 이 파일과 codi_season.css 두 곳에만 있다. 새 꾸밈은 SEASONS에 한 줄 더한다. 그림은 직접 그린 것이다.
(function () {
  'use strict';
  /** 월-일 기간. 해를 넘어가도 된다. */
  const SEASONS = [{ name: 'winter', from: '12-01', to: '02-28' }];
  const LEDGES = '#scAskForm, #taForm, #codiWorkForm, #cmhForm, #ns-chat-form'; // 대화 입력칸
  const SNOWMAN = '<svg class="season-snowman" style="fill:none;stroke:none" viewBox="0 0 64 64"><g fill="none" stroke="#5b4a3f" stroke-width="2.4" stroke-linecap="round"><path d="M17 41 6 33M9 35l-4 2M47 41l11-8M55 35l4 2"/></g>'
    + '<circle cx="32" cy="48" r="16" fill="#fff" stroke="#d5dfeb"/><circle cx="32" cy="23" r="12" fill="#fff" stroke="#d5dfeb"/>'
    + '<circle cx="28" cy="21" r="1.7" fill="#22303f"/><circle cx="37" cy="21" r="1.7" fill="#22303f"/><path d="m32 24 9 2-9 2z" fill="#f08a3c"/>'
    + '<path d="M21 32q11 6 22 0v5q-11 6-22 0zM36 36l7-1 2 14-7 1z" fill="#2b9d8a"/></svg>';
  const DRIFT = '<svg class="season-drift" style="fill:none;stroke:none" viewBox="0 0 400 30" preserveAspectRatio="none"><path d="M0 30V15Q30 4 80 9T180 6t90 5 70-5 60 10v14z" fill="#fff"/><path d="M0 30V22q60-9 130-3t140-2 130 4v9z" fill="#e3ecf7"/></svg>';

  /** 오늘의 꾸밈 이름. 없으면 null. */
  function seasonOn(date) {
    const day = String(date.getMonth() + 1).padStart(2, '0') + '-' + String(date.getDate()).padStart(2, '0');
    const now = SEASONS.find(s => s.from <= s.to ? day >= s.from && day <= s.to : day >= s.from || day <= s.to);
    return now ? now.name : null;
  }
  /** 눈송이를 dt초만큼 내린다. 바닥에 닿으면 위에서 다시 시작한다. */
  function fall(flake, dt, width, height) {
    const y = flake.y + flake.speed * dt;
    return Object.assign({}, flake, { y: y > height ? -4 : y, x: (flake.x + Math.sin(y / 40 + flake.sway) * 8 * dt + width) % width });
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { seasonOn, fall }; return; }

  function snow() {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return; // 움직임을 줄인 기기는 쌓인 눈만
    const canvas = document.createElement('canvas'), pen = canvas.getContext('2d');
    canvas.className = 'season-snow'; canvas.setAttribute('aria-hidden', 'true');
    document.body.append(canvas);
    let flakes = [], last = 0;
    const size = () => {
      canvas.width = window.innerWidth; canvas.height = window.innerHeight;
      flakes = Array.from({ length: Math.min(70, Math.round(canvas.width * canvas.height / 9000)) }, () => ({
        x: Math.random() * canvas.width, y: Math.random() * canvas.height, r: 1 + Math.random() * 1.6, speed: 18 + Math.random() * 30, sway: Math.random() * 6 }));
    };
    const draw = now => {
      requestAnimationFrame(draw); // 화면이 가려지면 브라우저가 멈춘다
      if (now - last < 33) return;
      const dt = Math.min(.1, (now - last) / 1000); last = now;
      pen.clearRect(0, 0, canvas.width, canvas.height);
      pen.fillStyle = 'rgba(120, 140, 165, .5)';
      flakes = flakes.map(f => fall(f, dt, canvas.width, canvas.height));
      for (const f of flakes) { pen.beginPath(); pen.arc(f.x, f.y, f.r, 0, 7); pen.fill(); }
    };
    size(); window.addEventListener('resize', size); requestAnimationFrame(draw);
  }

  document.addEventListener('DOMContentLoaded', () => {
    const season = seasonOn(new Date());
    if (!season) return;
    document.documentElement.dataset.season = season;
    document.querySelectorAll(LEDGES).forEach(form => {
      const top = document.createElement('div');
      top.className = 'season-ledge'; top.setAttribute('aria-hidden', 'true'); top.innerHTML = SNOWMAN + DRIFT;
      form.classList.add('season-seat'); form.prepend(top);
    });
    snow();
  });
})();
