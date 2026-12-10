const test = require('node:test');
const assert = require('node:assert/strict');
const settings = require('../../main/resources/static/js/codi_assistant_settings.js');

test('given 고르기 창을 닫아 결과가 비어 있음(예전 앱) when 결과 읽기 then 오류 없이 「비서 추가」로 돌아간다', () => {
  // given / when
  const outcomes = [undefined, null, {}, {cancelled: true}].map(r => settings.outcome(r));
  // then
  for (const o of outcomes) assert.deepEqual(o, {label: '비서 추가', settled: true});
});

test('given 등록 성공 when 결과 읽기 then 그 비서 이름으로 알리고 잠시 뒤 원래 이름으로', () => {
  // given / when
  const named = settings.outcome({slot: 2, name: '클로드'});
  const unnamed = settings.outcome({slot: 3});
  // then
  assert.deepEqual(named, {label: '클로드 등록됨', settled: false});
  assert.equal(unnamed.label, '비서 3 등록됨');
});

test('given 칸이 다 참·기기 오류 when 결과 읽기 then 쉬운 말만 보이고 원문 오류는 보이지 않는다', () => {
  // given / when
  const full = settings.outcome({full: true});
  const failed = settings.outcome({failed: true});
  const thrown = settings.outcome(null, new TypeError("Cannot read properties of undefined (reading 'slot')"));
  // then
  assert.equal(full.label, '비서는 5개까지 등록할 수 있어요');
  for (const o of [failed, thrown]) assert.equal(o.label, '등록하지 못했어요. 다시 해 볼까요?');
  assert.ok(!thrown.label.includes('Cannot'));
});

test('given 기기 비서 목록 when 시트 줄 만들기 then 설치된 AI 비서만 이름·설명·아이콘으로, 이상한 아이콘 주소는 버린다', () => {
  // given
  const list = [
    {pkg: 'com.google.android.apps.bard', name: '제미나이', role: '찾기', icon: 'data:image/png;base64,AAAA'},
    {pkg: 'com.anthropic.claude', name: '클로드', role: '정리', icon: 'https://example.invalid/x.png'},
    {pkg: '', name: '빈 칸'},
  ];
  // when
  const rows = settings.rows({list});
  // then
  assert.deepEqual(rows.map(r => r.name), ['제미나이', '클로드']);
  assert.equal(rows[0].icon, 'data:image/png;base64,AAAA');
  assert.equal(rows[1].icon, null);
  assert.deepEqual(settings.rows(undefined), []);
});

test('given 앱의 플러그인 정보 when 새 고르기 창을 쓸 수 있는지 then assistantChoices 메서드가 있을 때만', () => {
  // given
  const fresh = {PluginHeaders: [{name: 'CodiShare', methods: [{name: 'registerAssistant'}, {name: 'assistantChoices'}]}]};
  const old = {PluginHeaders: [{name: 'CodiShare', methods: [{name: 'registerAssistant'}]}]};
  // when / then
  assert.equal(settings.hasSheet(fresh), true);
  assert.equal(settings.hasSheet(old), false);
  assert.equal(settings.hasSheet(undefined), false);
});
