const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const PH = require(path.resolve(__dirname, '../../main/resources/static/js/pre_high_review.js'));
const EC = require(path.resolve(__dirname, '../../main/resources/static/js/exam_check.js'));

test('given 고른 답과 정답 when verdict하면 then 0은 무응답, 같으면 정답, 다르면 오답', () => {
  // given / when / then
  assert.equal(PH.verdict(0, 3), 'blank');
  assert.equal(PH.verdict(3, 3), 'correct');
  assert.equal(PH.verdict(2, 3), 'wrong');
});

test('given 무응답 번호 when ranges하면 then 연속 번호를 묶는다', () => {
  // given
  const nos = [41, 42, 43, 45, 47, 48];
  // when
  const out = PH.ranges(nos);
  // then
  assert.deepEqual(out, [[41, 43], [45, 45], [47, 48]]);
  assert.deepEqual(PH.ranges([]), []);
});

test('given 독해·어휘 결과 when chipsHtml하면 then 오답은 번호마다, 무응답은 41–43처럼 묶고, 다 맞힌 부는 「모두 맞혔습니다」', () => {
  // given
  const sections = [
    { label: '독해', items: [
      { qid: 'r1', num: 18, chosen: 2, answer: 3 },
      { qid: 'r2', num: 19, chosen: 4, answer: 4 },
      { qid: 'r3', num: 20, chosen: 1, answer: 5 }] },
    { label: '어휘', items: [41, 42, 43, 45].map(n => ({ qid: 'w' + n, num: n, chosen: 0, answer: 1 })) },
    { label: '어법', items: [{ qid: 'g1', num: 1, chosen: 2, answer: 2 }] }
  ];
  // when
  const html = PH.chipsHtml(sections);
  // then
  assert.match(html, /data-ec-jump="r1"[^>]*>18<\/button>/);
  assert.match(html, /data-ec-jump="r3"[^>]*>20<\/button>/);
  assert.ok(!html.includes('data-ec-jump="r2"'));
  assert.match(html, /class="ec-chip is-blank" data-ec-jump="w41"[^>]*>41–43<\/button>/);
  assert.match(html, /class="ec-chip is-blank" data-ec-jump="w45"[^>]*>45<\/button>/);
  assert.match(html, /어휘 41~43번 답 안 함/);
  assert.match(html, /<b>어법<\/b><span class="ph-rv-allright">모두 맞혔습니다<\/span>/);
});

test('given 오답·무응답·정답 when answerLineHtml하면 then 내 답 ✘(빨강)·정답 ✔(초록), 무응답은 따로, 정답은 ✔ 하나', () => {
  // given
  const choices = ['a', 'b', '<c>', 'd', 'e'];
  // when
  const wrong = PH.answerLineHtml(3, 1, choices);
  const blank = PH.answerLineHtml(0, 1);
  const right = PH.answerLineHtml(1, 1);
  // then
  assert.equal(wrong, '<p class="ph-rv-answers"><span class="ph-rv-yours">✘ 내 답 ③ &lt;c&gt;</span><span class="ph-rv-key">✔ 정답 ① a</span></p>');
  assert.match(blank, /ph-rv-yours is-blank">✘ 내 답 없음\(무응답\)/);
  assert.match(blank, /✔ 정답 ①<\/span>/);
  assert.equal(right, '<p class="ph-rv-answers"><span class="ph-rv-key">✔ 내 답 ① · 정답</span></p>');
});

test('given 보기와 보기별 해설 when choicesHtml하면 then 고른 오답은 is-yours ✘, 정답은 is-key ✔, 해설은 보기 아래', () => {
  // given
  const choices = ['go', 'goes', 'went', 'gone', 'going'];
  // when
  const html = PH.choicesHtml(choices, 3, 2, { notes: ['', '<p>주어가 3인칭</p>'], lang: 'en' });
  // then
  assert.match(html, /^<ol class="ph-rv-choices" lang="en">/);
  assert.match(html, /<li class="is-key"><span class="ph-rv-choice">② goes <b class="ph-rv-mark">✔ 정답<\/b><\/span><p>주어가 3인칭<\/p><\/li>/);
  assert.match(html, /<li class="is-yours"><span class="ph-rv-choice">③ went <b class="ph-rv-mark">✘ 내 답<\/b>/);
  assert.equal((html.match(/<li class="">/g) || []).length, 3);
});

test('given 해설 없음 when explanationOr하면 then 빈칸 대신 「해설 준비 중」, 있으면 그대로', () => {
  // given / when / then
  assert.equal(PH.explanationOr(''), '<p class="ph-rv-pending">해설 준비 중</p>');
  assert.equal(PH.explanationOr('   '), '<p class="ph-rv-pending">해설 준비 중</p>');
  assert.equal(PH.explanationOr('<p>해설</p>'), '<p>해설</p>');
  assert.equal(PH.hasText(null), false);
});

test('given 문항 when cardHtml하면 then exam_check가 찾는 data-qid·data-order와 「결과로 돌아가기」가 있고, 맞힌 문항은 정답 표시', () => {
  // given
  const wrong = { qid: 'w3', num: 3, order: '어휘 3', chosen: 2, answer: 1 };
  const right = { qid: 'r1', num: 18, chosen: 1, answer: 1 };
  // when
  const a = PH.cardHtml(wrong, '어휘 3번', '<p>x</p>');
  const b = PH.cardHtml(right, '독해 18번', '');
  // then
  assert.match(a, /data-qid="w3" data-order="어휘 3"/);
  assert.match(a, /data-ph-back>결과로 돌아가기<\/button>/);
  assert.ok(!a.includes('ec-tag-done'));
  assert.match(b, /data-order="18"/);
  assert.match(b, /독해 18번 <span class="ec-tag ec-tag-done">정답<\/span>/);
});

test('given 결과 when checkItems하면 then exam_check 기준으로 오답·무응답만 틀린 문항이다', () => {
  // given
  const sections = [{ label: '어법', items: [
    { qid: 'g1', num: 1, chosen: 2, answer: 2 },
    { qid: 'g2', num: 2, chosen: 0, answer: 4 },
    { qid: 'g3', num: 3, chosen: 1, answer: 4 }] }];
  // when
  const items = PH.checkItems(sections);
  // then
  assert.deepEqual(items.filter(EC.isWrong).map(it => it.questionId), ['g2', 'g3']);
  assert.deepEqual(items.filter(EC.isBlank).map(it => it.questionId), ['g2']);
  assert.equal(items[0].orderNo, 1);
});

test('given 결과 when summaryHtml하면 then 맨 위 묶음(id=ph-rv-top)에 칩과 버튼이 들어간다', () => {
  // given
  const sections = [{ label: '어휘', items: [{ qid: 'v1', num: 1, chosen: 2, answer: 1 }] }];
  // when
  const html = PH.summaryHtml(sections, '<button data-action="restart">다시 풀기</button>');
  // then
  assert.match(html, /id="ph-rv-top"/);
  assert.match(html, /data-ec-jump="v1"/);
  assert.match(html, /data-action="restart"/);
});

test('given 브라우저 밖 when mount·leave·EC.reset하면 then 오류 없이 아무것도 하지 않는다', () => {
  // given / when / then
  assert.doesNotThrow(() => PH.mount({}, [], {}));
  assert.doesNotThrow(() => PH.leave());
  assert.doesNotThrow(() => EC.reset());
});

test('given 해설·보기별 이유가 있는 결과 when checkItems하면 then exam_check에 해설·왜 틀렸는지를 넘긴다(없으면 null)', () => {
  // given
  const sections = [{ label: '어법', items: [
    { qid: 'g1', num: 1, chosen: 2, answer: 3, whyWrong: '주어가 단수입니다.' },
    { qid: 'r2', num: 2, chosen: 1, answer: 1, explanation: '[오답 분석]\n② 틀림' },
    { qid: 'v3', num: 3, chosen: 0, answer: 4 }] }];
  // when
  const items = PH.checkItems(sections);
  // then
  assert.equal(items[0].whyWrong, '주어가 단수입니다.');
  assert.equal(items[1].explanation, '[오답 분석]\n② 틀림');
  assert.equal(items[2].explanation, null);
  assert.equal(items[2].whyWrong, null);
});
