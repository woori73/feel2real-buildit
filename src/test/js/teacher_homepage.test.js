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
test('고치는 동안에는 홈페이지를 계속 보여 주고 코디가 시킨 말을 되풀이한다', () => {
  // given
  const v = { ...page, job: { kind: 'EDIT', status: 'WRITING' } };
  // when
  const s = hp.screen(v);
  // then
  assert.deepEqual([s.writing, s.fixing, s.view, s.publish, s.photos], [false, true, true, false, false]);
  assert.equal(hp.codiSays(v, '고등부도 넣어 줘'), '「고등부도 넣어 줘」 고치고 있어요.');
});
test('코디는 고친 뒤 무엇을 했는지 말하고, 못 고치면 포인트를 돌려준 것까지 말한다', () => {
  // given / when / then
  assert.equal(hp.codiSays({ job: { kind: 'EDIT', status: 'DONE', note: '고등부를 넣었어요.' } }), '고등부를 넣었어요.');
  assert.match(hp.codiSays({ job: { kind: 'EDIT', status: 'FAILED' } }), /고치지 못했어요.*돌려 드렸어요/);
  assert.match(hp.codiSays({ job: null }), /말해 주세요/);
});
test('모양·색·되돌리기·발행은 말해도 무료로 바로 하고, 글을 고치는 말은 AI에게 보낸다', () => {
  // given / when / then
  assert.equal(hp.order('포스터 모양으로 바꿔 줘').look, 'POSTER'); assert.equal(hp.order('책으로 해 주세요.').look, 'CALM');
  assert.equal(hp.order('색을 초록색으로 바꿔 줘').color, 'GREEN'); assert.equal(hp.order('남색으로 바꿔줘').color, 'NAVY');
  assert.deepEqual([hp.order('방금 고친 거 되돌려 줘'), hp.order('발행해 줘')], [{ undo: true }, { publish: true }]);
  for (const t of ['고등부 수업도 넣어 줘', '제목을 초록 글씨로 바꾸고 전화번호 넣어 줘', '교습비를 30만원으로 바꿔 줘', '']) assert.equal(hp.order(t), null);
});
test('고친 뒤에는 전에 없던 첫 조각을 찾고, 새 글이 없거나 견줄 것이 없으면 옮기지 않는다', () => {
  // given
  const before = ['제목', '정원 6명'];
  // when / then
  assert.equal(hp.freshAt(before, ['제목', '정원 6명', '토요일 보강']), 2);
  assert.equal(hp.freshAt(before, ['정원 6명']), -1);
  assert.equal(hp.freshAt([], ['제목']), -1);
});
