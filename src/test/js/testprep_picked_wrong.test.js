'use strict';
// 복습 화면: 틀린 객관식에서 「내가 고른 보기가 왜 틀렸는지」를 해설에서 찾아 따로 보여 주는지 검사한다.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const JS = path.join(__dirname, '../../main/resources/static/js');
const read = file => fs.readFileSync(path.join(JS, file), 'utf8');

function page(search, apiResult) {
  const els = {};
  const el = id => els[id] || (els[id] = { id, innerHTML: '', textContent: '' });
  const ctx = {
    document: { cookie: '', body: { appendChild() {} }, addEventListener() {}, getElementById: el, createElement: () => ({}) },
    location: { pathname: '/testprep/review', search, protocol: 'https:' },
    fetch: async () => ({ ok: false, status: 401 }),
    addEventListener() {}, URLSearchParams, encodeURIComponent, console
  };
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(read('testprep.js'), ctx);
  ctx.TP.user = { loginId: 'student' };
  ctx.TP.loadMe = async () => ctx.TP.user;
  ctx.TP.api = async () => apiResult;
  return { ctx, el, run: async file => { vm.runInContext(read(file), ctx); await new Promise(r => setTimeout(r, 10)); } };
}

const DETAILED = '정답 (B) The machines will be paid for in a different way.\n'
  + '근거: "will no longer accept coins" (더 이상 동전을 받지 않습니다)\n'
  + '풀이: 결제 방법이 바뀐다는 공지다.\n'
  + '오답 풀이\n'
  + '(A) "Prices remain unchanged" — 가격은 그대로라고 했다(내용과 반대).\n'
  + '(C) 정문 옆에 있는 것은 충전 키오스크다(본문 단어 반복 함정).\n'
  + '(D) 학생증을 새로 바꾼다는 내용은 없다(언급 없음).\n'
  + '[어휘] kiosk 무인 단말기';

test('given 「오답 풀이」 아래 보기별 줄이 있는 해설, when pickedWrongReason에 고른 글자를 주면, then 그 보기 줄의 이유만 돌려준다', () => {
  // given
  const { ctx } = page('', null);
  // when
  const reason = ctx.TP.pickedWrongReason(DETAILED, 'C');
  // then
  assert.strictEqual(reason, '정문 옆에 있는 것은 충전 키오스크다(본문 단어 반복 함정).');
});

test('given 한 줄 「오답: (B) … (C) …」 형식 해설, when pickedWrongReason을 부르면, then 고른 글자 뒤 이유를 다음 글자 앞까지 돌려준다', () => {
  // given
  const { ctx } = page('', null);
  const inline = '정답 (A)\n근거: "By asking friends"\n오답: (B) 응답 수를 말한다. (C) 장소를 말한다.';
  // when / then
  assert.strictEqual(ctx.TP.pickedWrongReason(inline, 'B'), '응답 수를 말한다.');
  assert.strictEqual(ctx.TP.pickedWrongReason(inline, 'C'), '장소를 말한다.');
});

test('given 오답 줄이 없는 해설·정답 글자·빈 답, when pickedWrongReason을 부르면, then null을 돌려준다', () => {
  // given
  const { ctx } = page('', null);
  // when / then
  assert.strictEqual(ctx.TP.pickedWrongReason('정답 (A). 근거만 있다.', 'B'), null);
  assert.strictEqual(ctx.TP.pickedWrongReason(DETAILED, 'B'), null);
  assert.strictEqual(ctx.TP.pickedWrongReason(DETAILED, ''), null);
  assert.strictEqual(ctx.TP.pickedWrongReason(null, 'A'), null);
});

test('given iBT 응시에서 한 문항은 (C)를 골라 틀리고 한 문항은 맞힌 기록, when 복습 화면을 그리면, then 틀린 문항에만 「내가 고른 (C)가 틀린 이유」 칸이 해설 위에 나온다', async () => {
  // given
  const item = over => Object.assign({ questionId: 1, section: 'READING', taskType: 'READ_DAILY_LIFE', prompt: 'What change is announced?', bodyText: null,
    audioMode: 'NONE', choices: ['a', 'b', 'c', 'd'], yourAnswer: 'B', correctAnswer: 'B', isCorrect: true, autoScore: true, explanation: DETAILED, orderNo: 1 }, over);
  const p = page('?attempt=3', { kind: 'PRACTICE', examTitle: 'iBT Set 12', submittedAt: '', overtime: false, overallBand: 4, accuracy: 50, bandDisclaimer: 'x',
    sections: [{ section: 'READING', band: 4, correct: 1, autoCount: 2 }],
    items: [item({ questionId: 1, orderNo: 1, yourAnswer: 'C', isCorrect: false }), item({ questionId: 2, orderNo: 2 })] });
  // when
  await p.run('testprep_review.js');
  // then
  const html = p.el('rv-items').innerHTML;
  const picked = '<div class="rv-picked"><strong>✘ 내가 고른 (C)가 틀린 이유</strong><span>정문 옆에 있는 것은 충전 키오스크다(본문 단어 반복 함정).</span></div>';
  assert.strictEqual(html.split('class="rv-picked"').length - 1, 1);
  assert.ok(html.indexOf(picked) > 0 && html.indexOf(picked) < html.indexOf('💡'));
});

test('given 새 형식과 예전 영어 형식 해설, when choiceReason을 부르면, then 정답은 근거·풀이를, 오답은 그 보기가 틀린 이유를 돌려준다', () => {
  // given
  const { ctx } = page('', null);
  const old = '[Craft and Structure] Choice C is the best answer because the examples show survival. Choice A is incorrect because it states the opposite. Choice B is incorrect because nothing concerns choice. — 한글 요약';
  // when / then
  assert.match(ctx.TP.choiceReason(DETAILED, 'B', 'B'), /^근거: [\s\S]*\n풀이: 결제 방법이 바뀐다는 공지다\.$/);
  assert.strictEqual(ctx.TP.choiceReason(DETAILED, 'D', 'B'), '학생증을 새로 바꾼다는 내용은 없다(언급 없음).');
  assert.strictEqual(ctx.TP.choiceReason(old, 'C', 'C'), 'the examples show survival.');
  assert.strictEqual(ctx.TP.choiceReason(old, 'A', 'C'), 'it states the opposite.');
  assert.strictEqual(ctx.TP.choiceReason('해설 없음', 'A', 'C'), null);
});
