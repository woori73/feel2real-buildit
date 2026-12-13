const { test } = require('node:test');
const assert = require('node:assert/strict');
const { compareVersions, outdated, chatCardDue, cardText, runUpdate, SAY, DAY_MS } =
  require('../../main/resources/static/js/codi_helper_update.js');

const latest = { versionCode: 112, versionName: '0.8.10' };
const helperInfo = (over) => ({ forkInstalled: true, canInstall: true, helperVersionName: '0.8.8', helperVersionCode: 110, ...over });

test('given 판 이름들 when 비교 then 숫자로 보고(0.8.9 < 0.8.10) 판 꼴이 아니면 null', () => {
  // given / when / then
  assert.equal(compareVersions('0.8.9', '0.8.10'), -1);
  assert.equal(compareVersions('0.8.10', '0.8.10'), 0);
  assert.equal(compareVersions('0.9', '0.8.10'), 1);
  assert.equal(compareVersions('1.0', '1.0.0'), 0);
  assert.equal(compareVersions('0.8.10-beta', '0.8.10'), null);
  assert.equal(compareVersions(undefined, '0.8.10'), null);
});

test('given 설치된 도우미가 최신보다 낮음 when 판단 then 카드를 띄우고, 같거나 높으면 띄우지 않음', () => {
  // given / when / then
  assert.equal(outdated(helperInfo(), latest), true);
  assert.equal(outdated(helperInfo({ helperVersionName: '0.8.10', helperVersionCode: 112 }), latest), false);
  assert.equal(outdated(helperInfo({ helperVersionName: '0.8.11', helperVersionCode: 113 }), latest), false);
});

test('given 판 번호가 없음(이름만) when 판단 then 이름으로 비교', () => {
  // given
  const nameOnly = helperInfo({ helperVersionCode: undefined });
  // when / then
  assert.equal(outdated(nameOnly, latest), true);
  assert.equal(outdated({ ...nameOnly, helperVersionName: '0.8.10' }, latest), false);
});

test('given 도우미 없음·예전 코디 앱·설치 지원 없는 빌드·서버 최신 없음 when 판단 then 카드 없음', () => {
  // given / when / then
  assert.equal(outdated(helperInfo({ forkInstalled: false }), latest), false);
  assert.equal(outdated({ forkInstalled: true, canInstall: true }, latest), false);
  assert.equal(outdated(helperInfo({ canInstall: false }), latest), false);
  assert.equal(outdated(helperInfo(), null), false);
  assert.equal(outdated(null, latest), false);
});

test('given 대화 카드를 이 최신 판으로 오늘 이미 보였음 when 다시 확인 then 하루 동안 띄우지 않음', () => {
  // given
  const now = Date.parse('2026-12-13T09:00:00Z');
  const seenAt = now - 60 * 60 * 1000;
  // when / then
  assert.equal(chatCardDue(null, latest, now), true);
  assert.equal(chatCardDue({ code: 112, at: seenAt }, latest, now), false);
  assert.equal(chatCardDue({ code: 112, at: now - DAY_MS }, latest, now), true);
  assert.equal(chatCardDue({ code: 111, at: seenAt }, latest, now), true, '더 새 판이 나오면 다시 보임');
});

test('given 설치된 판과 최신 판 when 카드 글 then 「현재 → 최신」, 모르면 화살표 없이', () => {
  // given / when / then
  assert.equal(cardText(helperInfo(), latest), '도우미 새 버전이 있어요 (현재 0.8.8 → 0.8.10)');
  assert.equal(cardText({}, latest), '도우미 새 버전이 있어요');
});

test('given 출처 허용이 켜져 있음 when 업데이트 then 받아서 설치 창, 결과 installed', async () => {
  // given
  const said = [];
  const helper = { updateHelper: async () => ({ installed: true }), openUnknownSources: async () => assert.fail('열면 안 됨') };
  // when
  const out = await runUpdate(helper, (t) => said.push(t));
  // then
  assert.deepEqual(out, { installed: true, message: SAY.done });
  assert.deepEqual(said, [SAY.working]);
});

test('given 출처 허용이 꺼져 있음 when 업데이트 then 그 화면을 열고 허용하면 한 번 더 받기', async () => {
  // given
  let calls = 0;
  const helper = {
    updateHelper: async () => { calls += 1; if (calls === 1) throw new Error('needs_source_permission'); return { installed: true }; },
    openUnknownSources: async () => ({ allowed: true }),
  };
  // when
  const out = await runUpdate(helper);
  // then
  assert.equal(out.installed, true);
  assert.equal(calls, 2);
});

test('given 출처 허용을 켜지 않고 돌아옴 when 업데이트 then 설치하지 않고 다시 누르라는 안내', async () => {
  // given
  const helper = {
    updateHelper: async () => { throw new Error('needs_source_permission'); },
    openUnknownSources: async () => ({ allowed: false }),
  };
  // when
  const out = await runUpdate(helper);
  // then
  assert.deepEqual(out, { installed: false, message: SAY.sourceOff });
});

test('given 설치 창에서 취소·서명 다름 when 업데이트 then 이유 또는 기본 안내, 카드는 남음', async () => {
  // given / when / then
  assert.deepEqual(await runUpdate({ updateHelper: async () => ({ installed: false }) }), { installed: false, message: SAY.failed });
  assert.deepEqual(await runUpdate({ updateHelper: async () => ({ installed: false, reason: '서명이 코디 도우미와 달라요.' }) }),
    { installed: false, message: '서명이 코디 도우미와 달라요.' });
});
