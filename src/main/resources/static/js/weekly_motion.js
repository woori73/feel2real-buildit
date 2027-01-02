// 주간지 인강의 모션그래픽: 목소리 한 마디마다 장면 하나. 시각은 목소리 시계로만 움직여 멈춤·되감기·배속이 그대로 맞는다.
(function (root) {
  const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");

  /** 문장 표시: *답의 근거* {살펴볼 말} [묶어 둘 말] <틀린 말|고친 말>. */
  function marks(text, raw) {
    return (raw ? text : esc(text))
      .replace(/&lt;([^|&]+)\|([^&]+)&gt;/g, '<span class="sw"><s>$1</s><b>$2</b></span>')
      .replace(/\*([^*]+)\*/g, '<u class="y">$1</u>')
      .replace(/\{([^}]+)\}/g, '<u class="o">$1</u>')
      .replace(/\[/g, '<span class="gp">[').replace(/\]/g, "]</span>");
  }

  /** 포물선 y=a(x-p)²+q: 「a p q 왼쪽끝 오른쪽끝 // 범위 0 3 // 직선 2 1 [0 3] // x축 // 상자 2 4 // 점 1 4 이름 // !점 3 8 이름」. 「범위」 밖은 흐리게 그리고, 직선 뒤에 두 수를 더 적으면 그 사이만 그린다. */
  function parabola(body) {
    const [head, ...rest] = body.split(" // "), [a, p, q, left, right] = head.trim().split(" ").map(Number);
    const c = { a, p, q, left, right, dots: [], lines: [] };
    for (const part of rest) {
      const hot = part[0] === "!", [kind, x, y, ...name] = part.slice(hot ? 1 : 0).trim().split(" ");
      if (kind === "점") c.dots.push({ hot, x: Number(x), y: Number(y), label: name.join(" ") });
      else if (kind === "범위") c.range = [Number(x), Number(y)];
      else if (kind === "직선") c.lines.push([Number(x), Number(y), Number(name[0] || left), Number(name[1] || right)]);
      else if (kind === "상자") c.box = [Number(x), Number(y)];
      else if (kind === "x축") c.axis = true;
    }
    return c;
  }

  function parabolaSvg(c) {
    const f = (x) => c.a * (x - c.p) ** 2 + c.q, ends = [c.left, c.right];
    const ys = [f(c.left), f(c.right), ...(c.p > c.left && c.p < c.right ? [c.q] : []), ...c.dots.map((d) => d.y), ...(c.axis ? [0] : []), ...c.lines.flatMap(([m, n, from, to]) => [m * from + n, m * to + n])];
    const lo = Math.min(...ys), hi = Math.max(...ys);
    const X = (x) => (20 + (x - c.left) / (c.right - c.left) * 260).toFixed(1), Y = (y) => (176 - (y - lo) / (hi - lo) * 142).toFixed(1);
    const path = (from, to) => `M${Array.from({ length: 41 }, (_, i) => from + (to - from) * i / 40).map((x) => `${X(x)} ${Y(f(x))}`).join("L")}`;
    const off = (d) => d.y - f(d.x), top = (d) => (Math.abs(off(d)) > 0.1 ? off(d) > 0 : (c.a > 0) !== (d.x === c.p));
    return `<div class="cd gr cv"><svg viewBox="0 0 300 236">${c.axis ? `<path class="ax" d="M8 ${Y(0)}H292"/><text x="290" y="${Number(Y(0)) + 18}" text-anchor="end">x축</text>` : ""}`
      + (c.range ? `<path class="dim" d="${path(c.left, c.right)}"/>${c.range.filter((x) => x !== c.right).map((x) => `<path class="ax" stroke-dasharray="4 4" d="M${X(x)} 20V206"/><text x="${X(x)}" y="226" text-anchor="middle">${String(x).replace("-", "−")}</text>`).join("")}` : "")
      + (c.box ? `<path class="bx" d="M${X(c.box[0])} ${Y(0)}V${Y(f(c.box[0]))}H${X(c.box[1])}V${Y(0)}Z"/>` : "")
      + `<path class="ln" pathLength="1" d="${path(...(c.range || ends))}"/>`
      + c.lines.map(([m, n, from, to]) => `<path class="ln two" pathLength="1" d="M${[from, to].map((x) => `${X(x)} ${Y(m * x + n)}`).join("L")}"/>`).join("")
      + c.dots.map((d) => {
        const at = Number(X(d.x)), side = at < 50 ? "start" : at > 250 ? "end" : "middle";
        return `<g class="pt${d.hot ? " hot" : ""}"><circle cx="${X(d.x)}" cy="${Y(d.y)}" r="${d.hot ? 7 : 5}"/><text x="${side === "start" ? at - 8 : side === "end" ? at + 8 : at}" y="${(Number(Y(d.y)) + (top(d) ? -14 : 28)).toFixed(1)}" text-anchor="${side}">${esc(d.label)}</text></g>`;
      }).join("") + "</svg></div>";
  }

  /** 장면 한 줄 → {title, type, raw, cards}. h가 붙으면 우리가 만든 수식 html이다. 형식은 docs/codi/WEEKLY_QR.md. */
  function scene(line) {
    const m = /^(?:(.+?) :: )?(h?)([sefvxokrtbplwgq]): ?(.*)$/.exec(line || "");
    if (!m) return null;
    const [, title, h, type, body] = m, sc = { title, type, raw: Boolean(h) };
    const pair = (part) => part.split(" | ").map((t) => t.replace(/ \|$/, "").trim());
    if (type === "s" || type === "e") sc.cards = body.split(" ;; ").map((t) => ({ text: t }));
    else if (type === "t") sc.cards = pair(body).map((row) => ({ row: row.split(" ") }));
    else if (type === "q") sc.cards = [parabola(body)];
    else sc.cards = body.split(" // ").map((part) => {
      if (type === "f") return { text: part };
      if (type === "x" && part.startsWith("> ")) return { note: part.slice(2) };
      if (type === "x" || type === "k") return { ok: part[0] !== "x", check: part[0] === "c", text: part.slice(2) };
      if (type === "g") {
        const hot = part[0] === "!", [label, x, y] = part.slice(hot ? 1 : 0).split(" ");
        return { hot, label, x: Number(x), y: Number(y) };
      }
      const [head, text = "", shown] = pair(part), hot = head[0] === "*";
      if (type === "b") return { hot, head: hot ? head.slice(1) : head, value: Number(text), shown };
      if (type === "p" || type === "w") return { head, value: Number(text) };
      if (type === "l") return { sky: head[0] === "~", head: head.replace("~", ""),
        lines: text.split(" ").filter(Boolean).map((t) => ({ at: parseInt(t, 10), hot: t.endsWith("!") })) };
      const sign = type === "v" && /^([ox]) (.+)$/.exec(head);
      return sign ? { ok: sign[1] === "o", head: sign[2], text } : { head, text };
    });
    return sc;
  }

  /** 장면마다 [시작, 길이]. 마지막 장면은 끝까지 남는다. */
  function beats(times) {
    return times.map((t, i) => [t, i + 1 < times.length ? times[i + 1] - t : 5]);
  }

  /** 순서 카드가 알파벳 자리에서 정답 자리로 갈 때 처음에 비켜 있을 칸 수. */
  function shifts(heads) {
    const sorted = [...heads].sort();
    return heads.map((h, i) => sorted.indexOf(h) - i);
  }

  /** 마루와 골이 이어지는 물결. 폭 400에 한 물결이 100이다. */
  function wave(amp) {
    let d = "M0 30";
    for (let x = 4; x <= 500; x += 4) d += `L${x} ${(30 - amp * Math.sin(x * Math.PI / 50)).toFixed(1)}`;
    return d;
  }

  function html(sc) {
    const mk = (t) => marks(t, sc.raw), txt = (t) => (sc.raw ? t : esc(t));
    const sign = (c) => (c.ok === undefined ? "" : `<i class="sign ${c.ok ? "ok" : "no"}">${c.check ? "✔" : c.ok ? "O" : "X"}</i>`);
    const each = (f, join) => sc.cards.map(f).join(join || "");
    const top = (key) => Math.max(...sc.cards.map((c) => Math.abs(c[key]))) || 1;
    switch (sc.type) {
      case "s": return each((c) => `<div class="cd en">${/^\([ABC]\) /.test(c.text) ? `<i class="ab">${c.text[1]}</i><span>${mk(c.text.slice(4))}</span>` : `<span>${mk(c.text)}</span>`}</div>`);
      case "e": return each((c, i) => `<div class="cd eq${i < sc.cards.length - 1 ? " pv" : ""}">${mk(c.text)}</div>`);
      case "f": return each((c) => `<div class="cd st">${mk(c.text)}</div>`, '<div class="ar">▼</div>');
      case "o": return each((c) => `<div class="cd od"><i class="ab">${esc(c.head)}</i><span>${esc(c.text)}</span></div>`);
      case "x": return each((c) => (c.note ? `<div class="cd nt">${txt(c.note)}</div>` : `<div class="cd ch${c.ok ? "" : " bad"}"><span>${txt(c.text)}</span>${sign(c)}</div>`));
      case "k": return `<div class="ks">${each((c) => `<div class="cd kc${c.ok ? "" : " bad"}">${esc(c.text)}${sign(c)}</div>`)}</div>`;
      case "r": return each((c) => `<div class="cd rw"><b>${txt(c.head)}</b><span>${mk(c.text)}</span></div>`);
      case "t": return `<div class="cd tb"><table>${sc.cards.slice(1).map((c, i) => `<tr>${[i ? "" : sc.cards[0].row[0]].concat(c.row).map((v) => `<td>${v === "." ? "" : esc(v)}</td>`).join("")}</tr>`).join("")}</table></div>`;
      case "b": return `<div class="cd bars">${each((c) => `<div class="${c.hot ? "hot" : ""}"><p><em>${esc(c.shown || String(c.value))}</em><i style="height:${Math.round(Math.abs(c.value) / top("value") * 100)}%"></i></p><b>${esc(c.head)}</b></div>`)}</div>`;
      case "p": return each((c) => `<div class="cd dots ${/중성자|전자/.test(c.head) ? "blue" : /헬륨/.test(c.head) ? "gold" : ""}"><b>${esc(c.head)} ${c.value}개</b><p>${"<i></i>".repeat(c.value)}</p></div>`);
      case "w": return each((c) => `<div class="cd wv"><b>${esc(c.head)}</b><svg viewBox="0 0 400 60" preserveAspectRatio="none"><path class="mid" d="M0 30H400"/><path class="go" d="${wave(c.value * 6)}"/></svg></div>`);
      case "l": return each((c) => `<div class="cd sp"><b>${esc(c.head)}</b><p class="${c.sky ? "sky" : ""}">${c.lines.map((l) => `<i class="${l.hot ? "hot" : ""}" style="left:${l.at}%"></i>`).join("")}</p></div>`);
      case "q": return parabolaSvg(sc.cards[0]);
      case "g": {
        const xs = sc.cards.map((c) => c.x), ys = sc.cards.map((c) => c.y), lo = Math.min(...ys), x0 = Math.min(...xs);
        const X = (v) => 30 + (v - x0) / (Math.max(...xs) - x0) * 240, Y = (v) => 120 - (v - lo) / (Math.max(...ys) - lo) * 80;
        return `<div class="cd gr"><svg viewBox="0 0 300 176"><path class="ax" d="M14 10V150H292"/><text x="20" y="18">만족도</text><text x="284" y="170" text-anchor="end">소득</text><path class="ln" pathLength="1" d="M${sc.cards.map((c) => `${X(c.x).toFixed(1)} ${Y(c.y).toFixed(1)}`).join("L")}"/>${each((c) => `<g class="pt${c.hot ? " hot" : ""}"><circle cx="${X(c.x).toFixed(1)}" cy="${Y(c.y).toFixed(1)}" r="${c.hot ? 7 : 5}"/><text x="${X(c.x).toFixed(1)}" y="${(Y(c.y) + (c.y > (lo + Math.max(...ys)) / 2 ? -13 : 22)).toFixed(1)}" text-anchor="middle">${esc(c.label)}</text></g>`)}</svg></div>`;
      }
      default: return `<div class="vs n${sc.cards.length}">${each((c) => `<div class="cd vc"><b>${txt(c.head)}</b><span>${mk(c.text)}</span>${sign(c)}</div>`)}</div>`;
    }
  }

  function mount(el) {
    const doc = el.ownerDocument, still = root.matchMedia && root.matchMedia("(prefers-reduced-motion:reduce)").matches;
    let slides = [];
    const OUT = "cubic-bezier(.16,1,.3,1)", BACK = "cubic-bezier(.34,1.5,.64,1)", IO = "cubic-bezier(.65,0,.35,1)";

    function build(item, i, [at, len]) {
      const sc = scene(item.show), box = doc.createElement("div"), anims = [];
      box.className = `sl ${item.kind || ""} ${i === 0 || item.kind === "ans" ? "dark" : ""}`;
      box.innerHTML = `<div class="hd">${sc && sc.title ? sc.title : item.html}</div><div class="cam">${sc ? html(sc) : ""}</div>`;
      el.append(box);
      box.querySelectorAll(".eq").forEach((c) => {
        const wide = c.scrollWidth / c.clientWidth;
        if (wide > 1) c.style.fontSize = `${parseFloat(root.getComputedStyle(c).fontSize) / wide * 0.97}px`;
      });
      const add = (node, frames, from, dur, easing) => {
        const a = node.animate(frames, { delay: from * 1000, duration: dur * 1000, easing: easing || OUT, fill: "both" });
        a.pause();
        anims.push(a);
      };
      const $$ = (s) => [...box.querySelectorAll(s)], side = i % 2 ? 1 : -1;
      add(box.querySelector(".hd"), [{ opacity: 0, transform: "translateY(-24px)" }, { opacity: 1, transform: "none" }], 0, 0.5);
      add(box.querySelector(".cam"), [
        { transform: `translateZ(-420px) rotateX(${i % 3 === 1 ? 42 : 14}deg) rotateY(${side * 34}deg)` },
        { transform: `rotateX(5deg) rotateY(${side * 9}deg)` }], 0, 1, OUT);
      if (len > 1.4) add(box.querySelector(".cam"), [{ transform: `rotateX(5deg) rotateY(${side * 9}deg)` }, { transform: `rotateX(1deg) rotateY(${side * -5}deg)` }], 1, len, "linear");
      const cards = $$(".cd"), gap = Math.min(0.9, len * (sc && sc.type === "f" ? 0.24 : 0.14));
      cards.forEach((c, n) => add(c, [{ opacity: 0, transform: "perspective(700px) translateY(60px) rotateX(-70deg)" }, { opacity: c.classList.contains("bad") ? 0.75 : 1, transform: "none" }], 0.1 + n * gap, 0.65, BACK));
      $$(".ar").forEach((c, n) => add(c, [{ opacity: 0, transform: "scale(.2)" }, { opacity: 1, transform: "none" }], 0.1 + (n + 0.6) * gap, 0.4, BACK));
      $$(".sign").forEach((c) => add(c, [{ opacity: 0, transform: "scale(3.2) rotate(-30deg)" }, { opacity: 1, transform: "rotate(-8deg)" }], Math.min(1.1, len * 0.4), 0.35));
      const lit = $$("u,.gp"), room = Math.max(0.3, len * 0.6 - 0.7);
      lit.forEach((u, n) => add(u, u.tagName === "U" ? [{ backgroundSize: "0% 100%" }, { backgroundSize: "100% 100%" }] : [{ opacity: 1 }, { opacity: 0.42 }], 0.7 + room * n / lit.length, 0.5));
      $$(".sw").forEach((w) => {
        const cut = Math.min(1, len * 0.25), flip = Math.min(2, len * 0.5);
        add(w.querySelector("s"), [{ backgroundSize: "0% 3px" }, { backgroundSize: "100% 3px" }], cut, 0.35);
        add(w.querySelector("s"), [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "translateY(-110%) rotateX(80deg)" }], flip, 0.4, IO);
        add(w.querySelector("b"), [{ opacity: 0, transform: "translateY(110%) rotateX(-80deg)" }, { opacity: 1, transform: "none" }], flip + 0.15, 0.55, BACK);
      });
      const spread = (nodes, frames, from, room, dur, easing) => nodes.forEach((c, n) => add(c, frames, from + room * n / nodes.length, dur, easing));
      const span = Math.max(0.5, len * 0.5 - 0.3);
      spread($$(".bars i"), [{ transform: "scaleY(0)" }, { transform: "none" }], 0.5, span * 0.5, 0.8);
      spread($$(".bars em"), [{ opacity: 0 }, { opacity: 1 }], 0.9, span * 0.5, 0.4);
      spread($$(".dots i"), [{ opacity: 0, transform: "scale(0) translateY(-60px)" }, { opacity: 1, transform: "none" }], 0.4, span, 0.45, BACK);
      spread($$(".sp i"), [{ opacity: 0, transform: "scaleY(0)" }, { opacity: 1, transform: "none" }], 0.4, span * 0.5, 0.35);
      spread($$(".sp i.hot"), [{ boxShadow: "0 0 0 0 #ffd54a00" }, { boxShadow: "0 0 0 4px #ffd54a" }], 0.6 + span * 0.5, span * 0.5, 0.35);
      spread($$(".tb td").filter((c) => c.textContent), [{ opacity: 0, transform: "translateY(-14px)" }, { opacity: 1, transform: "none" }], 0.4, Math.max(1, len * 0.7), 0.35, BACK);
      $$(".wv .go").forEach((c) => add(c, [{ transform: "none" }, { transform: "translateX(-100px)" }], 0, Math.max(2, len + 2), "linear"));
      $$(".gr .ln").forEach((c) => add(c, [{ strokeDashoffset: 1 }, { strokeDashoffset: 0 }], 0.5, span, "linear"));
      spread($$(".pt"), [{ opacity: 0 }, { opacity: 1 }], 0.5, span, 0.3);
      if (sc && sc.type === "o") {
        const from = shifts(sc.cards.map((c) => c.head));
        $$(".od").forEach((c, n) => add(c, [{ transform: `translateY(calc(${from[n] * 100}% + ${from[n] * 10}px))` },
          { transform: `translateY(calc(${from[n] * 50}% + ${from[n] * 5}px)) scale(${from[n] ? 1.04 + n * 0.03 : 1})`, offset: 0.5 }, { transform: "none" }], Math.min(1.5, len * 0.35), 0.9, IO));
      }
      return { box, anims, at, len };
    }

    return {
      load(items) {
        el.querySelectorAll(".sl").forEach((n) => n.remove());
        const plan = beats(items.map((it) => it.at));
        slides = items.map((it, i) => build(it, i, plan[i]));
      },
      seek(now) {
        let cur = -1;
        slides.forEach((s, i) => { if (s.at <= now + 0.05) cur = i; });
        slides.forEach((s, i) => {
          const leaving = i === cur - 1 && now - slides[cur].at < 0.45 && !still;
          s.box.hidden = i !== cur && !leaving;
          if (s.box.hidden) return;
          const t = still ? s.len + 9 : Math.max(0, now - s.at);
          s.anims.forEach((a) => { a.currentTime = t * 1000; });
          const out = leaving ? (now - slides[cur].at) / 0.45 : 0;
          s.box.style.transform = out ? `translateY(${-46 * out}%) translateZ(${-500 * out}px) rotateX(${48 * out}deg)` : "";
          s.box.style.opacity = String(1 - out);
        });
        el.classList.toggle("lit", cur >= 0 && !slides[cur].box.classList.contains("dark"));
      },
    };
  }

  if (typeof module !== "undefined") module.exports = { marks, scene, beats, shifts, wave, html };
  else root.WeeklyMotion = { mount };
})(typeof window === "undefined" ? globalThis : window);
