const test = require('node:test');
const assert = require('node:assert/strict');
const { chosen, total, buttonText } = require('../../main/resources/static/js/f2r_question_pick.js');

const units = [
  { book: '교재 가', no: 2, price: 100, items: [{ id: 3, passage: 1, type: 'ORDER', owned: false }] },
  { book: '교재 가', no: 1, price: 100, items: [
    { id: 1, passage: 1, type: 'ORDER', owned: true }, { id: 2, passage: 1, type: 'BLANK', owned: false }] },
  { book: '교재 나', no: 1, price: 100, items: [{ id: 9, passage: 1, type: 'ORDER', owned: false }] },
];
const state = (over) => ({ book: '교재 가', units: new Set([1, 2]), passages: new Set(['1-1', '2-1']), types: new Set(['ORDER', 'BLANK']), off: new Set(), ...over });

test('고른 교재·강·지문·유형에 모두 맞는 문항만 차례로 모인다', () => {
  // given / when
  const all = chosen(units, state());
  const one = chosen(units, state({ types: new Set(['BLANK']) }));
  // then
  assert.deepEqual(all.map((i) => i.id), [1, 2, 3]);
  assert.deepEqual(one.map((i) => i.id), [2]);
});

test('받은 문항은 값에서 빠지고 하나씩 뺀 문항은 받지 않는다', () => {
  // given
  const items = chosen(units, state({ off: new Set([1, 3]) }));
  // when
  const t = total(items);
  // then: 받은 문항(1)은 뺄 수 없다
  assert.deepEqual(t.take.map((i) => i.id), [1, 2]);
  assert.equal(t.price, 100);
});

test('단추 글은 고른 것과 남은 포인트에 맞춘다', () => {
  // given
  const t = total(chosen(units, state()));
  // when / then
  assert.equal(buttonText(t, 1500), '200포인트로 받기');
  assert.equal(buttonText(t, 50), '150포인트 충전하기');
  assert.equal(buttonText(total([]), 0), '문제를 골라 주세요');
  assert.equal(buttonText(total([{ owned: true, price: 100 }]), 0), '파일 다시 받기');
});
