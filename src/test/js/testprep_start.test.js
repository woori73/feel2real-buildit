const test = require('node:test');
const assert = require('node:assert/strict');
const S = require('../../main/resources/static/js/testprep_start.js');
const D = require('../../main/resources/static/js/testprep_start_data.js').TP_START;
const block = right => Array.from({ length: 5 }, (_, i) => i < right);

test('given marks for each stage when placing then the first stage with fewer than four right is the start', () => {
  assert.equal(S.placement([block(3)]), 1);
  assert.equal(S.placement([block(4)]), 0); // 다음 단계로 이어 간다
  assert.equal(S.placement([block(5), block(2)]), 2);
  assert.equal(S.placement([block(4), block(4), block(3)]), 3);
  assert.equal(S.placement([block(4), block(5), block(4)]), 4);
  assert.equal(S.placement([[true, true]]), 0);
});

test('given a finished lesson when days pass then its terms return after 1, 7 and 14 days', () => {
  const at = new Date(2027, 0, 1, 22).getTime(), day = n => new Date(2027, 0, 1 + n, 8).getTime();
  assert.equal(S.due({ at, seen: 0 }, day(0)), false);
  assert.equal(S.due({ at, seen: 0 }, day(1)), true);
  assert.equal(S.due({ at, seen: 1 }, day(6)), false);
  assert.equal(S.due({ at, seen: 1 }, day(7)), true);
  assert.equal(S.due({ at, seen: 2 }, day(14)), true);
  assert.equal(S.due({ at, seen: 3 }, day(30)), false);
  assert.equal(S.due(undefined, day(1)), false);
});

test('given the data when checked then 15 items, 24 lessons of 8 items and 70 terms each have one keyed answer', () => {
  const items = D.level.flatMap(b => b.items).concat(D.lessons.flatMap(l => l.qs));
  assert.equal(D.level.flatMap(b => b.items).length, 15);
  assert.deepEqual(D.lessons.map(l => l.qs.length), Array(24).fill(8));
  assert.equal(Object.values(D.terms.groups).flat().length, 70);
  items.forEach(q => {
    assert.equal(new Set(q.ch).size, 4, q.stem);
    assert.deepEqual(q.why.map(w => w.startsWith('맞다')), q.ch.map((_, i) => i === q.ans), q.stem);
  });
});

test('given every term group when quizzes are made then choices are four, distinct and never overlap in meaning', () => {
  const lists = Object.values(D.terms.groups).map(g => [g, ['en', 'eg']]).concat(D.lessons.map(l => [l.terms, ['en']]));
  for (const [terms, kinds] of lists) for (const kind of kinds) for (let i = 0; i < 20; i++) {
    const quiz = S.termQuiz(terms, kind);
    assert.equal(quiz.length, terms.length);
    quiz.forEach(q => {
      assert.equal(new Set(q.ch).size, 4, q.stem);
      assert.ok(q.why.includes(q.ch[q.ans]), q.stem);
    });
  }
  assert.ok(S.overlaps('integer', 'positive'));
  assert.ok(!S.overlaps('sum', 'product'));
});

test('given records from two devices when merged then the later one wins for each lesson and for the stage', () => {
  const phone = { level: 1, levelUp: 10, done: { 1: { right: 5, up: 10 }, 2: { right: 8, up: 40 } } };
  const pc = { level: 2, levelUp: 20, done: { 1: { right: 7, up: 30 }, 3: { right: 6, up: 5 } } };
  const all = { level: 2, levelUp: 20, done: { 1: { right: 7, up: 30 }, 2: { right: 8, up: 40 }, 3: { right: 6, up: 5 } } };
  assert.deepEqual(S.merge(phone, pc), all);
  assert.deepEqual(S.merge(pc, phone), all);
  assert.deepEqual(S.merge({}, phone), phone);
});
