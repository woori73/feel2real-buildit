const test = require('node:test');
const assert = require('node:assert/strict');
const S = require('../../main/resources/static/js/teacher_students.js');
const A = require('../../main/resources/static/js/teacher_academy.js');

test('given 학원과 링크 when 보낼 글을 만들면 then 학원 이름과 링크가 들어 있다', () => {
  // given / when
  const text = S.shareText('견본학원', 'https://example.test/j/abc');
  // then
  assert.match(text, /^\[견본학원\] 학생 앱/);
  assert.ok(text.endsWith('\nhttps://example.test/j/abc'));
});

test('given 신청한 학생 when 줄을 그리면 then 학교 학년과 이어질 학생을 알린다', () => {
  assert.equal(S.about({ school: '견본중', gradeLabel: '2학년' }), '견본중 2학년');
  assert.equal(S.about({ school: '', gradeLabel: '중2' }), '중2');
  assert.match(S.matched({ match: true, name: '김견본' }), /명단에 있는 김견본/);
  assert.equal(S.matched({ match: false, name: '김견본' }), '');
});

test('given 학원 이름 when 저장하면 then 되면 앱으로 가고 막히면 까닭을 보인다', async () => {
  // given
  const reply = (status, body) => async () => ({ ok: status < 300, status, json: async () => body });
  // when / then
  assert.deepEqual(await A.save('견본', reply(200, {})), { go: '/teacher' });
  assert.deepEqual(await A.save('견본', reply(401, {})), { go: '/teacher?app=1' });
  assert.deepEqual(await A.save('', reply(400, { message: '학원 이름을 적어 주세요.' })), { note: '학원 이름을 적어 주세요.' });
  assert.match((await A.save('견본', async () => { throw new Error(); })).note, /인터넷 연결/);
});
