const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');
const fs = require('node:fs/promises');
const path = require('node:path');

test('given a reviewed homepage draft when the owner previews and approves then publish once', async ({page}, info) => {
  await open(page, {width:390, height:844, academyName:'가명 달빛학원'});
  const approvals = [];
  await page.route('**/api/dashboard/codi-agent/conversation', route => {
    const action = route.request().postDataJSON().action;
    if (action) approvals.push(action);
    return route.fulfill({json:{conversationId:'homepage-demo',
      message:action ? '승인한 작업본을 학원 홈페이지에 게시했습니다.' : '작업본을 확인해 주세요.',
      cards:action ? [] : [{id:'draft-4',type:'HOMEPAGE_PUBLISH',status:'review_required',summary:'홈페이지 작업본 4 게시 · 학원 소개'}]}});
  });
  const start = performance.now();
  await say(page,'우리 학원 홈페이지 게시해 줘');
  const button = page.getByRole('button',{name:'홈페이지 게시',exact:true});
  await expect(button).toBeVisible();
  const cardMs = Math.round(performance.now()-start);
  await expect(page.getByRole('link',{name:'작업본 미리보기'})).toHaveAttribute('href','/tutor/academy/preview');
  expect(approvals).toHaveLength(0);
  const screen = await page.screenshot();
  await info.attach('390px 게시 전 카드',{body:screen,contentType:'image/png'});
  const confirm = performance.now();
  await button.click();
  await expect(page.getByText('승인한 작업본을 학원 홈페이지에 게시했습니다.',{exact:true})).toBeVisible();
  const receiptMs = Math.round(performance.now()-confirm);
  expect(approvals).toHaveLength(1);
  expect(approvals[0]).toMatchObject({type:'APPROVE',cardId:'draft-4'});
  console.log('390px fixture', {cardMs,receiptMs});
  if (process.env.CODI_CAPTURE_DIR) {
    await fs.writeFile(path.join(process.env.CODI_CAPTURE_DIR,'homepage-card.png'),screen);
    if (page.video()) {
      const video = page.video();
      await page.context().close();
      await video.saveAs(path.join(process.env.CODI_CAPTURE_DIR,'homepage-card.webm'));
    }
  }
});
