const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';
const base = '/api/dashboard/attendance';
const matches = [
  { studentId: 11, displayName: '김○수', grade: 2, classes: ['A반'], studentRef: 'selected-11' },
  { studentId: 12, displayName: '김○수', grade: 3, classes: ['B반'], studentRef: 'selected-12' }
];

async function open(page, options = {}) {
  const calls = [];
  let rows = 0;
  let saves = 0;
  let chosen = 11;
  let cancelled = false;
  let release;
  const held = new Promise(resolve => { release = resolve; });
  const preview = () => ({ jobId: 'job-attendance', planHash: 'approved-hash', status: 'review_required',
    summary: { student: '김○수', grade: chosen === 11 ? 2 : 3, classes: [chosen === 11 ? 'A반' : 'B반'],
      eventType: 'ABSENT', occurredAt: '2026-11-29T15:00' } });
  await page.setViewportSize({ width: 360, height: 780 });
  await page.route('**/*', async route => {
    const request = route.request();
    const url = new URL(request.url());
    if (url.origin !== origin) return route.abort();
    if (url.pathname === '/codi') return route.fulfill({ path: path.join(root, 'templates/codi_chat.html') });
    if (url.pathname === '/api/auth/me') return route.fulfill({ json: { userId: 7, role: 'TUTOR' } });
    if (url.pathname.endsWith('/monthly-confirmed')) return route.fulfill({ json: { monthlyConfirmed: 0 } });
    if (url.pathname.startsWith(base)) {
      const data = request.postDataJSON();
      calls.push({ path: url.pathname, data });
      if (options.denied) return route.fulfill({ status: 403, json: {} });
      if (url.pathname.endsWith('/search')) {
        if (options.businesses && data.businessId == null) return route.fulfill({ json: { status: 'BUSINESS_REQUIRED',
          businesses: [{ businessId: 3, name: '가명 A학원' }, { businessId: 4, name: '가명 B학원' }] } });
        return route.fulfill({ json: { businessId: data.businessId || 3, matches: options.single ? [matches[0]] : matches } });
      }
      if (url.pathname.endsWith('/preview')) {
        chosen = data.studentId;
        if (options.hold) await held;
        if (options.conflict && !data.studentRef.endsWith('-fresh')) {
          return route.fulfill({ status: 409, json: { code: 'AMBIGUOUS_STUDENT',
            candidates: matches.map(item => ({ ...item, studentRef: item.studentRef + '-fresh' })) } });
        }
        if (options.already) return route.fulfill({ json: { status: 'ALREADY_RECORDED', eventId: 88 } });
        return route.fulfill({ json: preview() });
      }
      if (url.pathname.endsWith('/undo')) {
        cancelled = true;
        return route.fulfill({ json: { ...preview(), status: 'cancelled' } });
      }
      if (url.pathname === base) {
        if (data.jobId !== 'job-attendance' || data.planHash !== 'approved-hash') return route.fulfill({ status: 409, json: {} });
        saves++;
        rows = 1;
        if (options.lost && saves === 1) return route.fulfill({ status: 502, json: {} });
        return route.fulfill({ json: { ...preview(), status: 'completed', result: { eventId: 88 } } });
      }
    }
    if (url.pathname.endsWith('/conversation')) {
      calls.push({ path: 'general', data: request.postDataJSON() });
      return route.fulfill({ json: { message: '323', data: {} } });
    }
    if (url.pathname.startsWith('/api/')) return route.fulfill({ status: 404, json: {} });
    const asset = path.join(root, 'static', url.pathname);
    try { await fs.access(asset); return route.fulfill({ path: asset }); }
    catch { return route.fulfill({ status: 404, body: '' }); }
  });
  await page.goto(origin + '/codi');
  await page.waitForFunction(() => !document.getElementById('codiChat').classList.contains('checking'));
  await page.getByRole('button', { name: '학원 업무', exact: true }).click();
  await page.getByRole('button', { name: '출결', exact: true }).click();
  await page.getByLabel('학생 이름 또는 출결 요청').fill('김민수 결석했어');
  await page.getByRole('button', { name: '학생 찾기', exact: true }).click();
  return { calls, rows: () => rows, cancelled: () => cancelled, release };
}

test('given 동명이인 결석 요청 when 사람이 후보를 고르고 승인 then 정확한 학생에 한 번 기록·취소', async ({ page }) => {
  const state = await open(page);
  await expect(page.locator('#attendanceChoices')).toBeVisible();
  expect(state.calls.filter(c => c.path.endsWith('/preview'))).toHaveLength(0);
  await page.getByRole('button', { name: /김○수 · 3학년 · B반/ }).click();
  await expect(page.locator('#attendanceSummary')).toContainText('B반');
  await expect(page.locator('#attendanceStatus')).toContainText('초안입니다');
  expect(state.rows()).toBe(0);
  const request = state.calls.find(c => c.path.endsWith('/preview')).data;
  expect(request).toMatchObject({ studentId: 12, studentRef: 'selected-12', eventType: 'ABSENT' });
  await page.getByRole('button', { name: '승인하고 출결 기록' }).click();
  await expect(page.locator('#attendanceStatus')).toHaveText('출결을 기록했습니다.');
  expect(state.rows()).toBe(1);
  await page.getByRole('button', { name: '10분 안에 취소' }).click();
  await expect(page.locator('#attendanceReceipts')).toContainText('취소됨');
  expect(state.rows()).toBe(1);
  expect(state.cancelled()).toBe(true);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test('given 단일 학생 when 요청 then 후보 클릭 없이 초안·승인 전에 출결 없음', async ({ page }) => {
  const state = await open(page, { single: true });
  await expect(page.locator('#attendancePreview')).toBeVisible();
  await expect(page.locator('#attendanceChoices')).toBeHidden();
  expect(state.rows()).toBe(0);
  expect(state.calls.find(c => c.path.endsWith('/search')).data.query).toBe('김민수');
  await page.getByRole('button', { name: '초안 취소', exact: true }).click();
  await expect(page.locator('#attendancePreview')).toBeHidden();
  expect(state.rows()).toBe(0);
});

test('given 오래된 후보 참조 when 409 then 가린 후보를 다시 보여 주고 사람 선택 필요', async ({ page }) => {
  const state = await open(page, { single: true, conflict: true });
  await expect(page.locator('#attendanceChoices')).toBeVisible();
  await expect(page.locator('#attendancePreview')).toBeHidden();
  await page.getByRole('button', { name: /김○수 · 2학년 · A반/ }).click();
  await expect(page.locator('#attendancePreview')).toBeVisible();
  expect(state.calls.filter(c => c.path.endsWith('/preview')).at(-1).data.studentRef).toBe('selected-11-fresh');
  expect(state.rows()).toBe(0);
});

test('given 같은 날 같은 구분 when 중복 응답 then 승인 버튼 없이 기존 기록 안내', async ({ page }) => {
  const state = await open(page, { single: true, already: true });
  await expect(page.locator('#attendanceStatus')).toContainText('이미 있습니다');
  await expect(page.locator('#attendancePreview')).toBeHidden();
  expect(state.rows()).toBe(0);
});

test('given 승인 결과 유실 when 재시도 then 같은 jobId와 planHash로 단일 기록 확인', async ({ page }) => {
  const state = await open(page, { single: true, lost: true });
  await expect(page.locator('#attendancePreview')).toBeVisible();
  await page.getByRole('button', { name: '승인하고 출결 기록' }).click();
  await expect(page.locator('#attendanceStatus')).toContainText('다시 확인');
  await page.getByRole('button', { name: '승인하고 출결 기록' }).click();
  await expect(page.locator('#attendanceStatus')).toHaveText('출결을 기록했습니다.');
  const requests = state.calls.filter(c => c.path === base);
  expect(requests).toHaveLength(2);
  expect(requests[1].data).toEqual(requests[0].data);
  expect(state.rows()).toBe(1);
});

test('given 늦게 오는 초안 when 계정 변경 then 출결 입력·후보·초안 모두 비움', async ({ page }) => {
  const state = await open(page, { single: true, hold: true });
  await expect.poll(() => state.calls.filter(c => c.path.endsWith('/preview')).length).toBe(1);
  await page.evaluate(() => window.dispatchEvent(new CustomEvent('codi-session', { detail: { principal: 'TUTOR/8' } })));
  state.release();
  await expect(page.getByLabel('학생 이름 또는 출결 요청')).toHaveValue('');
  await expect(page.locator('#attendancePreview')).toBeHidden();
  await expect(page.locator('#attendanceRetryPreview')).toBeHidden();
  expect(state.rows()).toBe(0);
});

test('given 여러 사업체 when 검색 then 사업체를 먼저 직접 고름', async ({ page }) => {
  const state = await open(page, { single: true, businesses: true });
  await page.getByRole('button', { name: '가명 B학원', exact: true }).click();
  await expect(page.locator('#attendancePreview')).toBeVisible();
  expect(state.calls.find(c => c.path.endsWith('/preview')).data.businessId).toBe(4);
});

test('given 출결 초안 when 자유대화로 이동 then 업무 내용·식별자 미전송', async ({ page }) => {
  const state = await open(page, { single: true });
  await expect(page.locator('#attendancePreview')).toBeVisible();
  await page.getByRole('button', { name: '자유대화', exact: true }).click();
  await expect(page.getByRole('textbox', { name: '메시지', exact: true })).toHaveValue('');
  await page.getByRole('textbox', { name: '메시지', exact: true }).fill('17 곱하기 19는?');
  await page.getByRole('button', { name: '메시지 보내기', exact: true }).click();
  await expect(page.locator('#codiLog')).toContainText('323');
  expect(state.calls.filter(c => c.path === 'general').map(c => c.data))
    .toEqual([{ mode: 'general', message: '17 곱하기 19는?', webSearch: false }]);
});

test('given 권한 거절 when 출결 검색 then 안내하고 다른 대화로 우회하지 않음', async ({ page }) => {
  const state = await open(page, { denied: true });
  await expect(page.locator('#attendanceStatus')).toContainText('원장 계정');
  expect(state.calls.filter(c => c.path === 'general')).toHaveLength(0);
  expect(state.rows()).toBe(0);
});
