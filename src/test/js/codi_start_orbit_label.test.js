const test = require('node:test');
const assert = require('node:assert/strict');
const { orbitLabel } = require('../../main/resources/static/js/codi_start.js');

test('Given 사업계획서코디 카드, When 동그라미 이름을 만들면, Then 46px 동그라미에 맞는 「계획서」가 된다', () => {
  // given
  const name = '사업계획서코디';
  // when
  const label = orbitLabel(name);
  // then
  assert.equal(label, '계획서');
});

test('Given 기존 카드 이름, When 동그라미 이름을 만들면, Then 뒤의 「코디」만 빠지거나 정해진 짧은 이름이 된다', () => {
  // given / when / then
  assert.equal(orbitLabel('출결코디'), '출결');
  assert.equal(orbitLabel('정부지원코디'), '지원');
  assert.equal(orbitLabel('모의고사코디'), '모의');
});
