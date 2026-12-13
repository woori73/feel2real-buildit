const {test, expect} = require('@playwright/test');
const {open, say} = require('./codi-agent-fixture.cjs');

test('given 빈 대화 when 휴강 안내문을 요청하고 다시 열면 then 안내문 카드만 복원한다', async ({page}, info) => {
  const heading = '내일 휴강 안내';
  const body = '안녕하세요. 내일은 수업을 쉽니다.\n다음 수업은 예정대로 진행합니다.';
  let greetings = 0;
  page.on('request', req => { if (req.url().endsWith('/greeting')) greetings++; });
  const session = await open(page, {width:390, height:844, agentEngine:true, toolsConnected:true,
    academyName:'가명 시험 학원', notice:true, noticeSummary:heading+'\n'+body});
  await expect(page.getByLabel('코디의 오늘 안내')).toBeVisible();
  await expect(page.getByLabel('추천하는 일')).toHaveCount(0); // 첫 화면에 일 목록 타일 없음(화면 통일 2026-12-11)
  await say(page,'내일 휴강 안내문');
  const card = page.getByLabel('코디 업무 확인');
  for (const restored of [false,true]) {
    if (restored) await page.reload();
    await expect(card.locator('strong')).toHaveText(heading);
    await expect(card.locator('.codi-notice-preview')).toHaveText(heading+'\n'+body);
    await expect(card.getByRole('button',{name:'승인하고 저장'})).toBeEnabled();
    const log = page.locator('#codiWorkLog');
    await expect(log).not.toContainText(/save_parent_notice_draft|requestId|[{}]|\\n|오늘 출결 보여 줘|정부 지원 공고/);
    await expect(page.getByLabel('코디의 오늘 안내')).toHaveCount(0);
    await expect(page.getByLabel('추천하는 일')).toHaveCount(0);
    if (!restored) {
      const path = info.outputPath('codi-390.png');
      await page.screenshot({path});
      await info.attach('코디 가명 자료 390px', {path,contentType:'image/png'});
    }
  }
  expect(greetings).toBe(1);
  expect(session.rows()).toBe(0);
});
