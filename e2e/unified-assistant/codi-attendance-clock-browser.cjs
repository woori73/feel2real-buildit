// Runs against the disposable MySQL and real Spring app in CodiFirstSetupMySqlTest.
const { chromium, expect } = require('@playwright/test');
const path = require('node:path');
const fs = require('node:fs/promises');

(async () => {
  const root = 'http://127.0.0.1:18176';
  const folder = process.env.SETUP_EVIDENCE;
  const browser = await chromium.launch({executablePath: process.env.CHROMIUM_PATH || '/usr/bin/google-chrome', args: ['--no-sandbox']});
  try {
    const context = await browser.newContext({viewport: {width: 390, height: 844}, locale: 'ko-KR'});
    await context.addCookies([{name:'ACCESS_TOKEN', value:process.env.SETUP_OWNER_TOKEN, url:root}]);
    const page = await context.newPage();
    await page.goto(root + '/codi');
    const input = page.locator('#codiWorkCommand');
    const send = page.getByRole('button', {name:'학원 업무 메시지 보내기',exact:true});
    const approve = page.getByRole('button', {name:'승인하고 기록',exact:true}).last();
    await input.fill('준호 출석');
    await send.click();
    await expect(approve).toBeEnabled();
    await input.fill('3시에 왔어');
    await page.evaluate(() => {
      const log = document.querySelector('#codiWorkLog');
      const send = document.querySelector('#codiWorkSend');
      window.draftLatency = new Promise(resolve => {
        send.addEventListener('click', () => {
          const started = performance.now();
          const observer = new MutationObserver(() => {
            if (log.lastElementChild?.textContent.includes('준○ 15:00 등원 초안입니다.') &&
                log.lastElementChild.querySelector('[data-action=APPROVE]')) {
              observer.disconnect();
              resolve(Math.round(performance.now() - started));
            }
          });
          observer.observe(log, {childList: true, subtree: true});
        }, {once: true});
      });
    });
    await send.click();
    await expect(page.locator('#codiWorkLog').getByText('준○ 15:00 등원 초안입니다.', {exact:true}).last()).toBeVisible();
    const clickToDraftMs = await page.evaluate(() => window.draftLatency);
    await fs.writeFile(path.join(folder,'timing.json'), JSON.stringify({clickToDraftMs, width:390}));
    await page.screenshot({path:path.join(folder,'draft.png')});
    await approve.click();
    await expect(page.getByText('출결을 기록했습니다.',{exact:true})).toBeVisible();
    await page.screenshot({path:path.join(folder,'recorded.png')});
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error.message); process.exitCode = 1; });
