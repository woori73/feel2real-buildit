const test = require('node:test');
const assert = require('node:assert/strict');
const M = require('../../main/resources/static/js/student_member.js');

test('무료가 남으면 무료 횟수, 다 쓰면 포인트를 알려 준다', () => {
  // given
  const base = { freeLimit: 10, talkCost: 10, strongCost: 50, spent: 0 };
  // when / then
  assert.equal(M.leftText({ ...base, freeLeft: 7, points: 0 }), '이번 주 무료 대화 7번 남음');
  assert.equal(M.leftText({ ...base, freeLeft: 0, points: 1500 }), '대화 10 · 사진 풀이·어려운 질문 50포인트 · 1,500포인트 있음');
  assert.equal(M.leftText({ ...base, freeLeft: 0, points: 9 }), '이번 주 무료 대화를 다 썼어 · 월요일에 다시 10번');
  assert.equal(M.leftText({ ...base, freeLeft: 0, points: 1450, spent: 50 }), '방금 50포인트 썼어 · 1,450포인트 남음');
});

test('의뢰 상태를 짧게 보여 준다', () => {
  // given
  const order = { school: '견본고', subject: '영어', term: '2학기 기말', count: 40, price: 6000 };
  // when / then
  assert.equal(M.orderTitle(order), '견본고 영어 2학기 기말');
  assert.equal(M.orderState({ ...order, status: 'PAID' }), '40문항 · 만들고 있어');
  assert.equal(M.orderState({ ...order, status: 'SENT' }), '40문항 · 다 됐어');
  assert.equal(M.orderState({ ...order, status: 'REFUNDED', reply: '자료가 모자라요.' }), '6,000포인트를 돌려줬어 · 자료가 모자라요.');
});

test('아직 열어 보지 않은 예상문제만 새로 왔다고 알린다', () => {
  // given: 서버는 새 의뢰부터 준다
  const orders = [{ id: 9, status: 'PAID' }, { id: 7, status: 'SENT' }, { id: 3, status: 'SENT' }];
  // when / then
  assert.equal(M.newOrder(orders, null).id, 7);
  assert.equal(M.newOrder(orders, '7'), null);
  assert.equal(M.newOrder([], null), null);
});

test('회원 학생 앱 설치 정보는 학생 화면을 열고, 채무조정 앱과 다른 앱으로 설치된다', () => {
  // given
  const fs = require('node:fs');
  const read = (name) => JSON.parse(fs.readFileSync('src/main/resources/static/' + name, 'utf8'));
  // when
  const student = read('manifest-student-member.json');
  // then
  assert.equal(student.start_url, '/student');
  assert.notEqual(student.id, read('manifest-member.json').id);
  assert.match(fs.readFileSync('src/main/resources/static/js/student_member.js', 'utf8'), /\/manifest-student-member\.json/);
});
