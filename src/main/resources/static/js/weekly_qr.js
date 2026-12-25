// 주간지 QR 화면의 칠판 인강: 목소리 시각에 맞춰 칠판 줄을 하나씩 보인다.
(function (root) {
  /** 지금 시각까지 써진 마지막 줄 번호(아직 없으면 -1). */
  function lineAt(times, now) {
    let last = -1;
    for (let i = 0; i < times.length && times[i] <= now + 0.05; i++) last = i;
    return last;
  }
  const SPEEDS = [1, 1.25, 1.5, 0.8];
  function nextSpeed(now) {
    return SPEEDS[(SPEEDS.indexOf(now) + 1) % SPEEDS.length];
  }

  function start(doc) {
    const $ = (id) => doc.getElementById(id);
    const voice = $("voice"), board = $("board"), seek = $("seek"), msg = $("msg"), startBtn = $("start"), play = $("play");
    const tabs = [...doc.querySelectorAll(".tabs button")], lists = [...board.querySelectorAll("ol")], sols = [...doc.querySelectorAll(".sol .one")];
    let q = 0, items = [], times = [], shown = -1, speed = 1, dragging = false;

    function draw(now, animate) {
      const last = lineAt(times, now);
      if (last === shown) return;
      items.forEach((li, i) => {
        li.classList.toggle("on", i <= last);
        li.classList.toggle("new", animate && i === last && last === shown + 1);
      });
      shown = last;
      if (last >= 0) board.scrollTop = Math.max(0, items[last].offsetTop + items[last].offsetHeight - board.clientHeight + 24);
    }
    function pick(n) {
      voice.pause();
      q = n;
      tabs.forEach((b, i) => b.setAttribute("aria-pressed", String(i === n)));
      lists.forEach((ol, i) => { ol.hidden = i !== n; });
      sols.forEach((d, i) => { d.hidden = i !== n; });
      startBtn.hidden = false;
      items = [...lists[n].querySelectorAll("li")];
      times = items.map((li) => Number(li.dataset.at));
      shown = -2;
      voice.src = lists[n].dataset.src;
      voice.playbackRate = speed;
      seek.value = 0;
      msg.textContent = "";
      draw(0, false);
    }
    function go() {
      startBtn.hidden = true;
      voice.play().catch((e) => {
        if (e.name !== "AbortError") msg.textContent = "소리를 불러오지 못했습니다. 인터넷 연결을 확인하고 다시 눌러 주세요.";
      });
    }
    function jump(t) {
      voice.currentTime = Math.max(0, t);
      draw(voice.currentTime, false);
    }
    function tick() {
      if (voice.paused) return;
      draw(voice.currentTime, true);
      if (!dragging && voice.duration) seek.value = Math.round(1000 * voice.currentTime / voice.duration);
      root.requestAnimationFrame(tick);
    }
    voice.addEventListener("play", () => { play.textContent = "멈춤"; msg.textContent = ""; tick(); });
    voice.addEventListener("emptied", () => { play.textContent = "재생"; });
    voice.addEventListener("pause", () => { play.textContent = "재생"; });
    voice.addEventListener("ended", () => {
      seek.value = 1000;
      msg.textContent = q + 1 < lists.length ? `풀이가 끝났습니다. ${tabs[q + 1].textContent}을 누르면 이어집니다.` : "이 쪽의 풀이가 모두 끝났습니다.";
    });
    tabs.forEach((b, i) => b.addEventListener("click", () => { pick(i); }));
    startBtn.addEventListener("click", go);
    play.addEventListener("click", () => (voice.paused ? go() : voice.pause()));
    $("back").addEventListener("click", () => jump(voice.currentTime - 10));
    $("speed").addEventListener("click", (e) => { speed = nextSpeed(speed); voice.playbackRate = speed; e.currentTarget.textContent = `${speed}배`; });
    seek.addEventListener("input", () => { dragging = true; if (voice.duration) draw(seek.value / 1000 * voice.duration, false); });
    seek.addEventListener("change", () => { dragging = false; if (voice.duration) jump(seek.value / 1000 * voice.duration); });
    board.addEventListener("click", (e) => { const li = e.target.closest("li.on"); if (li) jump(Number(li.dataset.at)); });
    pick(Number($("lesson").dataset.first) || 0);
  }

  if (typeof module !== "undefined") module.exports = { lineAt, nextSpeed };
  else start(root.document);
})(typeof window === "undefined" ? globalThis : window);
