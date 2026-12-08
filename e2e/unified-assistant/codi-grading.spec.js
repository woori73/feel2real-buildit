const { test } = require('@playwright/test');
const { open, choose, expect } = require('./codi-agent-fixture.cjs');

test('given 가명 답안 사진 when 학원 업무에서 첨부·후보 선택·승인 then 승인 전 0건·학생부 1건', async ({ page }) => {
  // given
  const state = await open(page, { grading:true, width:320, height:640 });
  const upload = { name:'private-student.png', mimeType:'image/png',
    buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR4nGP8//8/AwMDEwMDAwMDAwAkBgMB/DXemwAAAABJRU5ErkJggg==', 'base64') };
  await page.locator('#codiPhotoToggle').click();
  const composer = page.locator('#codiWorkCommand');
  await composer.fill('김민수 채점');
  await page.locator('#codiPhotoInput').setInputFiles([upload, upload]);
  await expect(page.locator('#codiPhotoList')).toContainText('첨부 2');
  await expect(page.locator('#codiWorkSend')).toBeEnabled();
  expect(state.calls).toHaveLength(0);

  // when
  await page.locator('#codiWorkSend').click();
  await choose(page);
  await expect(page.locator('#codiWorkLog')).toContainText('2번 · 문법 · 주어·동사 불일치');

  // then
  const multipart = state.calls[0].multipart;
  expect(multipart).toContain('name="photos"');
  expect(multipart).toContain('김민수 채점');
  expect(multipart).not.toContain('private-student.png');
  expect(state.rows()).toBe(0);
  await expect(page.locator('#codiWorkLog')).not.toContainText('김민수');
  await expect(page.locator('#codiGeneralComposer')).toBeHidden();
  expect(state.general).toHaveLength(0);
  await page.getByRole('button', { name:'승인하고 저장' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('학생부에 저장했습니다');
  expect(state.rows()).toBe(1);
});

test('given 큰 가상 사진과 모델 응답 when 전송 then 긴 변 2000px와 원장용 답변 표시', async ({page}) => {
  await open(page,{width:390});
  let width;
  await page.route('**/api/dashboard/codi-agent/conversation', async route => {
    const request = route.request();
    const form = await new Response(request.postDataBuffer(), {headers:{'content-type':request.headers()['content-type']}}).formData();
    const uploaded = form.get('photos');
    width = await page.evaluate(async raw => {
      const bitmap = await createImageBitmap(new Blob([Uint8Array.from(raw)]));
      try { return bitmap.width; } finally { bitmap.close(); }
    }, Array.from(new Uint8Array(await uploaded.arrayBuffer())));
    return route.fulfill({json:{conversationId:'test',message:'확인 필요',model:'claude-sonnet-5-5',cards:[]}});
  });
  const generated = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width=2400; canvas.height=200;
    return canvas.toDataURL('image/png').split(',')[1];
  });
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiPhotoInput').setInputFiles({name:'test.png',mimeType:'image/png',buffer:Buffer.from(generated,'base64')});
  await page.locator('#codiWorkSend').click();
  await expect(page.getByText('확인 필요',{exact:true})).toBeVisible();
  await expect(page.getByText('답한 모델 · claude-sonnet-5-5')).toBeHidden();
  expect(width).toBe(2000);
});
