const test = require('node:test');
const assert = require('node:assert/strict');
const page = require('../../main/resources/static/js/ledger_collect.js');

test('given 미리보기 결과 when 숫자 줄 만들기 then 취소를 뺀 합계와 새 거래·뺄 거래를 보여 준다', () => {
  // given
  const preview = { from: '2026-12-11', to: '2026-12-24', count: 5, approvedTotal: 1200000, canceledTotal: 200000,
    netTotal: 1000000, newCount: 3, existingCount: 2 };
  // when
  const rows = Object.fromEntries(page.numbers(preview));
  // then
  assert.equal(rows['합계'], '1,000,000원');
  assert.equal(rows['새로 넣을 거래'], '3건');
  assert.equal(rows['이미 있어 뺄 거래'], '2건');
});

test('given 저장 결과 when 안내 문장 then 넣은 건수와 실패 건수를 숨기지 않는다', () => {
  // given / when / then
  assert.equal(page.savedText({ saved: 3, existing: 2, errors: 1 }),
    '장부에 3건을 넣었어요. 이미 있던 2건은 뺐어요. 1건은 넣지 못해 확인이 필요해요.');
  assert.equal(page.savedText({ saved: 0, existing: 0, errors: 0 }), '새로 넣을 거래가 없었어요.');
});

test('given 마지막 거래일 유무 when 첫 줄 then 그대로 알려 준다', () => {
  // given / when / then
  assert.equal(page.latestText({ latest: '2026-12-11' }), '장부에 12월 11일 거래까지 들어 있어요.');
  assert.equal(page.latestText({ latest: null }), '아직 넣은 카드매출이 없어요.');
});

test('given 서버 오류 when 읽기 then 400 이유는 그대로, 나머지는 짧은 안내로 알린다', async () => {
  // given
  const reply = (status, text) => ({ ok: false, status, text: async () => text });
  // when / then
  await assert.rejects(page.read(reply(400, '머리글을 찾지 못했습니다.')), /머리글을 찾지 못했습니다/);
  await assert.rejects(page.read(reply(500, '<html>')), /잠시 뒤 다시/);
  await assert.rejects(page.read(reply(403, '')), /다시 로그인/);
});
