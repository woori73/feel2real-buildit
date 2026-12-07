const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test('given 긴 문안과 가상 학생 46 when 다섯 번 수정하고 사진을 먼저 보낼 때 then 학생부 기록은 승인 버튼에서만', async ({page}, testInfo) => {
  await open(page, {width:390, height:780, academyName:'연습 학원'});
  const token = '726fb77c-7a48-479b-b1cf-cbbc247fc680';
  const first = '금요일 수업은 오후 네 시입니다. '.repeat(100).slice(0,1500);
  let edits = 0, records = 0;
  const captures = [];
  await page.route('**/api/dashboard/codi-agent/conversation', async route => {
    const req = route.request();
    let message, cards = [];
    if (req.headers()['content-type'].includes('multipart/form-data')) {
      expect(req.postDataBuffer().toString('latin1')).not.toContain('secret-name');
      message = '무엇을 할까요? 사진 설명, 문서 요약, 학생부 채점을 할 수 있어요.';
    } else {
      const data = req.postDataJSON();
      if (data.action?.type === 'APPROVE') { records++; message = '승인한 채점을 학생부에 저장했습니다.'; }
      else if (data.message.includes('채점')) {
        message = '승인 전 · 아직 기록하지 않았습니다.';
        cards = [{id:'synthetic-46', type:'GRADING', status:'review_required', summary:'가○ 학생 · 영어\n확인 필요 · 2번 문법', choices:[]}];
      } else if (data.message === first) message = '금요일 오후 네 시에 수업을 시작합니다.';
      else { edits++; message = edits + '차 수정 · 금요일 오후 네 시 수업입니다.'; }
    }
    await route.fulfill({json:{conversationId:token,message,cards}});
  });
  async function capture(name) {
    const path = testInfo.outputPath(name + '.png');
    await page.screenshot({path});
    await testInfo.attach(name,{path,contentType:'image/png'});
    captures.push(name);
  }
  await expect(page.locator('#codiWorkCommand')).toHaveAttribute('maxlength','10000');
  await say(page,first);
  await expect(page.getByText('금요일 오후 네 시에 수업을 시작합니다.',{exact:true})).toBeVisible();
  await capture('long-copy');
  for (let i=1;i<=5;i++) {
    await say(page,'처음 안내의 시간을 살려서 다시 다듬어 줘');
    await expect(page.getByText(i+'차 수정 · 금요일 오후 네 시 수업입니다.',{exact:true})).toBeVisible();
  }
  await capture('five-edits');
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiPhotoInput').setInputFiles({name:'secret-name.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR4nGP8//8/AwMDEwMDAwMDAwAkBgMB/DXemwAAAABJRU5ErkJggg==', 'base64')});
  await page.locator('#codiWorkSend').click();
  await expect(page.getByText(/무엇을 할까요/)).toBeVisible();
  await say(page,'가상 학생 채점해서 저장');
  await expect(page.locator('[data-card="synthetic-46"]')).toBeVisible();
  expect(records).toBe(0);
  await capture('grade-review');
  await page.locator('[data-action="APPROVE"]').click();
  await expect(page.getByText('승인한 채점을 학생부에 저장했습니다.',{exact:true})).toBeVisible();
  expect(records).toBe(1);
  expect(captures).toHaveLength(3);
});
