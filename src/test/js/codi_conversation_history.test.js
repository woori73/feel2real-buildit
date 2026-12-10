const { test } = require('node:test');
const assert = require('node:assert/strict');
const history = require('../../main/resources/static/js/codi_conversation_history.js');
const { dayLabel, deleteUrl, confirmText, KEEP_NOTE } = history;

test('given 한국 날짜 when 목록 이름을 만들면 then 월·일로 보인다', () => {
  // given / when / then
  assert.equal(dayLabel('2026-12-09'), '12월 9일');
  assert.equal(dayLabel('잘못된 값'), '');
});

test('given 하루 또는 전체 when 삭제 주소를 만들면 then 날짜 형식만 허용한다', () => {
  // given / when / then
  assert.equal(deleteUrl('2026-12-09'), '/api/dashboard/codi-agent/conversations/2026-12-09');
  assert.equal(deleteUrl(null), '/api/dashboard/codi-agent/conversations');
  assert.throws(() => deleteUrl('../memories'));
});

test('given 삭제 확인 when 묻는 글을 만들면 then 승인된 기록·기억은 남는다고 알린다', () => {
  // given / when
  const one = confirmText('2026-12-09'), all = confirmText(null);
  // then
  assert.match(one, /^12월 9일 대화를 지울까요\?/);
  assert.match(all, /^대화를 모두 지울까요\?/);
  for (const text of [one, all]) assert.ok(text.includes(KEEP_NOTE));
  assert.equal(KEEP_NOTE, '대화만 지워지고 승인된 기록·기억은 남습니다');
});

test('given 「데이터와 개인 정보」의 지난 대화 링크 when 주소 끝을 보면 then #history 일 때만 지난 대화를 연다', () => {
  // given
  const hashes = ['#history', '', '#meeting-3', '#History'];
  // when
  const opens = hashes.map(h => history.opensFromHash(h));
  // then
  assert.deepEqual(opens, [true, false, false, false]);
});
