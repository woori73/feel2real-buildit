const { test } = require('node:test');
const assert = require('node:assert/strict');
const { candidates, targetSlots, delegationLabel } = require('../../main/resources/static/js/codi_delegations.js');

test('given a delegation saved with the owner name when the progress card is titled then the name is shown, not the number', () => {
  // given: 「비서 4 · 공개조사 · 맡김」처럼 번호로만 보이던 일(2026-12-11)
  const savedName = '예시 비서';
  // when
  const label = delegationLabel(4, savedName, []);
  // then
  assert.equal(label, '예시 비서');
});

test('given an old record without a name when the progress card is titled then the device list name is used', () => {
  // given 기기 비서 설정 목록(앱이 돌려준 이름)
  const list = [{ slot: 4, label: ' 피클 ' }, { slot: 5, label: '비서 5' }];
  // when / then
  assert.equal(delegationLabel(4, undefined, list), '피클');
  assert.equal(delegationLabel(5, '', list), '비서 5');
});

test('given no name anywhere when the progress card is titled then it falls back to 비서 N', () => {
  // given / when / then
  assert.equal(delegationLabel(7, '', undefined), '비서 7');
  assert.equal(delegationLabel(10, '비서 10', [{ slot: 10, label: '  ' }]), '비서 10');
  assert.equal(delegationLabel(3, '예시\u0007', []), '예시');
});

test('given card targets for ten slots when choosing slots then 1 to 10 map and 11 is rejected', () => {
  // given / when / then: 「ASSISTANT_10」의 끝 글자 0을 1로 읽던 길을 막는다
  assert.deepEqual(targetSlots('ASSISTANT_A'), [1]);
  assert.deepEqual(targetSlots('ASSISTANT_B'), [2]);
  assert.deepEqual(targetSlots('ASSISTANTS'), [1, 2]);
  assert.deepEqual(targetSlots('ASSISTANT_5'), [5]);
  assert.deepEqual(targetSlots('ASSISTANT_10'), [10]);
  assert.deepEqual(targetSlots('ASSISTANT_11'), []);
  assert.deepEqual(targetSlots(undefined), []);
});

test('given one waiting delegation when a reply returns then it is preselected', () => {
  // given
  const now = Date.parse('2026-12-11T10:10:00Z');
  const rows = [{ id: 'a', state: 'WAITING', sent: '2026-12-11T10:00:00Z' }];
  // when
  const result = candidates(rows, now);
  // then
  assert.equal(result.selected, 'a');
});

test('given a share-screen name when labeling a delegation then only the app name is shown', () => {
  // given
  const list = [{ slot: 2, label: 'Muse에게 질문하기' }];
  // when
  const label = delegationLabel(2, undefined, list);
  // then
  assert.equal(label, 'Muse');
});
