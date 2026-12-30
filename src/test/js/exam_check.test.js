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

test('given 지문을 함께 쓰는 문항과 단독 문항 when 근거 문장을 찾을 칸을 고르면 then 묶음은 지문부터, 단독은 카드만 본다', () => {
  // given
  const passage = { name: 'passage' };
  const grouped = { closest: () => ({ querySelector: () => passage }) };
  const single = { closest: () => null };
  // when
  const scopes = [EC.evidenceScope(grouped), EC.evidenceScope(single)];
  // then
  assert.deepEqual(scopes, [[passage, grouped], [single]]);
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
  assert.equal(EC.askUrl(41, 7), '/student?attempt=41&q=7');
  assert.equal(EC.askUrl('41', '7'), '/student?attempt=41&q=7');
  assert.equal(EC.askUrl(null, 7), null);
  assert.equal(EC.askUrl('41"><script>', 7), null);
  assert.match(EC.askHtml(41, 7), /href="\/student\?attempt=41&amp;q=7">이 문제 코디에게 묻기<\/a>/);
  assert.equal(EC.askHtml(null, 7), '');
});

test('given 해설 화면 when PDF로 저장 버튼을 그리면 then 인쇄 버튼 하나(서버 PDF 없음)', () => {
  // given / when
  const html = EC.PRINT_HTML;
  // then
  assert.match(html, /data-ec-print/);
  assert.match(html, />PDF로 저장</);
});

test('given 숫자·글자 답 when choiceIndex·choiceLabel하면 then 1~5와 A~E를 같은 보기 번호로, 화면 이름은 ①·(B)', () => {
  // given / when / then
  assert.equal(EC.choiceIndex('2'), 1);
  assert.equal(EC.choiceIndex('b'), 1);
  assert.equal(EC.choiceIndex(''), -1);
  assert.equal(EC.choiceIndex('7'), -1);
  assert.equal(EC.choiceLabel('2'), '②');
  assert.equal(EC.choiceLabel('B'), '(B)');
});

test('given 오답 분석이 있는 해설 when whyWrongLine하면 then 내가 고른 보기 줄만, 정답 줄은 건너뛰고, 없으면 null', () => {
  // given
  const exp = '정답 ③ · 목적 (2점)\n[정답 근거] 본문 끝 문장\n[오답 분석]\n② 상담 일정은 언급되지 않습니다.\n④ 회비는 무료라고 했습니다.';
  const letters = 'The answer is C.\n(B) This choice reverses the cause and effect.\nD. Too narrow.';
  // when / then
  assert.equal(EC.whyWrongLine(exp, '2'), '② 상담 일정은 언급되지 않습니다.');
  assert.equal(EC.whyWrongLine('[풀이 과정]\n1) ① 74%로 높습니다. (일치)\n[오답 분석]\n①②: 화제를 소개하는 단계입니다.', '1'), '화제를 소개하는 단계입니다.');
  assert.equal(EC.whyWrongLine('[풀이 과정]\n1) ① 74%로 높습니다. (일치)\n[오답 분석]\n계산해서 확인합니다.', '1'), '① 74%로 높습니다. (일치)');
  assert.equal(EC.whyWrongLine('[오답 분석]\n④⑤: 흐름이 맞지 않습니다.', '5'), '흐름이 맞지 않습니다.');
  assert.equal(EC.whyWrongLine('[오답 분석]\n①~③은 시간 순서를 따릅니다.', '2'), '①~③은 시간 순서를 따릅니다.');
  assert.equal(EC.whyWrongLine('[오답 분석]\n①~③은 시간 순서를 따릅니다.', '4'), null);
  assert.equal(EC.whyWrongLine('정답 ② 보기 설명', '2'), null);
  assert.equal(EC.whyWrongLine(exp, '5'), null);
  assert.equal(EC.whyWrongLine(letters, 'B'), 'This choice reverses the cause and effect.');
  assert.equal(EC.whyWrongLine(letters, 'D'), 'Too narrow.');
  assert.equal(EC.whyWrongLine('[오답 분석]\n(b) bond: 다음 문장과 이어집니다.\n(c)는 she와 you가 헷갈립니다.', '2'), 'bond: 다음 문장과 이어집니다.');
  assert.equal(EC.whyWrongLine('[오답 분석]\n(c)는 she와 you가 헷갈립니다.', '3'), '(c)는 she와 you가 헷갈립니다.');
  assert.equal(EC.whyWrongLine(null, '2'), null);
  // 순서 문항의 문단 기호 (A)(B)(C)는 숫자 답의 보기 ①②③이 아니다
  assert.equal(EC.whyWrongLine('[오답 분석]\n(A)를 먼저 놓으면 That이 가리킬 대상이 없습니다.\n④ (C)-(A)-(B): 연결이 끊깁니다.', '1'), null);
  assert.equal(EC.whyWrongLine('[풀이 과정]\n2) (C)의 At the end는 시간 흐름입니다.', '3'), null);
  assert.equal(EC.whyWrongLine('[오답 분석]\n(A)를 먼저 놓으면 흐름이 끊깁니다.', 'A'), '(A)를 먼저 놓으면 흐름이 끊깁니다.');
});

test('given 오답·무응답·정답 문항 when whyWrongHtml하면 then 오답만 「내가 고른 ② — 왜 틀렸나요」, 직접 준 이유가 먼저, 근거 없으면 빈 글', () => {
  // given
  const exp = '[오답 분석]\n② 상담 일정은 언급되지 않습니다.';
  const wrong = { yourAnswer: '2', isCorrect: false, explanation: exp };
  const given = { yourAnswer: '2', isCorrect: false, explanation: exp, whyWrong: '<시제> 불일치' };
  // when
  const html = EC.whyWrongHtml(wrong);
  // then
  assert.match(html, /class="ec-why"/);
  assert.match(html, /내가 고른 ② — 왜 틀렸나요/);
  assert.match(html, /상담 일정은 언급되지 않습니다/);
  assert.match(EC.whyWrongHtml(given), /&lt;시제&gt; 불일치/);
  assert.match(EC.whyWrongHtml({ yourAnswer: 'B', isCorrect: false, explanation: exp }), /내가 고른 ② — 왜 틀렸나요/);
  assert.match(EC.whyWrongHtml({ yourAnswer: 'B', isCorrect: false, explanation: '(B) reverses the cause.' }), /내가 고른 \(B\) — 왜 틀렸나요/);
  assert.equal(EC.whyWrongHtml({ yourAnswer: null, isCorrect: false, explanation: exp }), '');
  assert.equal(EC.whyWrongHtml({ yourAnswer: '3', isCorrect: true, explanation: exp }), '');
  assert.equal(EC.whyWrongHtml({ yourAnswer: '4', isCorrect: false, explanation: exp }), '');
});

test('given 틀린 문항 3개 when 오답 문항 페이지 이동 줄을 그리면 then 결과로 돌아가기·이전·다음, 처음엔 이전이 꺼지고 위치는 오답 1/3', () => {
  // given
  const wrong = [{ questionId: 'r3', orderNo: 3, yourAnswer: '2' }, { questionId: 'r5', orderNo: 5, yourAnswer: null }, { questionId: 'r9', orderNo: 9, yourAnswer: '1' }];
  // when
  const first = EC.onePageNavHtml(wrong, 0);
  const mid = EC.onePageNavHtml(wrong, 1);
  // then
  assert.match(first, /data-ec-one-back>← 결과로 돌아가기/);
  assert.match(first, /data-ec-one-step="-1" disabled>◀ 이전 오답/);
  assert.match(first, /data-ec-one-step="1">다음 오답 ▶/);
  assert.match(first, /오답 1\/3 · 3번/);
  assert.match(mid, /무응답 2\/3 · 5번/);
  assert.doesNotMatch(mid, /disabled/);
});

test('given 주소 when ?one=을 읽고 만들면 then 문항 id만 받고, 다른 값은 두고 ?q=·#은 뺀다', () => {
  // given / when / then
  assert.equal(EC.oneTarget('?attempt=7&one=r12'), 'r12');
  assert.equal(EC.oneTarget('?one=<script>'), null);
  assert.equal(EC.oneTarget(''), null);
  assert.equal(EC.oneUrl('https://x.test/naesintest/app/tp-review?attempt=7&q=3#q-3', 'g4'), '/naesintest/app/tp-review?attempt=7&one=g4');
  assert.equal(EC.oneUrl('https://x.test/p?attempt=7&one=g4', null), '/p?attempt=7');
});
