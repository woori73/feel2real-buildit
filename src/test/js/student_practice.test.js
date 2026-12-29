const { test } = require('node:test');
const assert = require('node:assert');
const SP = require('../../main/resources/static/js/student_practice.js');

test('given 수식과 핵심어가 섞인 글, when 나누면, then 수식만 따로 나온다', () => {
  // given
  const text = '두 근의 합은 [[$-\\frac{b}{a}$]]이다';
  // when
  const parts = SP.parts(text);
  // then
  assert.deepStrictEqual(parts.map(p => p.kind), ['text', 'math', 'text']);
  assert.strictEqual(parts[1].text, '-\\frac{b}{a}');
});

test('given 학생이 쓴 답, when 읽으면, then 여러 빼기 기호와 쉼표를 정수로 읽고 식은 받지 않는다', () => {
  // given / when / then
  assert.strictEqual(SP.readAnswer(' −12 '), -12);
  assert.strictEqual(SP.readAnswer('1,200'), 1200);
  assert.strictEqual(SP.readAnswer('0'), 0);
  ['', '-', '3x', '1/2', null].forEach(v => assert.strictEqual(SP.readAnswer(v), null));
});

test('given 숫자 자판에 빼기가 없는 휴대폰, when ±를 누르면, then 부호가 바뀐다', () => {
  // given / when / then
  assert.strictEqual(SP.flip('20'), '-20');
  assert.strictEqual(SP.flip('-20'), '20');
  assert.strictEqual(SP.flip(''), '-');
});

test('given 단원 상태, when 글로 바꾸면, then 다시 풀 문제가 먼저 보인다', () => {
  // given / when / then
  assert.strictEqual(SP.stateText({ state: 'DONE', due: 2 }), '다시 풀 문제 2개');
  assert.strictEqual(SP.stateText({ state: 'ING', due: 0 }), '푸는 중');
  assert.strictEqual(SP.stateText({ state: 'NEW', due: 0 }), '');
});

test('given 어휘처럼 회차가 많은 묶음, when 목록을 열면, then 풀던 회차가 있을 때만 펼친다', () => {
  // given
  const many = state => ({ topics: Array.from({ length: 50 }, (_, i) => ({ state: i === 3 ? state : 'NEW', due: 0 })) });
  // when / then
  assert.strictEqual(SP.opens(many('NEW')), false);
  assert.strictEqual(SP.opens(many('ING')), true);
  assert.strictEqual(SP.opens({ topics: [{ state: 'NEW', due: 0 }] }), true);
});

test('given 단계별 힌트, when 하나씩 열면, then 단추가 다음 힌트로 바뀌고 다 열면 풀이가 된다', () => {
  // given
  const helps = [1, 2, 3, 4];
  // when / then
  assert.deepStrictEqual(SP.hintButton(helps, 0, false), { step: 1, text: '힌트 1 보기', note: '먼저 혼자 생각해 봐. 힌트는 3개까지 있어.' });
  assert.deepStrictEqual(SP.hintButton(helps, 2, false), { step: 3, text: '힌트 3 보기', note: '여기까지 보고 다시 풀어 봐. 힌트가 1개 남았어.' });
  assert.strictEqual(SP.hintButton(helps, 0, true).note, '힌트를 보고 다시 골라도 돼.');
  assert.deepStrictEqual([SP.hintButton(helps, 3, false).step, SP.hintButton(helps, 3, true).text], [4, '풀이 보기']);
  assert.strictEqual(SP.hintButton([4], 0, false).step, 4);
});

test('given 보기, when 모두 짧으면, then 두 칸으로 놓고 하나라도 길면 한 줄씩 놓는다', () => {
  // given / when / then
  assert.strictEqual(SP.short(['42°', '$\\frac{3x}{y}$', '$x^{2}+4$']), true);
  assert.strictEqual(SP.short(['42°', '소리가 난 곳의 물질이 전달했다']), false);
  assert.strictEqual(SP.short(['$3\\div(x\\times y)$']), false);
});
