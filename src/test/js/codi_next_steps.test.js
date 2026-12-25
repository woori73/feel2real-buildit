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

const { starters, STARTERS } = require('../../main/resources/static/js/codi_next_steps.js');

test('given 화면 줄이 붙은 답 when 미리보기를 그리면 then 화면 줄도 보이지 않는다', () => {
  // given / when
  const shown = visibleText('비서방을 열어 드릴게요.\n[[화면: room]]');
  // then
  assert.equal(shown, '비서방을 열어 드릴게요.');
});

test('given 학원 첫 화면 when 추천을 고르면 then 최대 3개이고 마지막은 회의 녹음 정리다', () => {
  // given / when
  const academy = starters([], false), fromGreeting = starters(['가', '나', '다', '회의 녹음해서 정리'], false);
  // then
  assert.equal(academy.length, 3);
  assert.equal(academy.at(-1), '회의 녹음해서 정리');
  assert.deepEqual(fromGreeting, ['가', '나', '회의 녹음해서 정리']);
  assert.equal(STARTERS['회의 녹음해서 정리'], 'meeting');
});

test('given 개인 비서 첫 화면 when 추천을 고르면 then 학원 회의 기록은 넣지 않는다', () => {
  // given / when
  const personal = starters([], true);
  // then
  assert.deepEqual(personal, [...DEFAULTS.personal]);
  assert.ok(!personal.includes('회의 녹음해서 정리'));
});

test('given 채무조정 회원의 빈 대화 when 첫 추천을 고르면 then 일반 추천 대신 채무조정 질문만 나온다', () => {
  // given
  const { starters } = require('../../main/resources/static/js/codi_next_steps.js');
  // when / then
  assert.deepEqual(starters(['오늘 할 일 정리해 줘'], true, true), [...DEFAULTS.member]);
  assert.deepEqual(starters([], true, false), [...DEFAULTS.personal]);
});
