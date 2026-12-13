const { test } = require('@playwright/test');
const { open, say, expect } = require('./codi-agent-fixture.cjs');

test('given 휴대폰 단추 누르기 승인 카드 when 카드가 뜨면 then 「눌러도 돼요」·「취소」만 보이고 기록·미기록 말이 없다', async ({ page }) => {
  // given
  const state = await open(page, { phoneCard: { id: 'tap-1', type: 'PHONE_TAP', summary: '「녹화 시작」 누를까요? 사람 확인이 필요해요.',
    choices: [], status: 'review_required' } });
  // when
  await say(page, '화면 녹화 시작해 줘');
  // then
  const box = page.locator('#codiWorkLog');
  await expect(page.getByRole('button', { name: '눌러도 돼요', exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: '취소', exact: true })).toBeVisible();
  await expect(box).toContainText('휴대폰에서 누르기 전이에요');
  await expect(box).not.toContainText('미기록');
  await expect(page.getByRole('button', { name: '승인하고 기록', exact: true })).toHaveCount(0);
  await page.getByRole('button', { name: '눌러도 돼요', exact: true }).click();
  await expect.poll(() => state.calls.at(-1)?.action?.type).toBe('APPROVE');
});
