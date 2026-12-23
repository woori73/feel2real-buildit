const assert = require('node:assert/strict');
const test = require('node:test');
const { next } = require('../../main/resources/static/js/codi_member_enter.js');

test('given 확인된 회원 when 서버 답을 받으면 then 바로 코디로 간다', () => {
  // given / when / then
  assert.equal(next(200, { state: 'APPROVED' }).go, '/codi/in?app=1');
  assert.equal(next(401, null).go, '/auth/naver/start?returnUrl=%2Fcodi%2Fin');
});

test('given 아직 확인 전이거나 틀림 when 서버 답을 받으면 then 닉네임 칸이 남고 까닭을 보여 준다', () => {
  // given / when
  const first = next(200, { state: 'NONE', message: null });
  const wrong = next(200, { state: 'FAILED', message: '닉네임을 확인해 주세요.' });
  const noNaver = next(400, { state: 'ERROR', message: '네이버 로그인 후 이용할 수 있습니다.' });
  const waiting = next(200, { state: 'EXCEPTION', message: '운영자에게 전달했습니다.' });
  const broken = next(500, null);
  // then
  assert.deepEqual(first, { form: true, naver: false, message: '' });
  assert.equal(wrong.message, '닉네임을 확인해 주세요.');
  assert.equal(noNaver.naver, true);
  assert.equal(waiting.form, false);
  assert.equal(broken.form, true);
  assert.equal(broken.message, '잠시 후 다시 시도해 주세요.');
});
