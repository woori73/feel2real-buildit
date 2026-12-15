const { test } = require('node:test');
const assert = require('node:assert/strict');
const { farFromBottom, THRESHOLD } = require('../../main/resources/static/js/codi_scroll_bottom.js');

test('given the view at the latest message, when checking, then the arrow stays hidden', () => {
  // given: 전체 2000px, 화면 800px, 맨 아래까지 내려 둔 상태
  const scrollHeight = 2000, clientHeight = 800, scrollTop = 1200;
  // when
  const show = farFromBottom(scrollHeight, scrollTop, clientHeight);
  // then
  assert.equal(show, false);
});

test('given the view a little above the bottom, when checking, then the arrow stays hidden', () => {
  // given: 맨 아래에서 THRESHOLD 이내
  const scrollHeight = 2000, clientHeight = 800, scrollTop = 1200 - THRESHOLD;
  // when
  const show = farFromBottom(scrollHeight, scrollTop, clientHeight);
  // then
  assert.equal(show, false);
});

test('given the view far up in old messages, when checking, then the arrow shows', () => {
  // given: 맨 위 근처
  const scrollHeight = 2000, clientHeight = 800, scrollTop = 100;
  // when
  const show = farFromBottom(scrollHeight, scrollTop, clientHeight);
  // then
  assert.equal(show, true);
});

test('given a short conversation without scrolling, when checking, then the arrow stays hidden', () => {
  // given: 내용이 화면보다 짧음
  const scrollHeight = 500, clientHeight = 800, scrollTop = 0;
  // when
  const show = farFromBottom(scrollHeight, scrollTop, clientHeight);
  // then
  assert.equal(show, false);
});

const { restoreTarget } = require('../../main/resources/static/js/codi_scroll_bottom.js');

test('given 처음 연 대화(기억 없음) when 자리를 정하면 then 최신 답이 보이는 맨 아래', () => {
  // given
  const saved = null;
  // when
  const target = restoreTarget(saved, 8);
  // then
  assert.equal(target, 'bottom');
});

test('given 중간을 읽다 다른 앱에 감 when 같은 대화로 돌아오면 then 가장 최근 글(맨 아래)', () => {
  // given
  const saved = { answers: 8, atBottom: false, index: 3, offset: -20 };
  // when
  const target = restoreTarget(saved, 8);
  // then
  assert.equal(target, 'bottom');
});

test('given 맨 아래에 있다 다른 앱에 감 when 돌아오면 then 맨 아래 그대로', () => {
  // given
  const saved = { answers: 8, atBottom: true };
  // when
  const target = restoreTarget(saved, 8);
  // then
  assert.equal(target, 'bottom');
});

test('given 자리를 비운 사이 새 답이 옴 when 돌아오면 then 새 질문의 시작', () => {
  // given
  const saved = { answers: 8, atBottom: false };
  // when
  const target = restoreTarget(saved, 9);
  // then
  assert.equal(target, 'newest');
});
test('given 맨 아래에 붙은 대화 when 그린 뒤 글 높이가 커지면 then 맨 아래로 다시 맞추고 읽던 자리는 그대로 둔다', () => {
  // given
  const { stickTop } = require('../../main/resources/static/js/codi_scroll_bottom.js');
  // when / then
  assert.equal(stickTop(true, 2028, 800, 1200), 2028);
  assert.equal(stickTop(true, 2000, 800, 1200), null);
  assert.equal(stickTop(false, 2028, 800, 300), null);
});
