const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const SRC = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/sat_run.js'), 'utf8');
const pick = re => { const m = SRC.match(re); assert.ok(m, String(re)); return m[0]; };
const buildModules = new Function(
  pick(/const MODULE_SIZE = .*;/) + '\n' + pick(/const PER_QUESTION_SEC = .*;/) + '\n'
  + pick(/function buildModules\(questions\) \{[\s\S]*?\n  \}/) + '\nreturn buildModules;')();
const set = (rw, math) => [...Array(rw).fill('RW'), ...Array(math).fill('MATH')].map((section, i) => ({ section, questionId: i }));

test('실제 길이 세트는 영역마다 두 모듈로 나뉜다', () => {
  // given
  const questions = set(54, 44);
  // when
  const modules = buildModules(questions);
  // then
  assert.deepEqual(modules.map(m => [m.section, m.sectionNo, m.moduleNo, m.questions.length, m.seconds / 60]),
    [['RW', 1, 1, 27, 32], ['RW', 1, 2, 27, 32], ['MATH', 2, 1, 22, 35], ['MATH', 2, 2, 22, 35]]);
  assert.deepEqual(modules.flatMap(m => m.questions.map(q => q.questionId)), questions.map(q => q.questionId));
});

test('예전 세트는 영역마다 한 모듈 그대로다', () => {
  // given
  const questions = set(27, 22);
  // when
  const modules = buildModules(questions);
  // then
  assert.deepEqual(modules.map(m => [m.section, m.moduleNo, m.questions.length]), [['RW', 1, 27], ['MATH', 1, 22]]);
});
