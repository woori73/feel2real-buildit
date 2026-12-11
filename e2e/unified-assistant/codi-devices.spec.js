const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const { open, say } = require('./codi-agent-fixture.cjs');

const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';
// 합성 자료(가명 회사·예시 번호). 실제 기기·사람이 아니다.
const devices = [
  { deviceId: '0f6c1e2a-1111-4c3d-9e8f-000000000001', name: '1층 프린터', kind: '프린터', makerModel: '시연전자 P-100',
    location: '상담실', warrantyUntil: '2027-03-31', installedOn: '2025-04-01', serviceContact: '1588-0000 · support.example.com',
    vaultItemName: '', usageNote: '양면 인쇄는 설정 → 양면 켜기.',
    troubleshootingNote: '1. 용지 걸림 표시면 뒷면 덮개를 열고 종이를 뺀다.\n2. 전원을 30초 껐다 켠다.\n3. 그래도 안 되면 A/S에 모델명과 오류 번호를 알려 준다.',
    contractNote: '', attachmentIds: ['11111111-2222-3333-4444-555555555555'], sourceLabels: ['원장', 'Claude'] },
  { deviceId: '0f6c1e2a-1111-4c3d-9e8f-000000000002', name: '인터넷 공유기', kind: '인터넷', makerModel: '시연통신 R-7',
    location: '복도 단자함', warrantyUntil: '', installedOn: '', serviceContact: '100번 (통신사 고객센터)',
    vaultItemName: '공유기 관리자', usageNote: '', troubleshootingNote: '불이 빨갛게 깜빡이면 전원 어댑터를 뺐다 꽂는다.',
    contractNote: '3년 약정 · 2027-08 만료', attachmentIds: [], sourceLabels: ['코디'] },
  { deviceId: '0f6c1e2a-1111-4c3d-9e8f-000000000003', name: '카드단말기', kind: '결제', makerModel: '시연페이 T-3',
    location: '카운터', warrantyUntil: '', installedOn: '', serviceContact: '1600-0000', vaultItemName: '단말기 관리자',
    usageNote: '', troubleshootingNote: '', contractNote: '', attachmentIds: [], sourceLabels: ['원장'] }
];

async function openDevices(page, list, deletes = []) {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.route('**/*', async route => {
    const request = route.request(), url = new URL(request.url());
    if (url.origin !== origin) return route.abort();
    if (url.pathname === '/codi/devices')
      return route.fulfill({ contentType: 'text/html', body: await fs.readFile(path.join(root, 'templates/codi_devices.html'), 'utf8') });
    if (url.pathname === '/api/dashboard/codi-agent/devices') return route.fulfill({ json: list });
    if (url.pathname.startsWith('/api/dashboard/codi-agent/devices/') && request.method() === 'DELETE') {
      deletes.push(url.pathname.split('/').pop());
      return route.fulfill({ status: 204, body: '' });
    }
    try { return await route.fulfill({ path: path.join(root, 'static', url.pathname) }); } catch (_) { return route.abort(); }
  });
  await page.goto(origin + '/codi/devices');
}

test('given 학원 기기 세 대 when 화면을 열면 then 기기마다 카드 하나와 A/S·출처를 보이고 가로로 넘치지 않는다', async ({ page }, info) => {
  // given / when
  await openDevices(page, devices);
  // then
  const cards = page.locator('#cdList > li');
  await expect(cards).toHaveCount(3);
  await expect(cards.first().getByRole('heading')).toHaveText('1층 프린터');
  await expect(cards.first()).toContainText('1588-0000');
  await expect(cards.first()).toContainText('출처 · 원장 · Claude');
  await expect(cards.nth(1)).toContainText('공유기 관리자');
  await expect(page.locator('#cdEmpty')).toBeHidden();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
  await cards.first().getByText('고장 났을 때').click();
  const shot = info.outputPath('390-devices.png');
  await page.screenshot({ path: process.env.CODI_DEVICES_SCREENSHOT || shot, fullPage: true });
});

test('given 기기 카드 when 지우기를 확인하면 then 그 기기만 지우고 빈 목록 안내를 보인다', async ({ page }) => {
  // given
  const deletes = [];
  await openDevices(page, [devices[2]], deletes);
  page.on('dialog', dialog => dialog.accept());
  // when
  await page.getByRole('button', { name: '지우기' }).click();
  // then
  await expect(page.locator('#cdList > li')).toHaveCount(0);
  await expect(page.locator('#cdEmpty')).toBeVisible();
  expect(deletes).toEqual([devices[2].deviceId]);
});

test('given 등록한 프린터 when 「프린터 안 돼」라고 하면 then 기기 기록과 출처로 답하고 학원 기기 화면 카드를 준다', async ({ page }, info) => {
  // given: 모델 답은 합성(mocked) — 도구 두 번(목록·읽기) 뒤 기기 기록의 고장 대처를 정리한다.
  await open(page, { width: 390, height: 844, agentEngine: true, toolsConnected: true, academyName: '가람 시연 학원' });
  await page.evaluate(() => {
    const original = window.fetch;
    window.fetch = (url, options) => {
      if (!String(url).endsWith('/conversation?stream')) return original(url, options);
      const tools = [{ index: 1, label: '학원 기기 목록 확인', status: 'done', summary: '결과 3건을 확인했습니다.' },
        { index: 2, label: '학원 기기 기록 확인', status: 'done', summary: '결과 1건을 확인했습니다.' }];
      const lines = [{ tool: tools[0] }, { tool: tools[1] }, { answer: { conversationId: 'synthetic-room', model: 'test', tools,
        message: '1층 프린터(시연전자 P-100) 기록대로 해 보세요.\n1. 화면에 용지 걸림 표시가 있으면 뒷면 덮개를 열고 종이를 빼 주세요.\n'
          + '2. 전원을 30초 껐다 켜 주세요.\n3. 그래도 안 되면 A/S 1588-0000에 모델명과 오류 번호를 알려 주세요(보증 2027-03-31까지).\n'
          + '출처: 원장님 등록 · 2번은 비서방 Claude 답(원장님 확인).\n화면에 오류 번호가 있으면 사진을 보내 주세요. 비서방에 더 알아볼까요?',
        cards: [{ id: 'screen-devices', type: 'SCREEN', summary: '학원 기기 보기', choices: [{ id: 'devices', label: '학원 기기 보기' }],
          status: 'screen', undoable: false }] } }];
      return Promise.resolve(new Response(lines.map(l => JSON.stringify(l)).join('\n') + '\n',
        { headers: { 'Content-Type': 'application/x-ndjson' } }));
    };
  });
  // when
  await say(page, '프린터 안 돼');
  // then
  await expect(page.getByText('1층 프린터(시연전자 P-100) 기록대로 해 보세요.', { exact: false })).toBeVisible();
  const screen = page.locator('.codi-screen-card');
  await expect(screen.getByRole('button')).toHaveText('학원 기기 보기');
  const shot = info.outputPath('390-codi-printer.png');
  await page.screenshot({ path: process.env.CODI_PRINTER_SCREENSHOT || shot });
});
