const { test } = require('node:test');
const assert = require('node:assert/strict');
const { nextStep, SAY, returnUrl, onlineNote } = require('../../main/resources/static/js/codi_phone_setup.js');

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
  const steps = ['done', 'install', 'allowSource', 'connect', 'issue', 'reconnecting', 'accessibility', 'restricted', 'waitOnline',
    'manual'];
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

const setup = require('../../main/resources/static/js/codi_phone_setup.js');
const fs = require('node:fs');
const path = require('node:path');

test('given 열쇠 없음 when 코디 도우미와 연결 then 거절하지 않고 새 열쇠를 받은 뒤 바로 넘긴다', () => {
  // given / when / then
  assert.deepEqual(setup.connectSteps(false), ['issue', 'connect']);
  assert.deepEqual(setup.connectSteps(true), ['connect']);
});

test('given 넘기기 결과 when 화면에 보일 것 then 성공은 안내만, 실패는 이유와 복사 줄', () => {
  // given
  const reason = '설치된 코디 도우미의 서명이 코디와 달라요. 도우미를 지우고 다시 설치해 주세요.';

  // when
  const ok = setup.handoffOutcome({ connected: true }, null);
  const refused = setup.handoffOutcome({ connected: false, reason }, null);
  const silent = setup.handoffOutcome({ connected: false }, null);
  const thrown = setup.handoffOutcome(null, new Error('코디 화면에서 다시 눌러 주세요.'));

  // then
  assert.deepEqual(ok, { connected: true, showCopy: false, message: setup.HANDED_OFF });
  assert.deepEqual(refused, { connected: false, showCopy: true, message: reason });
  assert.deepEqual(silent, { connected: false, showCopy: true, message: setup.COPY_FALLBACK });
  assert.deepEqual(thrown, { connected: false, showCopy: true, message: '코디 화면에서 다시 눌러 주세요.' });
});

test('given 코디 앱 자동 연결 when 넘기기가 실패했거나 열쇠가 없음 then 복사 줄을 앱 안에서도 보인다', () => {
  // given / when / then
  assert.equal(setup.copyHidden(true, true, false), true);
  assert.equal(setup.copyHidden(true, true, true), false);
  assert.equal(setup.copyHidden(true, false, false), false);
  assert.equal(setup.copyHidden(false, true, false), false);
});

test('given 내 폰 연결 화면 when 연결 버튼 처리 then 열쇠 없다고 거절하지 않고 누른 버튼 밑에 안내한다', () => {
  // given
  const page = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/codi_phone.js'), 'utf8');

  // when / then
  assert.ok(!page.includes('「다시 연결하기」로 새 열쇠를 받은 뒤 눌러 주세요.'));
  assert.match(page, /Setup\.connectSteps\(!!token\)/);
  assert.match(page, /showHandoff\(result, error, button\)/);
  assert.match(page, /insertAdjacentElement\('afterend', note\)/);
});

test('given 열쇠가 이미 있고 도우미가 잠깐 끊김(다른 앱에 갔다 옴) when 다음 단계 then 새 열쇠 대신 다시 연결 중으로 기다린다', () => {
  // given
  const ctx = { online: false, hasToken: false, mayIssue: true, issued: true };

  // when
  const waiting = nextStep(installed, ctx);
  const afterGrace = nextStep(installed, { ...ctx, graceOver: true });
  const firstTime = nextStep(installed, { ...ctx, issued: false });

  // then
  assert.equal(waiting, 'reconnecting');
  assert.equal(afterGrace, 'issue');
  assert.equal(firstTime, 'issue');
  assert.ok(setup.RECONNECT_GRACE_MS > 36000, '도우미 최대 간격 30초+20%보다 길게 기다린다');
});

test('given 서버엔 옛 도우미 앱 열쇠가 있고 코디 손은 연결 정보가 없음 when 다음 단계 then 기다리지 않고 바로 새 열쇠', () => {
  // given: 코디 손(코디 앱 안)·접근성 켜짐, 서버는 열쇠 발급됨·접속 없음
  const hands = { builtin: true, forkInstalled: true, canInstall: false, installAllowed: true, canConnect: true, accessibilityOn: true };
  const ctx = { online: false, hasToken: false, mayIssue: true, issued: true };

  // when
  const empty = nextStep({ ...hands, linked: false }, ctx);
  const holding = nextStep({ ...hands, linked: true }, ctx);
  const oldApp = nextStep({ ...hands, linked: undefined }, ctx);
  const emptyWithToken = nextStep({ ...hands, linked: false }, { ...ctx, hasToken: true });

  // then: 손이 빈손이면 40초 「다시 연결 중」 없이 새 열쇠 → 손에 넘김, 쥐고 있으면 예전처럼 기다린다
  assert.equal(empty, 'issue');
  assert.equal(holding, 'reconnecting');
  assert.equal(oldApp, 'reconnecting');
  assert.equal(emptyWithToken, 'connect');
});

test('given 내 폰 연결 화면 when 다시 연결 중 then 기다린 뒤에만 새 열쇠를 받고 상태 글은 다시 연결 중', () => {
  // given
  const page = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/codi_phone.js'), 'utf8');

  // when / then
  assert.match(page, /issued: !!state\?\.connected, graceOver: graceOver\(\)/);
  assert.match(page, /if \(step === 'reconnecting'\) \{ waitForReconnect\(\); return; \}/);
  assert.match(page, /'다시 연결 중'/);
});

test('given 대화의 끊김 카드 when 도우미가 다시 붙는 중 then 다시 연결 중으로 보이고 붙으면 저절로 닫고 하던 일을 잇는다', () => {
  // given
  const offer = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/codi_phone_offer.js'), 'utf8');

  // when / then
  assert.match(offer, /offer\.reconnecting/);
  assert.match(offer, /다시 연결하는 중이에요/);
  assert.match(offer, /if \(again\) watchReconnect\(box, offer\)/);
  assert.match(offer, /codiSendWhenReady\?\.\(offer\.resume\)/);
});

test('given 내 폰 연결이 연결됨 when 접근성 상태별 then 켜짐·꺼짐·모름을 늘 한 줄로 보인다', () => {
  // given: 2026-12-13 실사용 — 연결됨만 보이고 권한 상태가 안 보여 「접근성 꺼짐」 답과 엇갈림
  const page = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/codi_phone.js'), 'utf8');

  // when / then
  assert.match(onlineNote('on'), /화면 조작 권한도 켜져 있어요/);
  assert.match(onlineNote('off'), /권한을 켜야/);
  assert.match(onlineNote('not_running'), /권한을 켜야/);
  assert.match(onlineNote('unknown'), /확인하지 못했어요/);
  assert.match(page, /Setup\.onlineNote\(state\.accessibility\)/);
});

test('givenBuiltinHands_whenSay_thenCodiWordingWithoutHelperApp', () => {
  // given
  const Setup = require('../../main/resources/static/js/codi_phone_setup.js');
  // when
  const builtin = Setup.say('accessibility', true);
  const helper = Setup.say('accessibility', false);
  // then
  assert.ok(builtin.includes('「코디 손」') && builtin.includes('「코디 도우미」가 아니고') && builtin.includes('맨 위 스위치'));
  assert.ok(!builtin.includes('설치'));
  assert.ok(helper.includes('코디 도우미'));
  assert.strictEqual(Setup.say('waitOnline', true), Setup.SAY.waitOnline);
});

test('given 새 코디 앱이 잠금을 알려 줌 when 다음 단계 then 잠겼으면 잠금부터, 안 잠겼으면 늘 「코디」 켜기', () => {
  // given
  const Setup = require('../../main/resources/static/js/codi_phone_setup.js');
  const locked = { ...installed, restricted: true };
  const open = { ...installed, restricted: false };
  // when / then
  assert.equal(Setup.nextStep(locked, { paired: true }), 'restricted');
  assert.equal(Setup.nextStep(open, { paired: true, askedAccess: true }), 'accessibility');
  assert.equal(Setup.nextStep({ ...locked, accessibilityOn: true }, { online: true }), 'done');
});

test('given 길잡이 when 잠금 안내 문구·단추 then 코디가 화면을 열고 누를 곳을 알려 준다고 설명', () => {
  // given
  const Setup = require('../../main/resources/static/js/codi_phone_setup.js');
  // when
  const restricted = Setup.say('restricted', true);
  const access = Setup.say('accessibility', true);
  // then
  assert.match(restricted, /제가 그 화면을 열고/);
  assert.match(restricted, /제한된 설정 허용/);
  assert.match(access, /저절로 돌아와요/);
  assert.equal(Setup.GUIDE_BUTTON.restricted, '잠금 풀러 가기');
  assert.ok(Setup.GUIDE_BUTTON.accessibility);
});
