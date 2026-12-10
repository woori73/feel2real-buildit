const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const crypto = require('node:crypto');

const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';
const sha = text => crypto.createHash('sha256').update(text).digest('hex');

async function open(page, { contacts, matched = [], status = 200, plugin = true, closed = false, toggleStatus = 200, toggles = [] } = {}) {
  const requests = [];
  await page.setViewportSize({ width: 390, height: 844 });
  if (plugin) await page.addInitScript(list => {
    window.Capacitor = { Plugins: { CodiContacts: { list: async () => ({ contacts: list }) } } };
  }, contacts);
  await page.route('**/*', async route => {
    const url = new URL(route.request().url());
    if (url.origin !== origin) return route.abort();
    if (url.pathname === '/codi/contacts') {
      let html = await fs.readFile(path.join(root, 'templates/codi_contacts.html'), 'utf8');
      // 서버가 그리는 값(Thymeleaf)을 흉내 낸다: 시행일 전이면 data-match-open="false".
      if (closed) html = html.replace('<body ', '<body data-match-open="false" data-match-from="2026년 12월 15일" ');
      return route.fulfill({ contentType: 'text/html', body: html });
    }
    if (url.pathname === '/api/dashboard/codi-agent/contacts/discoverable') {
      const body = route.request().postDataJSON();
      toggles.push(body);
      return route.fulfill({ status: toggleStatus, json: { discoverable: body.enabled } });
    }
    if (url.pathname === '/api/dashboard/codi-agent/invite') return route.fulfill({ json: { path: '/i/k7m2p9x4qa', joined: 0 } });
    if (url.pathname === '/api/dashboard/codi-agent/contacts/match') {
      requests.push(route.request().postDataJSON());
      return route.fulfill({ status, json: { matched } });
    }
    try { return route.fulfill({ path: path.join(root, 'static', url.pathname) }); } catch (_) { return route.abort(); }
  });
  await page.goto(origin + '/codi/contacts');
  return requests;
}

const book = [
  { name: '김원장', phones: ['010-3333-4444'] },
  { name: '박원장', phones: ['+82 10 5555 6666', '02-123-4567'] },
  { name: '이웃집', phones: ['02-987-6543'] },
  { name: '김원장 회사', phones: ['01033334444'] }
];

test('given 주소록 when 동의하고 불러오면 then 바꾼 번호만 보내고 코디 사용 중과 초대 목록으로 나눈다', async ({ page }) => {
  // given
  const requests = await open(page, { contacts: book, matched: [sha('01033334444')] });
  await expect(page.getByRole('heading', { name: '아는 사람 중 코디를 쓰는 분을 찾아 드려요' })).toBeVisible();
  // when
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  // then: 원본 이름·번호는 보내지 않고, 같은 번호는 한 번만
  await expect(page.locator('#ccLists')).toBeVisible();
  expect(requests).toHaveLength(1);
  expect(requests[0].hashes.sort()).toEqual([sha('01033334444'), sha('01055556666')].sort());
  expect(JSON.stringify(requests[0])).not.toMatch(/김원장|010-|01033334444/);
  await expect(page.locator('#ccUsing li .cc-name')).toHaveText(['김원장', '김원장 회사']);
  await expect(page.locator('#ccOthers li .cc-name')).toHaveText(['박원장']);
  await expect(page.locator('#ccUsingCount')).toHaveText('2');
  // 줄마다 「초대」: 누르면 그 사람 이름이 적힌 초대 시트(문자·카카오톡, 보내기는 내가 누름).
  await page.getByRole('button', { name: '박원장님 초대' }).click();
  await expect(page.getByRole('dialog', { name: '박원장님 초대' })).toBeVisible();
  await expect(page.locator('#ccOthers li .cc-phone')).toHaveText(['010-5555-6666']);
  await page.getByRole('button', { name: '초대 닫기' }).click();
  await expect(page.locator('#ccConsent')).toBeHidden();
  await expect(page.locator('#ccStatus')).toHaveText('연락처 3명 중 코디 사용 중 2명');
});

test('given 불러온 목록 when 이름을 검색하면 then 맞는 사람만 보인다', async ({ page }) => {
  // given
  await open(page, { contacts: book });
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  await expect(page.locator('#ccLists')).toBeVisible();
  // when
  await page.getByRole('searchbox', { name: '이름·번호 검색' }).fill('박');
  // then
  await expect(page.locator('.cc-list li:visible .cc-name')).toHaveText(['박원장']);
});

test('given 권한 거절·앱 밖·요청 제한 when 불러오면 then 이유를 안내한다', async ({ page }) => {
  // given: 앱 밖 브라우저(플러그인·연락처 선택기 없음)
  await open(page, { plugin: false });
  // when
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  // then
  await expect(page.locator('#ccStatus')).toHaveText('연락처는 코디 앱(안드로이드)에서 불러올 수 있어요.');
  // given: 권한 거절
  await page.evaluate(() => { window.Capacitor = { Plugins: { CodiContacts: { list: async () => { throw Object.assign(new Error('연락처 권한이 없어 불러오지 못했습니다.'), { code: 'denied' }); } } } }; });
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  await expect(page.locator('#ccStatus')).toHaveText('연락처 권한을 허용하지 않아 불러오지 못했어요. 휴대폰 설정에서 바꿀 수 있어요.');
});

test('given 1시간 요청 제한 when 맞추기가 429 then 잠시 뒤 안내', async ({ page }) => {
  // given
  await open(page, { contacts: book, status: 429 });
  // when
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  // then
  await expect(page.locator('#ccStatus')).toHaveText('잠시 뒤에 다시 시도해 주세요.');
});

test('given 서버와 같은 규칙 when 번호를 정규화하면 then 한국 휴대폰만 010 꼴', async ({ page }) => {
  // given
  await open(page, { contacts: [] });
  // when
  const out = await page.evaluate(() => ['010-1234-5678', '+82 10 1234 5678', '011-123-4567', '02-123-4567', '1588-0000'].map(window.codiContacts.normalize));
  // then
  expect(out).toEqual(['01012345678', '01012345678', '0111234567', null, null]);
});

test('given 처리방침 시행일 전 when 불러오면 then 주소록은 보이고 서버 맞추기 없이 「코디 사용 중」 시작일만 안내한다', async ({ page }) => {
  // given
  const requests = await open(page, { contacts: book, closed: true });
  // when
  await page.getByRole('button', { name: '동의하고 불러오기' }).click();
  // then
  await expect(page.locator('#ccLists')).toBeVisible();
  await expect(page.locator('#ccOthers li .cc-name')).toHaveText(['김원장', '김원장 회사', '박원장']);
  await expect(page.locator('#ccStatus')).toHaveText('연락처 3명 · 「코디 사용 중」 표시는 2026년 12월 15일부터 보여요.');
  expect(requests).toHaveLength(0);
});

test('given 동의 안내 when 읽으면 then 한 줄로 이 휴대폰에만 보인다고 쓰고 어려운 말은 없다', async ({ page }) => {
  // given / when
  await open(page, { contacts: book });
  // then
  const consent = page.locator('#ccConsent');
  await expect(consent).toContainText('주소록은 이 휴대폰 화면에만 보여요.');
  await expect(consent).not.toContainText(/해시|SHA|암호/);
  await expect(consent).not.toContainText('알아볼 수 없는');
  await expect(consent).not.toContainText('되돌릴 수 없는');
});

test('given 기본 꺼진 스위치 when 연락처로 나를 찾기를 켜면 then 서버에 저장하고 실패하면 되돌린다', async ({ page }) => {
  // given
  const toggles = [];
  await open(page, { contacts: book, toggles });
  const box = page.getByRole('switch', { name: /연락처로 나를 찾을 수 있게 하기/ });
  await expect(box).not.toBeChecked();
  // when
  await box.check();
  // then
  await expect.poll(() => toggles).toEqual([{ enabled: true }]);
  await expect(box).toBeChecked();
  await expect(page.locator('#ccStatus')).toHaveText('이제 내 번호를 저장한 코디 사용자가 연락처에서 나를 찾을 수 있어요.');
});

test('given 저장 실패 when 스위치를 켜면 then 꺼진 상태로 되돌리고 안내한다', async ({ page }) => {
  // given
  await open(page, { contacts: book, toggleStatus: 500 });
  const box = page.getByRole('switch', { name: /연락처로 나를 찾을 수 있게 하기/ });
  // when
  await box.click();
  // then
  await expect(page.locator('#ccStatus')).toHaveText('설정을 바꾸지 못했어요. 다시 시도해 주세요.');
  await expect(box).not.toBeChecked();
});
