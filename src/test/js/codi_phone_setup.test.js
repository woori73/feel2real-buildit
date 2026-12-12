const { test } = require('node:test');
const assert = require('node:assert/strict');
const { nextStep, SAY, returnUrl } = require('../../main/resources/static/js/codi_phone_setup.js');

const fresh = { forkInstalled: false, canInstall: true, installAllowed: true, canConnect: false, accessibilityOn: false };
const installed = { forkInstalled: true, canInstall: true, installAllowed: true, canConnect: true, accessibilityOn: false };

test('given 도우미가 없고 코디가 설치할 수 있음 when 다음 단계 then 출처 허용이 없으면 그것부터, 있으면 설치', () => {
  // given / when / then
  assert.equal(nextStep({ ...fresh, installAllowed: false }, {}), 'allowSource');
  assert.equal(nextStep(fresh, {}), 'install');
});

test('given 설치 지원이 없는 빌드(지문 없음) when 다음 단계 then 예전 순서(직접 하기)', () => {
  // given / when / then
  assert.equal(nextStep({ ...fresh, canInstall: false }, {}), 'manual');
  assert.equal(nextStep(null, {}), 'manual');
});

test('given 설치 끝·아직 연결 전 when 다음 단계 then 열쇠가 있으면 연결, 없으면 사람이 시작한 때만 새 열쇠', () => {
  // given / when / then
  assert.equal(nextStep(installed, { hasToken: true }), 'connect');
  assert.equal(nextStep(installed, { hasToken: false, mayIssue: true }), 'issue');
  assert.equal(nextStep(installed, { hasToken: false, mayIssue: false }), 'manual');
  assert.equal(nextStep({ ...installed, canConnect: false }, { hasToken: true }), 'manual');
});

test('given 연결함·접근성 꺼짐 when 다음 단계 then 처음엔 접근성 화면, 돌아와도 꺼져 있으면 제한된 설정 안내', () => {
  // given / when / then
  assert.equal(nextStep(installed, { paired: true }), 'accessibility');
  assert.equal(nextStep(installed, { paired: true, askedAccess: true }), 'restricted');
  assert.equal(nextStep(installed, { online: true, askedAccess: true }), 'restricted');
});

test('given 접근성 켜짐 when 서버가 아직 못 봄 then 기다리고, 보이면 끝', () => {
  // given
  const on = { ...installed, accessibilityOn: true };
  // when / then
  assert.equal(nextStep(on, { paired: true }), 'waitOnline');
  assert.equal(nextStep(on, { online: true }), 'done');
});

test('given 모든 단계 when 화면 문구 then 한 줄 한국어가 있고 웹 부호가 없다', () => {
  // given
  const steps = ['done', 'install', 'allowSource', 'connect', 'issue', 'accessibility', 'restricted', 'waitOnline', 'manual'];
  // when / then
  for (const step of steps) {
    assert.ok(SAY[step], step);
    assert.doesNotMatch(SAY[step], /https?:|<|\{/);
  }
  assert.match(SAY.restricted, /제한된 설정 허용/);
});

test('given 이어서 할 일 when 돌아갈 곳 then 할 일이 있으면 대화로 이어 보내고, 카드에서 왔으면 대화로, 아니면 머문다', () => {
  // given / when / then
  assert.equal(returnUrl('카톡 열어 줘', false), '/codi?phoneReady=1');
  assert.equal(returnUrl('', true), '/codi');
  assert.equal(returnUrl('', false), null);
});
