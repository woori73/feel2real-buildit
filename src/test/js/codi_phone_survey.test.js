const { test } = require('node:test');
const assert = require('node:assert/strict');
const survey = require('../../main/resources/static/js/codi_phone_survey.js');

test('given 알아본 적 없음 when 권할지 보면 then 처음 카드를 띄우고 「나중에」 뒤에는 같은 판에서 다시 묻지 않는다', () => {
  // given
  const none = { exists: false };
  // when / then
  assert.equal(survey.shouldOffer(none, '0.4.47', null), 'first');
  assert.equal(survey.shouldOffer(none, '0.4.47', survey.laterKey('first', '0.4.47')), null);
  assert.equal(survey.shouldOffer(none, '0.4.48', survey.laterKey('first', '0.4.47')), 'first');
  assert.equal(survey.shouldOffer(null, undefined, null), 'first');
});

test('given 알아본 뒤 코디 앱 판이 바뀜 when 권할지 보면 then 다시 알아보기를 권하고 같은 판이면 묻지 않는다', () => {
  // given
  const known = { exists: true, appVersion: '0.4.46' };
  // when / then
  assert.equal(survey.shouldOffer(known, '0.4.47', null), 'update');
  assert.equal(survey.shouldOffer(known, '0.4.46', null), null);
  assert.equal(survey.shouldOffer(known, '0.4.47', survey.laterKey('update', '0.4.47')), null);
  assert.equal(survey.shouldOffer(known, undefined, null), null);
});

test('given 휴대폰이 읽은 값 when 보낼 몸체를 만들면 then 정한 칸만 담고 삼성일 때만 Galaxy AI 읽기를 부탁한다', () => {
  // given
  const collected = {
    manufacturer: 'samsung', brand: 'samsung', model: 'SM-F956N', androidVersion: '15', sdk: 35, oneUi: '7.0',
    appVersion: '0.4.47', samsung: true, extra: 'x',
    apps: [{ label: '카카오톡', pkg: 'com.kakao.talk' }, { label: '빈 패키지' }],
    builtIns: { bixby: true, gemini: false }
  };
  // when
  const body = survey.uploadBody(collected);
  // then
  assert.deepEqual(body.apps, [{ label: '카카오톡', pkg: 'com.kakao.talk' }]);
  assert.deepEqual(body.builtIns, { bixby: true });
  assert.equal(body.scanGalaxyAi, true);
  assert.equal('extra' in body, false);
  assert.equal(survey.uploadBody({ ...collected, samsung: false }).scanGalaxyAi, false);
  assert.equal(survey.uploadBody(null).apps.length, 0);
});

test('given Galaxy AI 읽기 결과 when 안내하면 then 상태에 맞는 한 줄을 붙인다', () => {
  // given / when / then
  assert.match(survey.savedMessage({ galaxyScan: 'STARTED' }), /읽는 중/);
  assert.match(survey.savedMessage({ galaxyScan: 'NOT_CONNECTED' }), /코디 손을 켜면/);
  assert.equal(survey.savedMessage({ galaxyScan: 'NOT_SAMSUNG' }), '알아봤어요. 이제 휴대폰 일을 이 기기에 맞춰 할게요.');
});

test('given 알아본 내용 when 설정 줄과 목록을 만들면 then 날짜·기종·비서 앱·Galaxy AI 켜짐/꺼짐을 보여 준다', () => {
  // given
  const view = {
    exists: true, collectedAt: '2026-12-18T03:00:00Z', device: 'samsung SM-F956N', appCount: 120,
    assistants: ['카카오톡', 'Claude'], galaxyAi: [{ name: '실시간 통역', on: true }, { name: '노트 어시스트', on: false }]
  };
  // when
  const lines = survey.describe(view);
  // then
  assert.match(survey.statusValue(view), /^알아봄 12\/18$/);
  assert.equal(survey.statusValue({ exists: false }), '아직 안 함');
  assert.deepEqual(lines, ['기종: samsung SM-F956N', '설치 앱 120개', 'AI 비서·자주 쓰는 앱: 카카오톡, Claude',
    'Galaxy AI: 실시간 통역 켜짐, 노트 어시스트 꺼짐']);
  assert.deepEqual(survey.describe(null), []);
});

test('given 동의 문구 when 보면 then 무엇을 읽는지와 다른 비서에 보내지 않음을 한 줄로 말한다', () => {
  // given / when / then
  assert.equal(survey.TITLE, '코디가 이 휴대폰을 알아볼까요?');
  for (const word of ['기종', 'OS 버전', '설치된 앱 이름', 'Galaxy AI', '금고', '다른 비서에게는 보내지 않아요'])
    assert.ok(survey.CONSENT.includes(word), word);
});

test('given 채무조정 회원 대화 when 열면 then 휴대폰 알아보기를 권하지 않고 원장 대화에서는 그대로다', () => {
  // given
  const page = member => ({ getElementById: id => (id === 'codiChat' ? { dataset: { member } } : null) });
  // when / then
  assert.equal(survey.memberChat(page('true')), true);
  assert.equal(survey.memberChat(page('false')), false);
  assert.equal(survey.memberChat({ getElementById: () => null }), false);
});
