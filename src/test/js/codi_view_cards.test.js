const { test } = require('node:test');
const assert = require('node:assert/strict');
const { productionSummary } = require('../../main/resources/static/js/codi_view_cards.js');

test('given 문제제작 2건이 모두 완료 when 요약하면 then 한 줄로 접는다', () => {
  // given
  const rows = [{ label:'완료', value:2 }];
  // when
  const info = productionSummary(rows);
  // then
  assert.equal(info.headline, '문제제작 2건 모두 완료');
  assert.equal(info.collapsed, true);
  assert.deepEqual(info.steps, []);
});

test('given 완료 7 · 실패 3 when 요약하면 then 무엇의 숫자인지와 실패를 어떻게 할지 말한다', () => {
  // given
  const rows = [{ label:'완료', value:7 }, { label:'실패', value:3 },
    { label:'실패한 작업', value:null, detail:'직보 · 가명고 1학년 기말 · 이유: 기출 자료 없음' }];
  // when
  const info = productionSummary(rows);
  // then
  assert.equal(info.headline, '최근 맡긴 문제제작 10건: 완료 7건 · 실패 3건');
  assert.equal(info.collapsed, false);
  assert.match(info.steps.join('\n'), /완료된 7건은 「결과 보기」/);
  assert.match(info.steps.join('\n'), /실패한 3건은 아래 이유를 보고 고쳐서 다시 맡기면/);
  assert.deepEqual(info.failures, ['직보 · 가명고 1학년 기말 · 이유: 기출 자료 없음']);
});

test('given 진행 중 작업 when 요약하면 then 진행 중 건수를 세고 접지 않는다', () => {
  // given
  const rows = [{ label:'제작 중', value:1 }, { label:'완료', value:1 }];
  // when
  const info = productionSummary(rows);
  // then
  assert.equal(info.open, 1);
  assert.equal(info.collapsed, false);
});

test('given 빈 대기열 when 요약하면 then 진행 중인 제작이 없다고 말한다', () => {
  // given / when
  const info = productionSummary([]);
  // then
  assert.equal(info.headline, '진행 중인 문제제작이 없어요.');
  assert.equal(info.collapsed, false);
});

test('given 이유 줄이 없는 지난 대화의 카드(완료 7 · 실패 3) when 요약하면 then 이유를 어디서 보는지 말한다', () => {
  // given
  const rows = [{ label:'완료', value:7 }, { label:'실패', value:3 }];
  // when
  const info = productionSummary(rows);
  // then
  assert.match(info.steps.join('\n'), /실패한 3건의 이유는 「결과 보기」에서 확인하고 다시 맡기면/);
  assert.deepEqual(info.failures, []);
});
