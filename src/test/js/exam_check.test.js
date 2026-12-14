const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const EC = require(path.resolve(__dirname, '../../main/resources/static/js/exam_check.js'));

test('given 해설 문항 when 무응답·오답을 가리면 then 답 없는 문항은 무응답, 정답 키 없는 문항은 틀린 문항이 아니다', () => {
  // given
  const blank = { autoScore: true, correctAnswer: 'B', isCorrect: false, yourAnswer: null };
  const wrong = { autoScore: true, correctAnswer: 'B', isCorrect: false, yourAnswer: 'A' };
  const right = { autoScore: true, correctAnswer: 'B', isCorrect: true, yourAnswer: 'B' };
  const manual = { autoScore: false, correctAnswer: null, isCorrect: null, yourAnswer: 'text' };
  // when / then
  assert.equal(EC.isWrong(blank) && EC.isBlank(blank), true);
  assert.equal(EC.isWrong(wrong) && !EC.isBlank(wrong), true);
  assert.equal(EC.isWrong(right), false);
  assert.equal(EC.isWrong(manual), false);
});

test('given 해설이 지문 문장을 따옴표로 인용 when 근거를 찾으면 then 지문에 그대로 있는 문장만, 없으면 빈 목록', () => {
  // given
  const body = 'Frogs live near water. The water slowly became hotter, and the frog did not notice.';
  const explanation = '근거: “The water slowly became hotter” 이 문장에서 알 수 있다. "Not in the passage at all" 은 무관.';
  // when
  const quotes = EC.evidenceQuotes(explanation, body);
  // then
  assert.deepEqual(quotes, ['The water slowly became hotter']);
  assert.deepEqual(EC.evidenceQuotes('근거: 필기본 3쪽 A-3', body), []);
  assert.deepEqual(EC.evidenceQuotes(explanation, ''), []);
});

test('given 강사 점검 when 점검 칸을 그리면 then 다섯 이유 중 고른 것이 눌린 상태, 무응답 미리 채움 안내, 메모는 이스케이프', () => {
  // given
  const c = { questionId: 15, reason: 'BLANK', reasonSaved: false, unanswered: true, memo: '<b>다시</b>', done: false };
  // when
  const html = EC.staffPanelHtml(c);
  // then
  assert.equal((html.match(/data-ec-reason=/g) || []).length, 5);
  assert.match(html, /data-ec-reason="BLANK" aria-pressed="true">무응답/);
  assert.match(html, /무응답으로 미리 골라 두었습니다/);
  assert.match(html, /&lt;b&gt;다시&lt;\/b&gt;/);
  assert.match(html, /data-ec-done aria-pressed="false">점검 완료/);
});

test('given 학생 when 강사 점검을 그리면 then 읽기 전용(버튼·입력 없음), 남긴 것이 없으면 빈 글', () => {
  // given
  const note = { reasonLabel: '개념', memo: '관계대명사 다시', done: true };
  // when
  const html = EC.studentNoteHtml(note);
  // then
  assert.match(html, /선생님 점검/);
  assert.match(html, /개념/);
  assert.match(html, /관계대명사 다시/);
  assert.ok(!/<button|<textarea/.test(html));
  assert.equal(EC.studentNoteHtml(null), '');
  assert.equal(EC.studentNoteHtml({ reasonLabel: null, memo: '', done: false }), '');
});

test('given 틀린 문항 목록 when 앞뒤·진행·칩을 구하면 then 처음·끝은 한쪽이 없고, 진행은 점검 n/m, 무응답 칩은 따로 표시', () => {
  // given
  const list = [{ questionId: 1, orderNo: 5, yourAnswer: 'A' }, { questionId: 2, orderNo: 37, yourAnswer: null }];
  // when / then
  assert.deepEqual(EC.neighbors(list, 0), { prev: null, next: list[1] });
  assert.deepEqual(EC.neighbors(list, 1), { prev: list[0], next: null });
  assert.equal(EC.progressText({ reviewDone: 3, reviewTotal: 7 }), '점검 3/7');
  assert.equal(EC.progressText({ reviewDone: 0, reviewTotal: 0 }), '');
  const chips = EC.chipsHtml(list);
  assert.match(chips, /data-ec-jump="1" aria-label="5번 오답">5/);
  assert.match(chips, /class="ec-chip is-blank" data-ec-jump="2" aria-label="37번 무응답">37/);
});

test('given 예비고1 내 응시 기록 화면(<body data-notes-api>) when 보기 방식을 정하면 then 학생 읽기 전용, 강사 화면이 먼저다', () => {
  // given
  const saved = global.document;
  const page = attrs => ({ body: { hasAttribute: n => n in attrs, getAttribute: n => (n in attrs ? attrs[n] : null) } });
  try {
    // when / then
    global.document = page({ 'data-notes-api': '/api/naesintest/pre-high/records/5/checks', 'data-review-api': '/r' });
    assert.equal(EC.mode(), 'student');
    assert.equal(EC.reviewApi('/own'), '/r');
    global.document = page({ 'data-staff-review': 'true', 'data-notes-api': '/x' });
    assert.equal(EC.mode(), 'staff');
    global.document = page({});
    assert.equal(EC.mode(), null);
  } finally {
    global.document = saved;
  }
});

test('given 해설 화면 주소 when 열 문항 번호를 구하면 then ?q=7과 #q-7 모두 받고, 숫자가 아니면 null', () => {
  // given / when / then
  assert.equal(EC.targetOrder('?attempt=41&q=7', ''), '7');
  assert.equal(EC.targetOrder('?attempt=41', '#q-12'), '12');
  assert.equal(EC.targetOrder('?q=07', ''), '7');
  assert.equal(EC.targetOrder('?q=abc', '#q-x'), null);
  assert.equal(EC.targetOrder('', ''), null);
});

test('given 응시·문항 번호 when 코디에게 묻기 주소를 만들면 then 학생 코디로 attempt·q를 넘기고, 숫자가 아니면 버튼이 없다', () => {
  // given / when / then
  assert.equal(EC.askUrl(41, 7), '/naesintest/app/codi?attempt=41&q=7');
  assert.equal(EC.askUrl('41', '7'), '/naesintest/app/codi?attempt=41&q=7');
  assert.equal(EC.askUrl(null, 7), null);
  assert.equal(EC.askUrl('41"><script>', 7), null);
  assert.match(EC.askHtml(41, 7), /href="\/naesintest\/app\/codi\?attempt=41&amp;q=7">이 문제 코디에게 묻기<\/a>/);
  assert.equal(EC.askHtml(null, 7), '');
});

test('given 해설 화면 when PDF로 저장 버튼을 그리면 then 인쇄 버튼 하나(서버 PDF 없음)', () => {
  // given / when
  const html = EC.PRINT_HTML;
  // then
  assert.match(html, /data-ec-print/);
  assert.match(html, />PDF로 저장</);
});
