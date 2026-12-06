const assert = require('node:assert/strict');
const test = require('node:test');
const { authDestination } = require('../../main/resources/static/js/codi_chat.js');

test('세션 만료와 임시 비밀번호는 전용 경로로 보내고 일반 권한 오류는 화면에 남긴다', () => {
  const normal = new Headers();
  const temporary = new Headers({ 'X-Password-Change-Required': 'true' });
  assert.equal(authDestination({ status: 401, headers: normal }), '/?login=required&returnUrl=%2Fcodi');
  assert.equal(authDestination({ status: 403, headers: temporary }), '/account/password-change');
  assert.equal(authDestination({ status: 403, headers: normal }), null);
});
