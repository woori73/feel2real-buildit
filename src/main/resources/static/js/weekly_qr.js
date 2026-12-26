// 주간지 QR 화면의 인강: 목소리 시각에 맞춰 모션그래픽 장면(weekly_motion.js)과 풀이 순서의 줄을 함께 옮긴다.
(function (root) {
  /** 지금 시각까지 나온 마지막 줄 번호(아직 없으면 -1). */
  function lineAt(times, now) {
    let last = -1;
    for (let i = 0; i < times.length && times[i] <= now + 0.05; i++) last = i;
    return last;
  }
  const SLOWEST = 0.7, FASTEST = 1.5;
  /** 0.1배씩 느리게(-1)·빠르게(1). 0.7배보다 느리거나 1.5배보다 빠르게는 가지 않는다. */
  function stepSpeed(now, by) {
    return Math.min(FASTEST, Math.max(SLOWEST, Math.round(now * 10 + by) / 10));
  }

  function start(doc) {
    const $ = (id) => doc.getElementById(id);
    const voice = $("voice"), steps = $("steps"), seek = $("seek"), msg = $("msg"), startBtn = $("start"), play = $("play");
    const tabs = [...doc.querySelectorAll(".tabs button")], lists = [...steps.querySelectorAll("ol")], sols = [...doc.querySelectorAll(".sol .one")];
    const stage = root.WeeklyMotion.mount($("stage"));
    let q = 0, items = [], times = [], shown = -1, speed = 1, dragging = false;

    function draw(now) {
      const last = lineAt(times, now);
      stage.seek(now);
      if (last === shown) return;
      items.forEach((li, i) => li.classList.toggle("now", i === last));
      shown = last;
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
      stage.load(items.map((li, i) => ({ at: times[i], show: li.dataset.show, kind: ["key", "ans"].find((k) => li.classList.contains(k)), html: li.firstElementChild.innerHTML })));
      draw(0);
      stage.seek(times[0] + 2);
    }
    function go() {
      startBtn.hidden = true;
      voice.play().catch((e) => {
        if (e.name !== "AbortError") msg.textContent = "소리를 불러오지 못했습니다. 인터넷 연결을 확인하고 다시 눌러 주세요.";
      });
    }
    function jump(t) {
      voice.currentTime = Math.max(0, t);
      draw(voice.currentTime);
    }
    function tick() {
      if (voice.paused) return;
      draw(voice.currentTime);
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
    function setSpeed(to) {
      speed = to;
      voice.playbackRate = speed;
      $("speed").textContent = `${speed}배`;
      $("slower").disabled = speed <= SLOWEST;
      $("faster").disabled = speed >= FASTEST;
    }
    $("slower").addEventListener("click", () => setSpeed(stepSpeed(speed, -1)));
    $("faster").addEventListener("click", () => setSpeed(stepSpeed(speed, 1)));
    seek.addEventListener("input", () => { dragging = true; if (voice.duration) draw(seek.value / 1000 * voice.duration); });
    seek.addEventListener("change", () => { dragging = false; if (voice.duration) jump(seek.value / 1000 * voice.duration); });
    steps.addEventListener("click", (e) => { const li = e.target.closest("li"); if (li) jump(Number(li.dataset.at)); });
    pick(Number($("lesson").dataset.first) || 0);
  }

  if (typeof module !== "undefined") module.exports = { lineAt, stepSpeed };
  else start(root.document);
})(typeof window === "undefined" ? globalThis : window);
