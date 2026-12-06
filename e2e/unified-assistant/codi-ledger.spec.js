const { test } = require('@playwright/test');
const { open, say, choose, expect } = require('./codi-agent-fixture.cjs');

test('given 좁은 모바일 업무 화면 when 장부 조회 후 납부 초안 승인 then 금액과 기록 상태를 기존 채팅에 표시', async ({ page }) => {
  // given
  const state = await open(page, { ledger: true, width: 344 });
  const log = page.locator('#codiWorkLog');

  // when: monthly summary is read-only.
  await say(page, '이번 달 수납과 손익 알려 줘');
  await expect(log).toContainText('수납 50% · 미완납 1건');
  await expect(log).toContainText('순손익 90,000원');
  await expect(page.getByRole('button', { name: '승인하고 기록' })).toHaveCount(0);
  expect(state.rows()).toBe(0);

  await say(page, '민수 12월 수강료 20만 원 납부');
  await choose(page);
  await expect(log).toContainText('김○수 · 2026-12 수강료 납부 200,000원');
  await expect(log).toContainText('승인 전 · 미기록');
  expect(state.rows()).toBe(0);
  await page.getByRole('button', { name: '승인하고 기록', exact: true }).click();

  // then: the only write action is the owner's button, through the isolated work conversation.
  await expect(log).toContainText('승인한 수강료 내역을 기록했습니다.');
  await expect(page.getByRole('button', { name: /수납 삭제|출결 취소|송금|결제 실행/ })).toHaveCount(0);
  expect(state.calls.filter(call => call.action?.type === 'APPROVE')).toHaveLength(1);
  expect(state.rows()).toBe(1);
  expect(state.general).toHaveLength(0);
});
