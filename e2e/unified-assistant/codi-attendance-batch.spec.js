const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

for (const width of [360, 390]) {
  test(`given ${width}px when 묶음 출결을 승인하고 취소하면 then 카드 한 장에서 선택한 학생만 처리한다`, async ({ page }, testInfo) => {
    // given: only the server response is mocked. The app renders the real conversation and submits real button actions.
    await open(page, { width, academyName: '새봄 시험 학원' });
    const rows = ['민○', '지○', '하○', '수○'].map((displayName, i) => ({
      displayName, grade: 2, studentId: i + 1, occurredAt: '2026-12-06T09:30',
      eventType: i === 2 ? 'ABSENT' : 'CHECK_IN', recorded: i === 3
    }));
    const actions = [];
    await page.route('**/api/dashboard/codi-agent/conversation', async route => {
      const { action } = route.request().postDataJSON();
      if (action) actions.push(action);
      const status = !action ? 'review_required' : action.type !== 'UNDO' ? 'completed' : action.choiceId ? 'partially_cancelled' : 'cancelled';
      const message = !action ? '승인 전 · 아직 기록하지 않았습니다.' : status === 'completed' ? '2명 기록했습니다.' : status === 'partially_cancelled' ? '선택한 학생 기록을 취소했습니다. 남은 기록 1명' : '2명 기록을 모두 취소했습니다.';
      await route.fulfill({ json: { conversationId: '51a4b81e-9ea4-494e-9e12-c0564fdc6ae2', message,
        cards: [{ id: 'batch', type: 'ATTENDANCE_BATCH', status, summary: !action ? '묶음 출결' : message,
          rows: !action ? rows : status === 'partially_cancelled' ? [rows[2]] : [rows[0], rows[2]], undoable: ['completed', 'partially_cancelled'].includes(status) }] } });
    });
    const card = page.locator('[data-card="batch"]');
    async function screenshot(stage) {
      await card.scrollIntoViewIfNeeded();
      expect(await card.evaluate(el => el.scrollWidth <= el.clientWidth && el.getBoundingClientRect().right <= innerWidth)).toBe(true);
      await testInfo.attach(`batch-${width}-${stage}`, { body: await page.screenshot(), contentType: 'image/png' });
    }
    // when
    await say(page, '민수, 지우, 수아 출석하고 하늘은 결석');
    await expect(card).toHaveCount(1);
    await expect(card.getByText('출석 · 이미 기록됨')).toBeVisible();
    await card.getByRole('checkbox', { name: '지○ 기록에 포함' }).uncheck();
    await screenshot('draft');
    await card.getByRole('button', { name: '모두 기록 승인' }).click();
    await expect(card.getByText('2명 기록했습니다.')).toBeVisible();
    await screenshot('approved');
    if (width === 390) {
      await card.getByLabel('출결 취소 대상').selectOption('1');
      await card.getByRole('button', { name: '이 학생 취소' }).click();
      await expect(card.getByText(/남은 기록 1명/)).toBeVisible();
      await expect(card.locator('tbody tr')).toHaveCount(1);
    }
    await card.getByRole('button', { name: '모두 취소' }).click();
    // then
    await expect(card.getByText('취소됨 · 원본 기록 보존')).toBeVisible();
    await screenshot('undone');
    const expected = [{ type: 'APPROVE', cardId: 'batch', excluded: [2] }];
    if (width === 390) expected.push({ type: 'UNDO', choiceId: '1', cardId: 'batch' });
    expect(actions).toEqual([...expected, { type: 'UNDO', cardId: 'batch' }]);
    await expect(card.getByRole('button')).toHaveCount(0);
  });
}
