const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const STATIC = path.resolve(__dirname, '../../main/resources/static');
const SA = require(path.join(STATIC, 'js/easy_student_app.js'));
const SL = require(path.join(STATIC, 'js/student_link.js'));
const ER = require(path.join(STATIC, 'js/exam_results.js'));

test('given 학생의 앱 상태 when 표시하면 then 코드 글자 없이 안 보냄·안 들어옴·마지막 접속으로만 말한다', () => {
  // given / when / then
  assert.equal(SA.stateLabel({ active: false }), '아직 안 보냄');
  assert.equal(SA.stateLabel({ active: true, tail: 'QT', lastUsedAt: null }), '아직 안 들어옴');
  assert.equal(SA.stateLabel({ active: true, tail: 'QT', lastUsedAt: '2026-11-26T16:00:00' }), '마지막 접속 2026.11.26 16:00');
  assert.equal(SA.duration(754), '12분 34초');
});

test('given 학생 줄 when 그리면 then 앱을 쓰던 학생도 처음인 학생도 주 버튼은 「앱 링크 보내기」 하나다', () => {
  // given
  const row = { studentId: 50, name: '가명 <A>', school: '가명중', grade: 2, code: { active: false }, assignedCount: 0 };
  // when
  const fresh = SA.studentRow(row);
  const used = SA.studentRow(Object.assign({}, row, { code: { active: true, tail: 'QT', lastUsedAt: '2026-11-26T16:00:00' } }));
  // then
  for (const html of [fresh, used]) {
    assert.match(html, /data-link="50">앱 링크 보내기</);
    assert.equal(html.match(/btn-primary/g).length, 1);
    assert.ok(!/코드|QT/.test(html));
  }
  assert.match(fresh, /가명 &lt;A&gt;/);
});

test('given 이름 일부 when 찾으면 then 띄어쓰기와 상관없이 맞는 학생만 남는다', () => {
  // given / when / then
  assert.equal(SA.nameMatches('테스트 학생A', '트학생'), true);
  assert.equal(SA.nameMatches('테스트학생A', ' 테스트 '), true);
  assert.equal(SA.nameMatches('가명학생', '테스트'), false);
  assert.equal(SA.nameMatches('가명학생', ''), true);
});

test('given 원장 화면과 학생 첫 화면 when 읽으면 then 코드를 만들거나 넣는 칸이 없다', () => {
  // given
  const read = file => require('node:fs').readFileSync(path.resolve(STATIC, '../templates', file), 'utf8');
  // when / then
  for (const file of ['easy/student_app.html', 'student/app.html', 'dashboard_exam_assignments.html']) {
    assert.ok(!/접속 코드|코드 발급|코드 만들기|id="scCode"/.test(read(file)), file);
  }
  assert.match(read('easy/student_app.html'), /<title>학생 앱 보내기<\/title>/);
});

test('given 받은 링크 when 카톡으로 보내면 then 그 링크가 담기고, 카톡을 못 열면 false로 복사를 안내하게 한다', () => {
  // given
  const sent = [];
  const kakao = { isInitialized: () => false, init: key => sent.push(key), Share: { sendDefault: body => sent.push(body) } };
  // when
  const opened = SL.kakao(kakao, 'key', '가명', 'https://example.test/s/abc');
  // then
  assert.equal(opened, true);
  assert.equal(sent[0], 'key');
  assert.equal(sent[1].link.mobileWebUrl, 'https://example.test/s/abc');
  assert.match(sent[1].text, /가명 학생/);
  assert.equal(SL.kakao(undefined, 'key', '가명', 'x'), false);
  assert.equal(SL.kakao(kakao, '', '가명', 'x'), false);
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
