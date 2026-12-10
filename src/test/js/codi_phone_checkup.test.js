const { test } = require('node:test');
const assert = require('node:assert/strict');
const { parts, size } = require('../../main/resources/static/js/codi_phone_checkup.js');
const { requested } = require('../../main/resources/static/js/codi_phone_checkup_entry.js');

test('given a short phone checkup request, when checking, then the checkup page opens', () => {
  // given
  const asks = ['내 휴대폰 점검해 줘', '핸드폰 진단해줘', '폰 좀 점검해 줘', '스마트폰 검사'];
  // when
  const results = asks.map(requested);
  // then
  assert.deepEqual(results, [true, true, true, true]);
});

test('given other or long messages, when checking, then they go to the conversation', () => {
  // given
  const others = ['', '민수 결석했어', '휴대폰 번호 바꾸는 법', '내 휴대폰 점검해 줘 그리고 내일 학부모 상담 일정도 정리해서 표로 만들어 줘'];
  // when
  const results = others.map(requested);
  // then
  assert.deepEqual(results, [false, false, false, false]);
});

test('given an answer line with open markers, when splitting, then settings and known apps become buttons', () => {
  // given
  const apps = new Map([['메모', 'example.memo']]);
  // when
  const result = parts('저장공간을 정리하세요 [열기:STORAGE] 메모 앱 [열기:앱:메모] 없는 앱 [열기:앱:없는앱]', apps);
  // then
  assert.deepEqual(result, [
    { text: '저장공간을 정리하세요 ' }, { target: 'STORAGE' }, { text: ' 메모 앱 ' }, { pkg: 'example.memo' }, { text: ' 없는 앱 ' }
  ]);
});

test('given a plain line, when splitting, then text only', () => {
  // given
  const line = '**다중 창**: 화면을 둘로 나눠 씁니다.';
  // when
  const result = parts(line, new Map());
  // then
  assert.deepEqual(result, [{ text: line }]);
});

test('given byte counts, when formatting, then GB or MB', () => {
  // when / then
  assert.equal(size(1.5 * 1024 ** 3), '1.5GB');
  assert.equal(size(300 * 1024 ** 2), '300MB');
  assert.equal(size(undefined), '확인 필요');
});
