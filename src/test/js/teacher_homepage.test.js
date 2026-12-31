const test = require('node:test'), assert = require('node:assert/strict');
const hp = require('../../main/resources/static/js/teacher_homepage.js');
const page = { academy: '견본', page: {}, changed: true, published: false, ownAddress: false, job: { status: 'DONE' } };

test('학원 이름이 없으면 이름 등록부터 보인다', () => {
  // given / when
  const s = hp.screen({ academy: null, page: null, job: null });
  // then
  assert.equal(s.noAcademy, true); assert.equal(s.form, false); assert.equal(s.photos, false);
});
test('만드는 동안에는 기다림만, 끝나면 미리 보기와 발행을 보인다', () => {
  // given / when
  const wait = hp.screen({ ...page, job: { status: 'WRITING' } }), done = hp.screen(page);
  // then
  assert.deepEqual([wait.writing, wait.form, wait.view, wait.publish], [true, false, false, false]);
  assert.deepEqual([done.writing, done.form, done.view, done.publish, done.address], [false, false, true, true, true]);
});
test('발행한 뒤 바꾼 것이 없으면 발행 단추가 없고, 새로 만들기를 누르면 처음 칸이 열린다', () => {
  // given / when / then
  assert.equal(hp.screen({ ...page, published: true, changed: false }).publish, false);
  assert.deepEqual([hp.screen(page, true).form, hp.screen(page, true).view], [true, false]);
});
test('실패는 돌려받은 것까지 알리고, 주소는 앞부분만 남긴다', () => {
  // given / when / then
  assert.match(hp.said({ status: 'FAILED' }), /돌려 드렸어요/);
  assert.equal(hp.cleanAddress(' My Math.feel2real.co.kr/ '), 'mymath');
});
