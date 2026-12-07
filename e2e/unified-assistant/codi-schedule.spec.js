const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');
const fs = require('node:fs/promises');
const path = require('node:path');

test('given a daily absence request when the owner approves then show the scheduled report', async({page}, info) => {
  await open(page,{width:390,height:844,agentEngine:true,toolsConnected:true,academyName:'솔빛시연학원 (가명)'});
  let approved = false, delivered = false, release;
  const held = new Promise(resolve => { release = resolve; });
  await page.route('**/api/dashboard/codi-agent/absence-schedule', route => route.fulfill({json: approved ? [{
    time:'09:00',nextRun:delivered?'2026-12-08T09:00:00':'2026-12-07T09:00:00',
    reportedAt:delivered?'2026-12-07T09:00:00':null,absentCount:delivered?2:null
  }] : []}));
  await page.route(url=>url.pathname === '/api/dashboard/codi-agent/conversation', async route => {
    const action = route.request().postDataJSON().action;
    if (!action) await held;
    else { expect(action.type).toBe('APPROVE'); approved = true; }
    await route.fulfill({json:{conversationId:'demo',message:approved?'결석 알림을 예약했어요.':'예약할까요?',
      cards:approved?[]:[{id:'absence',type:'MCP',status:'review_required',summary:'매일 09:00 결석 알림'}]}});
  });
  await say(page,'매일 9시 결석 알려 줘');
  await expect(page.getByRole('progressbar',{name:'코디 작업 진행 중'})).toBeVisible();
  expect(approved).toBe(false);
  release();
  const confirm = page.getByRole('button',{name:'승인하고 기록'});
  await expect(confirm).toBeVisible();
  await expect(page.getByRole('progressbar')).toBeHidden();
  const start = performance.now();
  await confirm.click();
  await expect(page.getByText(/첫 알림을 기다리고 있어요/)).toBeVisible();
  await expect(confirm).toHaveCount(0);
  console.log('approval to saved schedule (ms)', Math.round(performance.now()-start));
  delivered = true;
  const returned = performance.now();
  await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
  const report = page.getByRole('status').filter({hasText:'결석 2명'});
  await expect(report).toContainText('다음 알림 2026-12-08 09:00');
  console.log('return to scheduled report (ms)', Math.round(performance.now()-returned));
  const image = await page.screenshot();
  await info.attach('예약 결과', {body:image,contentType:'image/png'});
  if (process.env.CODI_CAPTURE_DIR) await fs.writeFile(path.join(process.env.CODI_CAPTURE_DIR,'absence-schedule-390.png'),image);
});
