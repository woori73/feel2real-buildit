const { test } = require('node:test');
const assert = require('node:assert/strict');
const { assistantLabel } = require('../../main/resources/static/js/codi_delegations.js');

test('given device list with app name when labelling slot then name shown instead of number', () => {
  // given
  const list = [{ slot: 1, name: 'Claude' }, { slot: 2, name: 'Gemini' }];
  // when
  const label = assistantLabel(2, list);
  // then
  assert.equal(label, 'Gemini');
});

test('given unknown slot or no list when labelling then falls back to slot number', () => {
  // given / when / then
  assert.equal(assistantLabel(3, [{ slot: 3, label: '내 비서' }]), '비서 3');
  assert.equal(assistantLabel(1, null), '비서 1');
});
