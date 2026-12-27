const test = require('node:test');
const assert = require('node:assert');
const X = require('../../main/resources/static/js/student_mirror.js');
const F = require('../../main/resources/static/vendor/ts-fsrs-6.0.1/fsrs.umd.js');

test('다시 볼 날: 틀리면 곧, 맞으면 더 뒤에', () => {
  // given 같은 날 본 두 유형
  const wrong = [{ on: '2026-12-20', ok: false }], right = [{ on: '2026-12-20', ok: true }];
  // when
  const a = X.dueOn(wrong, F), b = X.dueOn(right, F), c = X.dueOn(right.concat({ on: b, ok: true }), F);
  // then
  assert.strictEqual(a, '2026-12-21');
  assert.ok(b > a);
  const gap = (x, y) => (new Date(y) - new Date(x)) / 86400000;
  assert.ok(gap(b, c) > gap('2026-12-20', b), '맞힐수록 간격이 길어진다');
});

test('오늘 다시 볼 유형만 고른다', () => {
  // given
  const repeats = [{ tag: '관계사', days: [{ on: '2026-12-20', ok: false }] }, { tag: '가주어', days: [{ on: '2026-12-27', ok: false }] }];
  // when
  const due = X.dueNow(repeats, '2026-12-27', F);
  // then
  assert.deepStrictEqual(due.map(r => r.tag), ['관계사']);
  assert.strictEqual(X.dueText(due), '「관계사」 다시 볼 날이야');
});

test('목표까지 남은 점수와 영어 예상 등급', () => {
  // given
  const g = { kind: 'MOCK', targetScore: 90, targetGrade: 1, recent: 84, recentGrade: 2, basis: 3, daysLeft: 17 };
  // when·then
  assert.strictEqual(X.gapText(g), '최근 3번 평균 84점(예상 2등급) · 6점 남음');
  assert.strictEqual(X.targetText(g), '1등급(90점)');
  assert.strictEqual(X.whenText(g), '모의고사 · D-17');
  assert.match(X.gapText({ targetScore: 90, recent: null }), /시험을 풀면/);
  assert.match(X.gapText({ targetScore: 90, recent: 95, basis: 1 }), /목표를 넘었어/);
});

test('추정 점은 마지막 점과 이어지고 추정이 없으면 선도 없다', () => {
  // given
  const points = [{ on: '2026-12-01', score: 70 }, { on: '2026-12-10', score: 80 }];
  // when
  const with_ = X.series(points, { targetScore: 90, forecast: 88, examDate: '2027-01-10' }), without = X.series(points, null);
  // then
  assert.deepStrictEqual(with_.labels, ['12/01', '12/10', '01/10']);
  assert.deepStrictEqual(with_.guess, [null, 80, 88]);
  assert.deepStrictEqual(with_.target, [90, 90, 90]);
  assert.strictEqual(without.guess, null);
  assert.strictEqual(without.target, null);
});

test('비슷한 문제에는 유형 이름만 보낸다', () => {
  // given·when
  const turns = X.practiceTurns({ subject: '영어', tag: '관계대명사 what' }, '고1');
  // then
  assert.strictEqual(turns.length, 1);
  assert.match(turns[0].q, /영어 「관계대명사 what」 \(고1\)/);
});
