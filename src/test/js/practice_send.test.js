const { test } = require('node:test');
const assert = require('node:assert');
const PS = require('../../main/resources/static/js/practice_send.js');

test('given 이미 받은 학생, when 체크를 바꾸면, then 새로 보낼 학생과 거둘 학생만 나온다', () => {
  // given
  const before = [1, 2];
  // when
  const c = PS.changes(before, [2, 3, 4]);
  // then
  assert.deepStrictEqual(c, { add: [3, 4], remove: [1] });
  assert.strictEqual(PS.saveText(c), '2명에게 보내기 · 1명 거두기');
  assert.strictEqual(PS.saveText(PS.changes(before, before)), '보내기');
});

test('given 반이 있는 학생, when 반을 고르면, then 그 반 학생만 나온다', () => {
  // given
  const students = [{ studentId: 1, classIds: [7] }, { studentId: 2, classIds: [] }];
  // when / then
  assert.deepStrictEqual(PS.inClass(students, '7').map(s => s.studentId), [1]);
  assert.strictEqual(PS.inClass(students, '').length, 2);
});
