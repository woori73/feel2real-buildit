const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const STATIC = path.resolve(__dirname, '../../main/resources/static');
const TEMPLATES = path.resolve(__dirname, '../../main/resources/templates');
const NA = require(path.join(STATIC, 'js/naesin_app.js'));

test('given 배정 시험 when 목록을 그리면 then 처음·다시·이어서 버튼 이름이 상태에 맞고 글자는 이스케이프된다', () => {
  // given
  const base = { examCode: 'TP-1', title: '<b>1회</b>', questionCount: 40, attempts: 0, lastScore: null, lastMax: null, inProgressAttemptId: null };
  // when
  const first = NA.examItem(base);
  const again = NA.examItem(Object.assign({}, base, { attempts: 2, lastScore: 80, lastMax: 100 }));
  const resume = NA.examItem(Object.assign({}, base, { inProgressAttemptId: 5 }));
  // then
  assert.match(first, />시험 보기</);
  assert.match(again, />다시 풀기</);
  assert.match(again, /2번 응시 · 최근 80 \/ 100점/);
  assert.match(resume, />이어서 풀기</);
  assert.ok(!first.includes('<b>1회</b>') && first.includes('&lt;b&gt;'));
});

test('given 내 응시 기록 when 그리면 then 몇 번째 응시·정답 수·걸린 시간과 앱 해설 주소가 나온다', () => {
  // given / when
  const html = NA.resultItem({ attemptId: 9, examTitle: '1회', score: 80, maxScore: 100, attemptNo: 2,
    submittedAt: '2026-11-26T16:12:00', correctCount: 30, totalCount: 40, durationSec: 754 });
  // then
  assert.match(html, /2번째 응시 · 11월 26일 16:12 · 30\/40 정답 · 12분 34초/);
  assert.match(html, /href="\/naesintest\/app\/review\?attempt=9"/);
});

test('given TOEIC·iBT·SAT·내신 시험 when 응시·해설 주소를 고르면 then 종류에 맞는 앱 안 화면으로 간다', () => {
  // given / when / then
  assert.equal(NA.runUrl('NAESIN', 5), '/naesintest/app/run?attempt=5');
  assert.equal(NA.runUrl(undefined, 5), '/naesintest/app/run?attempt=5', '종류를 모르면 내신 화면(이전 응답 호환)');
  assert.equal(NA.runUrl('TOEIC', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.runUrl('PRACTICE', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.runUrl('SAT', 5), '/naesintest/app/sat-run?attempt=5');
  assert.equal(NA.reviewUrl('NAESIN', 9), '/naesintest/app/review?attempt=9');
  assert.equal(NA.reviewUrl('SAT', 9), '/naesintest/app/tp-review?attempt=9');
  assert.equal(NA.reviewUrl('TOEIC', 9), '/naesintest/app/tp-review?attempt=9');
});

test('given 예비고1 모의고사(PREHIGH) 배정 시험 when 응시·해설 주소와 종류 이름을 고르면 then TOEIC·iBT와 같은 앱 안 화면과 「예비고1 모의고사」 표시', () => {
  // given / when / then
  assert.equal(NA.runUrl('PREHIGH', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.reviewUrl('PREHIGH', 9), '/naesintest/app/tp-review?attempt=9');
  assert.equal(NA.kindLabel('PREHIGH'), '예비고1 모의고사');
});

test('given TOEIC 배정 시험과 TOEIC 응시 기록 when 그리면 then 목록에 TOEIC 표시가 붙고 해설 단추는 TOEIC 해설 화면으로 간다', () => {
  // given
  const exam = { examCode: 'TP-TOEIC-2', title: 'TOEIC 2회', questionCount: 200, attempts: 0, kind: 'TOEIC' };
  const result = { attemptId: 9, examTitle: 'TOEIC 2회', score: 700, maxScore: 990, attemptNo: 1,
    submittedAt: '2026-11-24T10:00:00', correctCount: 150, totalCount: 200, durationSec: 60, kind: 'TOEIC' };
  // when
  const item = NA.examItem(exam);
  const html = NA.resultItem(result);
  // then
  assert.match(item, /TOEIC · 200문항/);
  assert.match(item, /data-kind="TOEIC"/);
  assert.match(html, /href="\/naesintest\/app\/tp-review\?attempt=9"/);
});

test('given 응시 시작 응답 when 응시 화면에 넘기면 then TestPrep 화면만 넘기고 내신·SAT·저장 실패는 넘기지 않는다', () => {
  // given
  const data = {};
  const storage = { setItem(k, v) { data[k] = v; } };
  const view = { attemptId: 31, status: 'IN_PROGRESS', remainingSec: 1200 };
  // when
  const saved = NA.saveHandoff(storage, 'PREHIGH', view, 1000);
  const naesin = NA.saveHandoff(storage, 'NAESIN', { attemptId: 32 }, 1000);
  const sat = NA.saveHandoff(storage, 'SAT', { attemptId: 33 }, 1000);
  const broken = NA.saveHandoff({ setItem() { throw new Error('quota'); } }, 'TOEIC', { attemptId: 34 }, 1000);
  // then
  assert.equal(saved, true);
  assert.deepEqual(JSON.parse(data['tp-attempt:31']), { at: 1000, view });
  assert.equal(naesin, false);
  assert.equal(sat, false);
  assert.equal(broken, false);
  assert.deepEqual(Object.keys(data), ['tp-attempt:31']);
});

test('given 시험 목록 화면 when 읽으면 then 로그인·설치 없이 시험만 있고 학생 앱으로 돌아가는 길이 있다', () => {
  // given
  const html = fs.readFileSync(path.join(TEMPLATES, 'naesintest/app.html'), 'utf8');
  // when / then
  assert.ok(!/<input |rel="manifest"|접속 코드/.test(html));
  assert.match(html, /href="\/student"/);
});

test('given 학생 앱 manifest when 읽으면 then 주소가 모의고사와 따로이고 원장 앱과 겹치지 않는다', () => {
  // given
  const app = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest-student.json'), 'utf8'));
  const admin = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest.json'), 'utf8'));
  // when / then
  assert.equal(app.id, '/student');
  assert.equal(app.start_url, '/student');
  assert.notEqual(app.id, admin.id);
  assert.notEqual(app.short_name, admin.short_name);
  for (const icon of app.icons) assert.ok(fs.existsSync(path.join(STATIC, icon.src)), icon.src);
});

test('given 학생 앱 아이콘 when 어디서 설치하든 then 모의고사 그림이 아니라 코디 심볼이다', () => {
  // given
  const app = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest-student.json'), 'utf8'));
  const html = fs.readFileSync(path.join(STATIC, '../templates/student/app.html'), 'utf8');
  // when / then
  for (const icon of app.icons) assert.match(icon.src, /\/img\/pwa\/codi-/);
  assert.match(html, /apple-touch-icon" href="\/img\/pwa\/codi-180\.png"/);
});
