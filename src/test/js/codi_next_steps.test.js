const { test } = require('node:test');
const assert = require('node:assert/strict');
const { visibleText, pick, render, DEFAULTS } = require('../../main/resources/static/js/codi_next_steps.js');

test('given 답 끝의 추천 줄 when 미리보기를 그리면 then 추천 줄은 보이지 않는다', () => {
  // given
  const streamed = '세 가지를 정리했어요. 어느 것부터 할까요?\n[[다음: 수강료 청구서 만들어 줘 | 안내문 써 줘]]';
  // when
  const shown = visibleText(streamed);
  // then
  assert.equal(shown, '세 가지를 정리했어요. 어느 것부터 할까요?');
});

test('given 스트리밍 중 끊긴 추천 줄 when 미리보기를 그리면 then 끊긴 부분도 숨긴다', () => {
  // given / when
  const shown = visibleText('정리했어요.\n[[다음: 수강료 청');
  // then
  assert.equal(shown, '정리했어요.');
});

test('given 결석·미납으로 시작하거나 가린 이름이 든 추천 when 고르면 then 빼고 최대 3개만 남긴다', () => {
  // given
  const list = ['결석 학생 보기', '미납 안내 보내 줘', '김○수 기록 보기', ' 오늘 수업 정리해 줘 ', '안내문 써 줘', '안내문 써 줘', '청구서 만들어 줘', '장부 요약해 줘'];
  // when
  const chips = pick(list);
  // then
  assert.deepEqual(chips, ['오늘 수업 정리해 줘', '안내문 써 줘', '청구서 만들어 줘']);
});

test('given 추천이 없는 첫 화면 when 고르면 then 기본 목록을 쓴다', () => {
  // given / when
  const chips = pick([], DEFAULTS.academy);
  // then
  assert.deepEqual(chips, [...DEFAULTS.academy]);
  assert.ok(chips.every(chip => !/^(결석|미납)/.test(chip)));
});

test('given 추천 칩 when 누르면 then 입력창만 채우고 보내지 않는다', () => {
  // given
  const events = [];
  const doc = { createElement: () => {
    const listeners = {};
    return { listeners, addEventListener(type, fn) { listeners[type] = fn; } };
  } };
  const box = { ownerDocument: doc, children: [], hidden: true,
    replaceChildren() { this.children = []; }, append(child) { this.children.push(child); },
    get childElementCount() { return this.children.length; } };
  const input = { value: '', readOnly: false, focus() { events.push('focus'); },
    dispatchEvent(event) { events.push(event.type); } };
  global.Event = class { constructor(type) { this.type = type; } };
  // when
  render(box, ['오늘 수업 정리해 줘'], input);
  box.children[0].listeners.click();
  // then
  assert.equal(box.hidden, false);
  assert.equal(box.children[0].type, 'button');
  assert.equal(input.value, '오늘 수업 정리해 줘');
  assert.deepEqual(events, ['input', 'focus']);
});
