const { test } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");
const { marks, scene, beats, shifts, wave, html } = require("../../main/resources/static/js/weekly_motion.js");
const issues = ["1-1", "1-2", "1-3", "1-4", "1-5", "1-6"].map((code) => JSON.parse(fs.readFileSync(path.join(__dirname, `../../main/resources/weekly/${code}.json`), "utf8")));

test("문장 표시는 근거·살펴볼 말·묶음·고친 말로 바뀐다", () => {
  // given
  const text = "*Keeping* it [in <b>] {so} <require|requires> more";
  // when
  const out = marks(text);
  // then
  assert.match(out, /<u class="y">Keeping<\/u>/);
  assert.match(out, /<span class="gp">\[in &lt;b&gt;\]<\/span>/);
  assert.match(out, /<u class="o">so<\/u>/);
  assert.match(out, /<span class="sw"><s>require<\/s><b>requires<\/b><\/span>/);
});

test("장면 줄은 종류와 카드로 나뉜다", () => {
  // given & when & then
  assert.deepEqual(scene("s: A ;; B"), { title: undefined, type: "s", raw: false, cards: [{ text: "A" }, { text: "B" }] });
  assert.deepEqual(scene("v: x 벽 | 막는다 // o 출발점 | 움직인다").cards[0], { ok: false, head: "벽", text: "막는다" });
  assert.deepEqual(scene("x: o ② 답").cards, [{ ok: true, check: false, text: "② 답" }]);
  assert.equal(scene(undefined), null);
});

test("장면 길이는 다음 장면 시작까지다", () => {
  // given & when & then
  assert.deepEqual(beats([0.5, 4, 9]), [[0.5, 3.5], [4, 5], [9, 5]]);
});

test("순서 카드는 가나다 자리에서 출발한다", () => {
  // given: 정답이 (B)-(C)-(A)
  // when & then: B는 한 칸 아래, C도 한 칸 아래, A는 두 칸 위에서 출발
  assert.deepEqual(shifts(["B", "C", "A"]), [1, 1, -2]);
});

test("제목과 수식 표시가 앞에 붙을 수 있다", () => {
  // given & when
  const sc = scene("정답 :: he: <i>x</i> ;; *7*");
  // then
  assert.equal(sc.title, "정답");
  assert.equal(html(sc), '<div class="cd eq pv"><i>x</i></div><div class="cd eq"><u class="y">7</u></div>');
});

test("막대·선·꺾은선은 수치를 그대로 읽는다", () => {
  // given & when & then
  assert.deepEqual(scene("b: 가 | 5 | 5톤 // *나 | 3 | 3톤").cards[1], { hot: true, head: "나", value: 3, shown: "3톤" });
  assert.match(html(scene("b: 가 | 10 | 10 // 나 | 5 | 5")), /height:100%.*height:50%/);
  assert.deepEqual(scene("l: ~별빛 | 20 35!").cards[0], { sky: true, head: "별빛", lines: [{ at: 20, hot: false }, { at: 35, hot: true }] });
  assert.deepEqual(scene("g: 1980 2 4.1 // !2000 18 6.7").cards[1], { hot: true, label: "2000", x: 18, y: 6.7 });
  assert.equal(html(scene("p: 양성자 | 3")).split("<i></i>").length - 1, 3);
});

test("포물선은 식과 범위, 직선, 점을 읽어 그린다", () => {
  // given: y = (x - 1)² + 4, 0 ≤ x ≤ 3
  const sc = scene("q: 1 1 4 -1 4 // 범위 0 3 // 직선 2 1 // x축 // 상자 0 2 // 점 0 5 5 // !점 1 4 4");
  // when
  const c = sc.cards[0], out = html(sc);
  // then
  assert.deepEqual([c.a, c.p, c.q, c.range, c.axis, c.box], [1, 1, 4, [0, 3], true, [0, 2]]);
  assert.deepEqual(c.lines, [[2, 1, -1, 4]]);
  assert.deepEqual(c.dots, [{ hot: false, x: 0, y: 5, label: "5" }, { hot: true, x: 1, y: 4, label: "4" }]);
  assert.match(out, /class="dim"/);
  assert.match(out, /class="ln two"/);
  assert.match(out, /class="bx"/);
  assert.equal(out.split("stroke-dasharray").length - 1, 2);
});

test("마루와 골이 반대인 두 물결은 더하면 평평하다", () => {
  // given
  const ys = (d) => d.split("L").slice(1).map((p) => 30 - Number(p.split(" ")[1]));
  // when
  const a = ys(wave(18)), b = ys(wave(-18));
  // then
  a.forEach((y, i) => assert.ok(Math.abs(y + b[i]) < 0.11));
});

test("모든 과목 인강의 모든 마디에 장면이 있다", () => {
  // given
  const lines = issues.flatMap((issue) => Object.values(issue.pages)).flatMap((p) => p.items.flatMap((q) => q.lecture));
  // when
  const out = lines.map((l) => scene(l.show) && html(scene(l.show)));
  // then
  assert.equal(lines.length, 752 + 522 + 531 + 544 + 548 + 543);
  out.forEach((h, i) => assert.ok(h && !/undefined|NaN|[*{}|$\\]/.test(h), lines[i].show));
});
