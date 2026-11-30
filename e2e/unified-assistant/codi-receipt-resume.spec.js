const { test } = require('@playwright/test');
const { open,say,expect } = require('./codi-agent-fixture.cjs');

async function completed(page) {
  const state = await open(page,{ single:true });
  await say(page,'민수 결석');
  await page.getByRole('button',{ name:'승인하고 기록',exact:true }).click();
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toBeVisible();
  return state;
}
async function visibility(page, hidden) {
  await page.evaluate(value => {
    Object.defineProperty(document,'hidden',{ configurable:true,get:() => value });
    document.dispatchEvent(new Event('visibilitychange'));
  },hidden);
}

test('given confirmed attendance when app resumes with same identity then undo is restored without automatic writes', async ({ page }) => {
  const state = await completed(page);
  await page.locator('#codiWorkCommand').fill('아직 보내지 않은 개인 메시지');
  await visibility(page,true);
  await expect(page.locator('#codiWorkLog')).toBeEmpty();
  await expect(page.locator('#codiWorkSend')).toBeDisabled();
  // Authentication must finish before the old receipt is exposed again.
  let release;
  const held = new Promise(resolve => { release = resolve; });
  await page.route('**/api/auth/me',async route => { await held; await route.fulfill({ json:{ userId:7,role:'TUTOR' } }); });
  await visibility(page,false);
  await expect(page.locator('#codiWorkLog')).toBeEmpty();
  expect(state.calls).toHaveLength(2);
  release();
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toBeVisible();
  await expect(page.locator('#codiWorkCommand')).toHaveValue('');
  await expect(page.locator('#codiWorkLog')).not.toContainText('아직 보내지 않은');
  expect(state.calls).toHaveLength(2);
  await page.getByRole('button',{ name:'10분 내 출결 취소' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('취소됨 · 원본 기록 보존');
  expect(state.calls[2]).toMatchObject({ conversationId:state.calls[1].conversationId,action:{ type:'UNDO',cardId:'draft-one' } });
  expect(state.rows()).toBe(1); expect(state.cancelled()).toBe(true);
  await visibility(page,true); await visibility(page,false);
  await expect(page.locator('#codiChat')).not.toHaveClass(/checking/);
  await expect(page.getByRole('button',{ name:'10분 내 출결 취소' })).toHaveCount(0);
});

test('given confirmed attendance when a different account resumes then the previous receipt stays erased', async ({ page }) => {
  const state = await completed(page);
  await visibility(page,true);
  await page.route('**/api/auth/me',route => route.fulfill({ json:{ userId:8,role:'TUTOR' } }));
  await visibility(page,false);
  await expect(page.locator('#codiChat')).not.toHaveClass(/checking/);
  await expect(page.locator('#codiWorkLog')).toBeEmpty();
  await page.route('**/api/auth/me',route => route.fulfill({ json:{ userId:7,role:'TUTOR' } }));
  await visibility(page,true); await visibility(page,false);
  await expect(page.locator('#codiChat')).not.toHaveClass(/checking/);
  await expect(page.locator('#codiWorkLog')).toBeEmpty();
  expect(state.calls).toHaveLength(2);
});

test('given confirmed attendance when account access is rejected then later login cannot revive its receipt', async ({ page }) => {
  const state = await completed(page);
  await visibility(page,true);
  await page.route('**/api/auth/me',route => route.fulfill({ status:403,json:{} }));
  await visibility(page,false);
  await expect(page.locator('#codiStatus')).toContainText('학원 계정으로 로그인');
  await page.route('**/api/auth/me',route => route.fulfill({ json:{ userId:7,role:'TUTOR' } }));
  await visibility(page,true); await visibility(page,false);
  await expect(page.locator('#codiChat')).not.toHaveClass(/checking/);
  await expect(page.locator('#codiWorkLog')).toBeEmpty();
  expect(state.calls).toHaveLength(2);
});
