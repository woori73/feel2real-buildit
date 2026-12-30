const test = require('node:test'), assert = require('node:assert/strict');
const ads = require('../../main/resources/static/js/teacher_ads.js');

test('처음에는 포인트를 알리고, 한 번 낸 광고는 무료로 다시 만든다', () => {
  // given / when / then
  assert.equal(ads.makeText({ paid: false, video: false }, 1000), '1,000포인트로 영상 만들기');
  assert.equal(ads.makeText({ paid: true, video: true }, 1000), '고친 글로 다시 만들기 (무료)');
});
test('상태를 쉬운 말로 보인다', () => {
  assert.equal(ads.stateText({ status: 'DONE', changed: false }), '완성');
  assert.equal(ads.stateText({ status: 'DONE', changed: true }), '고친 글이 있어요');
  assert.equal(ads.stateText({ status: 'QUEUED' }), '영상 만드는 중');
  assert.equal(ads.busy({ status: 'MAKING' }), true);
  assert.equal(ads.busy({ status: 'FAILED' }), false);
});
test('항목이 있는 장면만 줄 칸 세 개를 보이고, 빈 줄은 빼고 저장한다', () => {
  // given
  const list = { kind: 'LIST', big: '제목', items: ['하나'], sub: '' };
  // when
  const keys = ads.fields(list).map(f => f[0]);
  const typed = { big: '새 제목', item0: ' 하나 ', item1: '', item2: '셋', sub: '끝', say: '읽을 말' };
  // then
  assert.deepEqual(keys, ['big', 'item0', 'item1', 'item2', 'sub', 'say']);
  assert.equal(ads.read(list, 'item1'), '');
  assert.deepEqual(ads.written(list, k => typed[k]), { kind: 'LIST', big: '새 제목', items: ['하나', '셋'], sub: '끝', say: '읽을 말' });
  assert.deepEqual(ads.fields({ kind: 'CALL' }).map(f => f[0]), ['big', 'sub', 'say']);
});
