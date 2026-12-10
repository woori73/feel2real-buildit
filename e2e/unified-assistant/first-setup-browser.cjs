// Runs against the isolated Spring/MySQL instance started by CodiFirstSetupMySqlTest.
const {chromium, expect} = require('@playwright/test');
const path = require('node:path');
const root = 'http://127.0.0.1:18176';
const folder = process.env.SETUP_EVIDENCE;
(async () => {
  const browser = await chromium.launch({executablePath:process.env.CHROMIUM_PATH || '/usr/bin/google-chrome', args:['--no-sandbox']});
  try {
    const context = await browser.newContext({viewport:{width:440,height:940}, locale:'ko-KR'});
    await context.addCookies([{name:'ACCESS_TOKEN', value:process.env.SETUP_OWNER_TOKEN, url:root}]);
    const page = await context.newPage();
    const click = name => page.getByRole('button',{name, exact:true}).click();
    const shot = name => page.screenshot({path:path.join(folder,name+'.png'), fullPage:true});
    await page.goto(root+'/codi');
    await expect(page.getByLabel('학원 이름')).toHaveValue('새봄 영어교실');
    await shot('1-academy');
    // Both the setup view and the conversation are served at /codi. Wait for the new document.
    await Promise.all([page.waitForEvent('framenavigated', {
      predicate: frame => frame === page.mainFrame() && frame.url() === root + '/codi'
    }), click('나중에')]);
    const settingsLink = page.locator('a.codi-setup-badge[href="/codi/setup"]');
    await expect(settingsLink).toHaveCount(1);
    await page.goto(root + await settingsLink.getAttribute('href'));
    // The initial profile response fills the form. Wait for it before entering bank details.
    await expect(page.getByLabel('학원 이름')).toHaveValue('새봄 영어교실');
    const [profileSaved] = await Promise.all([
      page.waitForResponse(response => response.url() === root + '/api/dashboard/codi-setup/profile'
          && response.request().method() === 'PUT'),
      click('저장하고 다음')
    ]);
    expect(profileSaved.ok()).toBeTruthy();
    await expect(page.getByLabel('반 이름')).toBeVisible();
    await page.getByRole('button', {name:'학원 정보', exact:true}).click();
    await page.getByLabel('은행', {exact:true}).fill('시험은행');
    await page.getByLabel('새 계좌번호').fill('0'.repeat(6) + '5678');
    await page.getByLabel('예금주').fill('새봄 영어교실');
    await page.getByLabel('현재 비밀번호').fill(process.env.SETUP_TEST_PASSWORD);
    await click('수납 계좌 변경 요청');
    await expect(page.locator('#pendingBillingAccount')).toContainText('적용 대기 · 시험은행 · ****5678');
    await expect(page.locator('#billingAccountNotice')).toContainText('수납 계좌 변경 요청 알림');
    await expect(page.getByLabel('새 계좌번호')).toHaveValue('');
    await expect(page.getByLabel('현재 비밀번호')).toHaveValue('');
    await page.getByRole('button', {name:'반', exact:true}).click();
    await page.getByLabel('반 이름').fill('기초반');
    await page.getByLabel('월',{exact:true}).check();
    await page.getByLabel('시작 시각').fill('16:00'); await page.getByLabel('종료 시각').fill('17:00');
    await click('반 저장'); await expect(page.locator('#classList')).toContainText('기초반');
    await click('학생 명단으로');
    async function filePreview() {
      await page.locator('#file').setInputFiles(path.join(folder,'synthetic.xlsx'));
      await page.locator('#mapping select[data-key=name]').selectOption('0');
      await click('표에 적용'); await click('미리보기');
    }
    await filePreview();
    await expect(page.locator('#totals')).toHaveText('새 학생 2명 · 이미 등록 0명 · 확인 필요 1명');
    await shot('3-students');
    await click('등록'); await expect(page.locator('#studentCount')).toHaveText('2명');
    await filePreview();
    await expect(page.locator('#totals')).toHaveText('새 학생 0명 · 이미 등록 2명 · 확인 필요 1명');
    const info = await (await context.request.get(root+'/api/dashboard/codi-setup')).json();
    expect(info.recentImportId).toBeTruthy();
    const cid=info.classes[0].classId, sid=info.students[0].id;
    const deletion = await context.request.delete(root+'/api/dashboard/codi-setup/classes/'+cid,{headers:{Origin:root}});
    expect(deletion.status()).toBe(409); expect(await deletion.text()).toContain('학생을 먼저 옮겨 주세요');
    const other = await browser.newContext();
    await other.addCookies([{name:'ACCESS_TOKEN',value:process.env.SETUP_OTHER_TOKEN,url:root}]);
    const foreign = await other.request.post(root+'/api/dashboard/codi-setup/students/'+sid+'/withdraw',{headers:{Origin:root}});
    expect(foreign.status()).toBe(403); await other.close();
    await page.getByText('연습생',{exact:true}).click();
    page.once('dialog',d=>d.accept());
    await click('퇴원 처리'); await expect(page.locator('#studentCount')).toHaveText('1명');
    await click('퇴원생 정리');
    await expect(page.locator('#withdrawnTotals')).toHaveText('묶음에서 제외할 퇴원생이 없습니다.');
    await expect(page.locator('#confirmWithdrawn')).toBeHidden();
    await click('닫기');
    await click('세팅 완료'); await expect(page.locator('#step4')).toBeVisible(); await shot('4-complete');
    await Promise.all([page.waitForURL(root+'/codi'), page.getByRole('link',{name:'업무 화면으로'}).click()]);
    await page.getByRole('button',{name:'메뉴 열기'}).click();
    // 세팅을 다 마치면 메뉴의 「세팅 n/3」 배지는 사라진다.
    await expect(page.getByRole('link',{name:/세팅 \d\/3/})).toHaveCount(0);
    await page.keyboard.press('Escape'); await expect(page.locator('#codiDrawer')).toBeHidden();
    const connection = page.getByRole('button', {name:'연결하기',exact:true});
    await expect(connection).toBeVisible();
    const [consent] = await Promise.all([
      page.waitForResponse(response => response.url() === root + '/codi/agent/connect'
          && response.request().method() === 'POST'),
      connection.click()
    ]);
    expect(consent.ok(), 'F2R 연결 HTTP ' + consent.status()).toBeTruthy();
    await expect(connection).toBeHidden();
    await page.locator('#codiWorkCommand').fill('호준 출석');
    await page.getByRole('button',{name:'학원 업무 메시지 보내기',exact:true}).click();
    await expect(page.getByRole('button',{name:'승인하고 기록',exact:true})).toBeVisible();
  } finally { await browser.close(); }
})().catch(e => { console.error(e); process.exitCode=1; });
