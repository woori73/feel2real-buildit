const { test } = require('@playwright/test');
const { open, choose, expect } = require('./codi-agent-fixture.cjs');

test('given 가명 답안 사진 when 학원 업무에서 첨부·후보 선택·승인 then 승인 전 0건·학생부 1건', async ({ page }) => {
  // given
  const state = await open(page, { grading:true, width:320, height:640 });
  const upload = { name:'private-student.png', mimeType:'image/png',
    buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jA8sAAAAASUVORK5CYII=', 'base64') };
  await page.locator('#codiPhotoToggle').click();
  const composer = page.locator('#codiWorkCommand');
  await composer.fill('김민수 채점');
  await page.locator('#codiPhotoInput').setInputFiles([upload, upload]);
  await expect(page.locator('#codiPhotoList')).toContainText('2.');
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
  await page.locator('#codiGeneralTab').click();
  await expect(page.locator('#codiPhotoToggle')).toBeHidden();
  await page.locator('#codiCommand').fill('일반 질문');
  await page.locator('#codiSend').click();
  await expect.poll(() => state.general.length).toBe(1);
  expect(JSON.stringify(state.general[0])).not.toMatch(/채점|김민수|image/);
  await page.locator('#codiWorkTab').click();
  await page.getByRole('button', { name:'승인하고 저장' }).click();
  await expect(page.locator('#codiWorkLog')).toContainText('학생부에 저장했습니다');
  expect(state.rows()).toBe(1);
});
