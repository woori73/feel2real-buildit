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
