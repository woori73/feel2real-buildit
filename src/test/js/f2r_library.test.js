const test = require('node:test');
const assert = require('node:assert/strict');
const { options, subText, priceText, orderText } = require('../../main/resources/static/js/f2r_library.js');
const { productText } = require('../../main/resources/static/js/f2r_points.js');

const items = [
  { grade: 10, subject: '영어', book: '교재 가' },
  { grade: 8, subject: '영어', book: '교과서 나' },
  { grade: 8, subject: '수학', book: null },
];

test('앞에서 고른 것에 맞는 값만 다음 칸에 보인다', () => {
  // given / when
  const all = options(items, {});
  const middle = options(items, { grade: '8', subject: '영어' });
  // then
  assert.deepEqual(all.values.grade, [8, 10]);
  assert.equal(all.items.length, 3);
  assert.deepEqual(middle.values.book, ['교과서 나']);
  assert.equal(middle.items.length, 1);
});

test('전에 고른 값이 지금 목록에 없으면 전체로 돌린다', () => {
  // given: 고3을 골라 두었는데 자료가 없다
  // when
  const view = options(items, { grade: '12', book: '교재 가' });
  // then
  assert.equal(view.chosen.grade, undefined);
  assert.equal(view.items.length, 1);
});

test('자료 설명과 받기 버튼에는 있는 것만 적는다', () => {
  // given / when / then
  assert.equal(subText({ grade: 8, subject: '영어', book: '교과서', unit: '1과', kind: '학습지', questionCount: 0 }), '중2 · 영어 · 교과서 · 1과 · 학습지');
  assert.equal(priceText(3600), '3,600포인트로 받기');
  assert.equal(priceText(0), '무료로 받기');
  assert.equal(productText({ audience: 'TEACHER', kind: '학습지', questionCount: 0, price: 2000, sold: 1, visible: 0 }), '원장·강사 · 학습지 · 2,000포인트 · 1명 받음 · 숨김');
});

test('의뢰 진행 상태를 존댓말로 보인다', () => {
  // given / when / then
  assert.equal(orderText({ status: 'PAID', count: 40 }), '40문항 · 만들고 있습니다');
  assert.equal(orderText({ status: 'SENT', count: 80 }), '80문항 · 완성했습니다');
  assert.equal(orderText({ status: 'REFUNDED', price: 6000, reply: '범위를 확인하지 못했습니다' }), '6,000포인트를 돌려드렸습니다 · 범위를 확인하지 못했습니다');
});

test('한글 파일이 붙은 자료는 설명에 알려 준다', () => {
  // given
  const item = { grade: 10, subject: '영어', questionCount: 30 };
  // when / then
  assert.equal(subText({ ...item, hwpx: 1 }), '고1 · 영어 · 30문항 · 한글 파일 포함');
  assert.equal(subText({ ...item, hwpx: 0 }), '고1 · 영어 · 30문항');
});

test('강은 교재가 하나로 정해졌을 때만 숫자 차례로 고른다', () => {
  // given: 교재 둘, 그중 하나는 강이 셋
  const shelf = [
    { grade: 12, subject: '영어', book: '교재 가', unit: '10강' },
    { grade: 12, subject: '영어', book: '교재 가', unit: '2강' },
    { grade: 12, subject: '영어', book: '교재 가', unit: '1강' },
    { grade: 12, subject: '영어', book: '교재 나', unit: '2강' },
  ];
  // when
  const all = options(shelf, { unit: '2강' });
  const book = options(shelf, { book: '교재 가' });
  const lesson = options(shelf, { book: '교재 가', unit: '2강' });
  // then: 교재를 고르기 전에는 전에 고른 강으로 거르지 않는다
  assert.deepEqual(all.values.unit, []);
  assert.equal(all.items.length, 4);
  assert.deepEqual(book.values.unit, ['1강', '2강', '10강']);
  assert.equal(lesson.items.length, 1);
});
