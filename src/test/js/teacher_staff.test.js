const test = require('node:test');
const assert = require('node:assert/strict');
const S = require('../../main/resources/static/js/teacher_staff.js');

test('given 학원과 선생님 이름 when 보낼 글을 만들면 then 이름과 링크가 들어 있다', () => {
  // given / when
  const text = S.shareText('견본학원', '김견본', 'https://example.test/t/abc');
  // then
  assert.match(text, /^\[견본학원\] 김견본 선생님/);
  assert.ok(text.endsWith('\nhttps://example.test/t/abc'));
});

test('given 들어온 선생님과 아직인 선생님 when 상태를 보면 then 다르게 보인다', () => {
  assert.equal(S.state({ joined: true }), '함께 쓰는 중');
  assert.equal(S.state({ joined: false }), '아직 안 들어왔어요');
});
