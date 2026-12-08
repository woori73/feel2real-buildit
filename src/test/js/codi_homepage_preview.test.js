const assert = require('node:assert/strict');
const test = require('node:test');
const Preview = require('../../main/resources/static/js/codi_homepage_preview.js');

test('given 처음 본 revision when 비교하면 then 기준으로만 쓰고 새로고침하지 않는다', () => {
  // given
  const known = undefined;
  // when
  const refresh = Preview.shouldRefresh(known, 4);
  // then
  assert.equal(refresh, false);
});

test('given 알고 있던 revision when 작업본이 바뀌면 then 새로고침한다', () => {
  // given
  const known = 4;
  // when
  const refresh = Preview.shouldRefresh(known, 5);
  // then
  assert.equal(refresh, true);
});

test('given 같은 revision·작업본 없음 when 비교하면 then 새로고침하지 않는다', () => {
  // given / when / then
  assert.equal(Preview.shouldRefresh(5, 5), false);
  assert.equal(Preview.shouldRefresh(5, null), false);
});

test('given 작업본 없는 첫 방문 when 첫 작업본 생성 then 기존 작업본을 처음 조회한 경우와 구분해 연다', () => {
  assert.equal(Preview.shouldRefresh(null, 1), true);
  assert.equal(Preview.shouldRefresh(undefined, 1), false);
});
