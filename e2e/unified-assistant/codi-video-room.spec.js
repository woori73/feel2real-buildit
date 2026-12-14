// 코디 대화에서 영상을 비서방으로(원장 실사용 2026-12-14, 폴드6): 「동영상」 칸으로 고른 영상은 모델에 보내지 않고
// 「이 영상을 비서방에 올릴까요?」 카드 → 올리기(진행률) → 나누기 → 결과 한 줄. 코디가 띄운 카드(ROOM_VIDEO_UPLOAD)는 [동영상 고르기]부터. 가명 자료만.
const { test, expect } = require('@playwright/test');
const { open, say } = require('./codi-agent-fixture.cjs');

test.use({ isMobile: true, hasTouch: true });
const API = '**/api/dashboard/codi-agent/assistant-rooms';
const rooms = [{ roomId: 4, title: '가명 겨울 특강', status: 'OPEN', updatedAt: '2026-12-14T10:00+09:00' },
  { roomId: 2, title: '가명 닫힌 방', status: 'CLOSED', updatedAt: '2026-12-13T10:00+09:00' }];
const video = { name: '20261214_101010.mp4', mimeType: 'video/mp4', buffer: Buffer.alloc(2048, 1) };

async function roomRoutes(page, seen, { splitStatus = 200 } = {}) {
  await page.route(API, route => route.fulfill({ json: rooms }));
  await page.route(API + '/4/posts', route => {
    seen.push('post:' + (route.request().headers()['content-type'] || '').split(';')[0]);
    return route.fulfill({ json: { postId: 31, body: '', attachments: [{ attachmentId: 77, filename: video.name, contentType: 'video/mp4', byteSize: 2048, available: true }] } });
  });
  await page.route(API + '/4/attachments/77/split', route => {
    seen.push('split:' + route.request().postData());
    return splitStatus === 200 ? route.fulfill({ json: { filename: video.name, parts: 6, targetMb: 30, posts: [] } })
      : route.fulfill({ status: splitStatus, json: {} });
  });
}

test('대화 「동영상」으로 고른 영상은 모델에 가지 않고 비서방 카드로 올라간다', async ({ page }) => {
  const fixture = await open(page, { width: 390, height: 844 });
  const seen = [];
  await roomRoutes(page, seen);
  await page.locator('#codiPhotoToggle').click();
  await expect(page.locator('#codiGradingPhotos')).toContainText(/카메라[\s\S]*사진[\s\S]*파일[\s\S]*동영상/);
  await expect(page.locator('#codiVideoInput')).toHaveAttribute('accept', 'video/*');
  await page.locator('#codiVideoInput').setInputFiles([video]);

  const card = page.locator('.codi-video-room');
  await expect(card).toContainText('이 영상을 비서방에 올릴까요?');
  await expect(card).toContainText(video.name);
  await expect(card.locator('select')).toHaveValue('4');
  await expect(card.getByRole('checkbox')).not.toBeChecked();
  await expect(page.locator('#codiPhotoList li')).toHaveCount(0);

  await card.getByRole('checkbox').check();
  await card.getByRole('button', { name: '올리기', exact: true }).click();
  await expect(card).toContainText('비서방 「가명 겨울 특강」에 올렸어요 · 6조각으로 나눴어요');
  await expect(card).toHaveAttribute('data-state', 'done');
  expect(seen).toEqual(['post:multipart/form-data', 'split:{"targetMb":30}']);
  expect(fixture.calls.length).toBe(0);
  await expect(card.getByRole('button', { name: '비서방 열기' })).toBeVisible();
});

test('나누기가 바쁘면(503) 올린 것은 두고 다시 시도로 나누기만 한다', async ({ page }) => {
  await open(page, { width: 390, height: 844 });
  const seen = [];
  await roomRoutes(page, seen, { splitStatus: 503 });
  await page.locator('#codiPhotoToggle').click();
  await page.locator('#codiVideoInput').setInputFiles([video]);
  const card = page.locator('.codi-video-room');
  await card.getByRole('checkbox').check();
  await card.getByRole('button', { name: '올리기', exact: true }).click();
  await expect(card).toContainText('영상은 올렸어요. 나누기가 지금 바빠요');
  await expect(card.getByRole('button', { name: '다시 시도' })).toBeVisible();
  await card.getByRole('button', { name: '다시 시도' }).click();
  await expect.poll(() => seen.filter(s => s.startsWith('post:')).length).toBe(1);
  await expect.poll(() => seen.filter(s => s.startsWith('split:')).length).toBe(2);
});

test('코디가 띄운 비서방 카드는 [동영상 고르기]부터 시작한다', async ({ page }) => {
  await open(page, { width: 390, height: 844 });
  const seen = [];
  await roomRoutes(page, seen);
  const view = { type: 'ROOM_VIDEO_UPLOAD', title: '비서방에 올리기', rows: [{ label: 'roomId', value: 4 }, { label: 'splitMb', value: 30 }], series: [], actions: [] };
  await page.route('**/codi-agent/conversation*', route => route.fulfill({ json: { conversationId: '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea',
    message: '동영상을 골라 주세요.', views: [view], cards: [] } }));
  await say(page, '오늘 촬영한 동영상 비서방으로 보내 줘');
  const card = page.locator('.codi-video-room');
  await expect(card).toHaveAttribute('data-state', 'choose');
  await expect(card.getByRole('button', { name: '동영상 고르기' })).toBeVisible();
  await expect(card.locator('input[type=file]')).toHaveAttribute('accept', 'video/*');
  await card.locator('input[type=file]').setInputFiles([video]);
  await expect(card).toHaveAttribute('data-state', 'ready');
  await card.getByRole('button', { name: '올리기', exact: true }).click();
  await expect(card).toContainText('비서방 「가명 겨울 특강」에 올렸어요');
  expect(seen).toEqual(['post:multipart/form-data']);
});

test('비서방 📎 고르기 창은 영상 형식을 받고 🎬 동영상 단추는 영상만 연다', async ({ page }) => {
  await open(page, { width: 390, height: 844 });
  const accept = await page.locator('#codiRoomFiles').getAttribute('accept');
  for (const type of ['video/*', 'video/mp4', 'video/quicktime', 'image/jpeg', 'application/pdf', '.xlsx']) expect(accept.split(',')).toContain(type);
  await expect(page.locator('#codiRoomVideos')).toHaveAttribute('accept', 'video/*');
});
