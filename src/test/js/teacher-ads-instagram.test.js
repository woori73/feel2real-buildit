const test = require('node:test');
const assert = require('node:assert');
const { insta } = require('../../main/resources/static/js/teacher_ads.js');

test('given no linked account when shown then only connecting is offered', () => {
  // given / when
  const [text, button] = insta({ username: null, status: 'NONE' });
  // then
  assert.match(text, /비즈니스/);
  assert.equal(button, '인스타그램 연결하기');
});

test('given lost link when shown then the reason is said and connecting is offered', () => {
  assert.deepEqual(insta({ username: null, status: 'FAILED', reason: '연결이 끊겼어요.' }), ['연결이 끊겼어요.', '인스타그램 연결하기']);
});

test('given linked account when sending, done or failed then the button follows', () => {
  // given
  const at = (status, reason) => insta({ username: 'sample', status, reason });
  // then 올리는 중에는 누를 단추가 없다
  assert.equal(at('NONE')[1], '인스타그램에 올리기');
  assert.equal(at('SENDING')[1], '');
  assert.equal(at('DONE')[1], '한 번 더 올리기');
  assert.deepEqual(at('FAILED', '못 올렸어요.'), ['못 올렸어요.', '다시 올리기']);
});
