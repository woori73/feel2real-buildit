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

const { visibilityAction } = require('../../main/resources/static/js/codi_chat.js');

test('given 코디 통화 중 when 다른 앱으로 가거나 돌아옴 then 세션을 내리거나 다시 그리지 않는다', () => {
  // given
  const calling = true;
  // when
  const leaving = visibilityAction({ hidden: true, calling });
  const returning = visibilityAction({ hidden: false, calling });
  // then
  assert.equal(leaving, 'keep');
  assert.equal(returning, 'keep');
});

test('given 통화가 아닐 때 when 숨김·보임 then 예전처럼 멈추고 다시 확인한다', () => {
  // given
  const calling = false;
  // when
  const leaving = visibilityAction({ hidden: true, calling });
  const returning = visibilityAction({ hidden: false, calling });
  // then
  assert.equal(leaving, 'suspend');
  assert.equal(returning, 'refresh');
});

test('given 동영상 고르기 창으로 잠깐 나감 when 숨김·보임 then 대화를 내리거나 다시 그리지 않는다', () => {
  // given
  const picking = true;
  // when
  const leaving = visibilityAction({ hidden: true, calling: false, picking });
  const returning = visibilityAction({ hidden: false, calling: false, picking });
  // then
  assert.equal(leaving, 'keep');
  assert.equal(returning, 'keep');
});

const { codiAccount } = require('../../main/resources/static/js/codi_chat.js');

test('given 일반 회원 when 서버가 회원 화면으로 열었을 때만 then 코디 계정으로 본다', () => {
  // given / when / then
  assert.equal(codiAccount('TUTOR', false), true);
  assert.equal(codiAccount('STUDENT', true), true);
  assert.equal(codiAccount('STUDENT', false), false);
});
