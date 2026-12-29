const test = require('node:test');
const assert = require('node:assert/strict');
const C = require('../../main/resources/static/js/admin_charges.js');
const H = require('../../main/resources/static/js/codi_hands_home.js');

test('given 충전 신청 when 줄을 그리면 then 금액과 신청 시각이 읽기 쉽다', () => {
  assert.equal(C.won(10000), '10,000');
  assert.equal(C.when('2026-12-29T15:05:31'), '12월 30일 00:05');
  assert.equal(C.when(null), '');
});

test('given 이름과 금액이 같은 신청 when 견주면 then 띄어쓰기가 달라도 알린다', () => {
  // given
  const a = { id: 1, amount: 10000, depositor: '김견본' }, b = { id: 2, amount: 10000, depositor: '김 견본' }, c = { id: 3, amount: 5000, depositor: '김견본' };
  // when / then
  assert.equal(C.twin(a, [a, b, c]), true);
  assert.equal(C.twin(c, [a, b, c]), false);
});

test('given 기다리는 신청 수 when 단추 글을 만들면 then 있을 때만 건수를 붙인다', () => {
  assert.equal(H.chargeLabel({ charges: [{}, {}] }), '회원 충전 · 새 신청 2건');
  assert.equal(H.chargeLabel({ charges: [] }), '회원 충전');
  assert.equal(H.chargeLabel(null), '회원 충전');
});

test('given 환불 요청과 덜 끝난 취소 when 운영자 화면을 그리면 then 할 일을 알린다', () => {
  // given
  const asked = { left: 4000, contact: '010-0000-0000' }, stuck = { canceling: true };
  // when / then
  assert.match(C.cardNote(asked), /남은 4,000원/);
  assert.match(C.cardNote(stuck), /다시 눌러/);
  assert.equal(C.cardNote({ left: 3000 }), '');
  assert.equal(H.chargeLabel({ charges: [{}], cards: [asked, {}, stuck] }), '회원 충전 · 새 신청 1건 · 환불 요청 2건');
});
