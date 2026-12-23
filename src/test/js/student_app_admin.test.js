const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const STATIC = path.resolve(__dirname, '../../main/resources/static');
const SA = require(path.join(STATIC, 'js/easy_student_app.js'));
const ER = require(path.join(STATIC, 'js/exam_results.js'));

test('given 코드 상태 when 표시하면 then 코드가 있으면 끝 두 글자·마지막 접속, 없으면 없음', () => {
  // given / when / then
  assert.equal(SA.codeLabel({ active: true, tail: 'QT', lastUsedAt: '2026-11-26T16:00:00' }), '코드 있음(…QT) · 마지막 접속 2026.11.26 16:00');
  assert.equal(SA.codeLabel({ active: true, tail: 'QT', lastUsedAt: null }), '코드 있음(…QT) · 아직 접속 안 함');
  assert.equal(SA.codeLabel({ active: false }), '코드 없음');
  assert.equal(SA.duration(754), '12분 34초');
});

test('given 학생 줄 when 그리면 then 이름 옆에 코드 만들기 버튼이 있고, 이미 코드가 있으면 다시 만들기로 보인다', () => {
  // given
  const row = { studentId: 50, name: '가명 <A>', school: '가명중', grade: 2, code: { active: false }, assignedCount: 0 };
  // when
  const fresh = SA.studentRow(row);
  const again = SA.studentRow(Object.assign({}, row, { code: { active: true, tail: 'QT', lastUsedAt: null } }));
  // then
  assert.match(fresh, /data-code="50">코드 만들기</);
  assert.match(fresh, /가명 &lt;A&gt;/);
  assert.match(again, /data-code="50">코드 다시 만들기</);
});

test('given 코드 만드는 화면 when 읽으면 then 제목은 학생 앱 접속 코드이고 디지털 모의고사라는 말이 없다', () => {
  // given / when
  const html = require('node:fs').readFileSync(path.resolve(STATIC, '../templates/easy/student_app.html'), 'utf8');
  // then
  assert.match(html, /<title>학생 앱 접속 코드<\/title>/);
  assert.ok(!html.includes('디지털 모의고사'));
  assert.match(html, /feel2real\.co\.kr\/student/);
});

test('given 새 응시 기록 when 그리면 then 학생·회차·몇 번째·점수·틀린 문항(유형)과 점검 버튼, 점검한 기록은 버튼 없음', () => {
  // given
  const r = { resultId: 3, studentName: '가명 학생A', examTitle: '1회', attemptNo: 2, score: 80, maxScore: 100, correctCount: 30,
    totalCount: 40, durationSec: 754, submittedAt: '2026-11-26T16:12:00', checkedAt: null,
    wrongItems: [{ no: '3', topic: '관계대명사', reason: '' }, { no: '7', topic: '', reason: '' }] };
  // when
  const fresh = ER.item(r, 1);
  const checked = ER.item(Object.assign({}, r, { checkedAt: '2026-11-26T18:00:00' }), 1);
  // then
  assert.match(fresh, /가명 학생A · 1회 · 2번째 응시/);
  assert.match(fresh, /80\/100점/);
  assert.match(fresh, /href="\/dashboard\/exam-results\/3\/review\?businessId=1&amp;q=3" title="3번 · 관계대명사/);
  assert.match(fresh, /틀린 문항 점검/);
  assert.match(fresh, /data-check="3"/);
  assert.ok(!/data-check/.test(checked));
  assert.match(checked, /11월 26일 18:00 점검/);
});

test('given 내신·TOEIC·SAT 배정 후보 when 시험 고르기 목록을 그리면 then 종류별 묶음(내신→TOEIC→SAT)으로 나오고 글자는 이스케이프된다', () => {
  // given
  const list = [
    { examCode: 'N1', title: '압구정중 2학년', questionCount: 25, kind: 'NAESIN', kindLabel: '내신' },
    { examCode: 'T1', title: 'TOEIC <1회>', questionCount: 200, kind: 'TOEIC', kindLabel: 'TOEIC' },
    { examCode: 'S1', title: 'SAT 1', questionCount: 98, kind: 'SAT', kindLabel: 'SAT' }
  ];
  // when
  const html = SA.examOptionsHtml(list);
  // then
  const labels = [...html.matchAll(/<optgroup label="([^"]+)">/g)].map(m => m[1]);
  assert.deepEqual(labels, ['내신', 'TOEIC', 'SAT']);
  assert.match(html, /<option value="T1">TOEIC &lt;1회&gt; \(200문항\)<\/option>/);
  assert.equal(SA.examOptionsHtml([]), '');
});


test('given 화면 밖에 열린 학생 칸 when reveal하면 then 그 칸 위쪽으로 부드럽게 화면을 옮기고, 없거나 옮길 수 없으면 false', () => {
  // given
  const calls = [];
  const panel = { scrollIntoView: opts => calls.push(opts) };
  // when
  const moved = SA.reveal(panel);
  const none = SA.reveal(null);
  const plain = SA.reveal({});
  // then
  assert.equal(moved, true);
  assert.deepEqual(calls, [{ behavior: 'smooth', block: 'start' }]);
  assert.equal(none, false);
  assert.equal(plain, false);
});


test('given 오답과 연속 무응답 when 칩을 그리면 then 오답은 번호마다, 무응답은 101–120처럼 묶고 누르면 그 문항 점검 화면', () => {
  // given
  const wrongItems = [{ no: '5', topic: '', reason: '내 답 ② · 정답 ③' }, { no: '37', topic: '', reason: '내 답 ① · 정답 ④' }];
  for (let n = 101; n <= 120; n++) wrongItems.push({ no: String(n), topic: '', reason: '내 답 없음 · 정답 ①' });
  const r = { resultId: 8, wrongItems };
  // when
  const html = ER.chips(r, 2);
  // then
  assert.match(html, /오답<\/span><a class="er-chip" href="\/dashboard\/exam-results\/8\/review\?businessId=2&amp;q=5"/);
  assert.match(html, /q=37/);
  assert.match(html, /무응답<\/span><a class="er-chip is-blank" href="[^"]*q=101"[^>]*>101–120<\/a>/);
  assert.deepEqual(ER.ranges([1, 2, 3, 5]), [[1, 3], [5, 5]]);
});

test('given 답 없이 5일 뒤 제출된 응시 when 그리면 then 0점 대신 미응시 / 시간 초과, 걸린 시간 대신 제한 시간 표시', () => {
  // given
  const r = { resultId: 9, studentName: '가명 학생B', examTitle: 'TOEIC 1회', attemptNo: 1, score: 10, maxScore: 990, correctCount: 0,
    totalCount: 120, unansweredCount: 120, durationSec: 7543 * 60, timedOut: true, timeLimitSec: 7200,
    submittedAt: '2026-12-06T08:00:00', checkedAt: null, wrongItems: [], reviewDone: 0, reviewTotal: 120 };
  // when
  const html = ER.item(r, 1);
  // then
  assert.match(html, /미응시 \/ 시간 초과/);
  assert.ok(!/10\/990점/.test(html));
  assert.match(html, /시간 초과\(제한 120분 지나 제출\)/);
  assert.ok(!/7543분/.test(html));
});

test('given 제때 낸 응시·시간 정보 없는 긴 응시 when 걸린 시간을 쓰면 then 분·초, 6시간 넘으면 확인 필요', () => {
  // given / when / then
  assert.equal(ER.duration({ durationSec: 754, timedOut: false }), '12분 34초');
  assert.equal(ER.duration({ durationSec: 7 * 3600, timedOut: false, timeLimitSec: null }), '확인 필요(6시간 넘게 열려 있었음)');
  assert.equal(ER.scoreText({ score: 700, maxScore: 990, correctCount: 80, totalCount: 120, unansweredCount: 3, timedOut: true }), '700/990점 · 시간 초과');
});
