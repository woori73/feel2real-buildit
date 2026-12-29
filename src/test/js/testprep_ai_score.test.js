'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const SG = require('../../main/resources/static/js/student_global.js');

function load() {
  const window = {}, noop = () => {};
  const el = { addEventListener: noop, setAttribute: noop, style: {}, classList: { add: noop, remove: noop } };
  const document = { addEventListener: noop, querySelector: () => null, querySelectorAll: () => [], getElementById: () => null, createElement: () => el, body: el };
  const ctx = vm.createContext({ window, document, console, URLSearchParams, setTimeout, location: { search: '', href: '' }, fetch: async () => ({ ok: false }) });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/testprep.js'), 'utf8'), ctx);
  const TP = ctx.TP || window.TP;
  TP.window = window;
  return TP;
}

test('given 채점 결과 when 그리면 then 점수·첨삭·고쳐 쓰기 단추가 있고 학생 글의 꺾쇠는 글자로 보인다', () => {
  const TP = load();
  const html = TP.aiScoreHtml({ status: 'DONE', score: 4, heard: null, why: '좋아요', good: ['예의'], fix: [{ from: '<b>can sent', to: 'were sent', why: '시제' }], next: '연결어' }, true);
  assert.match(html, /<b>4<\/b>/);
  assert.match(html, /&lt;b&gt;can sent/);
  assert.match(html, /data-rewrite/);
  assert.match(html, /공식 점수가 아닙니다/);
  assert.doesNotMatch(TP.aiScoreHtml({ status: 'PENDING' }, true), /data-rewrite/);
});

test('given 예전 해설 when 앞머리를 걷으면 then 채점 안 함 문구만 빠진다', () => {
  const TP = load();
  assert.strictEqual(TP.withoutManualNote('자동 채점 없음(녹음 후 수동 검토).\n대본: Hi.'), '대본: Hi.');
  assert.strictEqual(TP.withoutManualNote('정답 (A)'), '정답 (A)');
});

test('given 소리 값 when WAV로 바꾸면 then 16kHz 한 줄 머리글과 범위를 넘지 않는 값이 된다', () => {
  const TP = load();
  const v = new DataView(TP.wavBytes([0, 2, -2], 16000));
  assert.strictEqual(v.byteLength, 50);
  assert.strictEqual(v.getUint32(24, true), 16000);
  assert.strictEqual(v.getInt16(46, true), 32767);
  assert.strictEqual(v.getInt16(48, true), -32768);
});

test('given 토플·SAT 세트 when 목록을 그리면 then 짧은 우리말 이름과 상태에 맞는 단추가 보인다', () => {
  const toefl = { examCode: 'TP-PRACTICE-2026-SET03', kind: 'PRACTICE', questionCount: 120, timeLimitSec: 5400, state: 'DONE', attemptId: 7, band: 4.5 };
  assert.strictEqual(SG.name(toefl), '토플 3회');
  assert.strictEqual(SG.name({ ...toefl, examCode: 'TP-PRACTICE-2026-MINI' }), '토플 1회 (짧은 맛보기)');
  assert.strictEqual(SG.name({ examCode: 'TP-SAT-PRAC-01', kind: 'SAT' }), 'SAT 연습 1회');
  assert.strictEqual(SG.name({ examCode: 'TP-SAT-FULL-02', kind: 'SAT' }), 'SAT 실전 2회');
  assert.strictEqual(SG.name({ examCode: 'TP-SAT-MINI-02', kind: 'SAT' }), 'SAT 짧은 세트 2');
  assert.match(SG.row(toefl), /예상 밴드 4\.5 \/ 6.*결과.*다시 풀기/s);
  assert.match(SG.row({ ...toefl, state: 'IN_PROGRESS' }), /이어 풀기/);
  assert.strictEqual(SG.runUrl('SAT', 3), '/naesintest/app/sat-run?attempt=3');
});

test('given 값이 드는 세트와 다시 채점 when 그리면 then 누르기 전에 값과 남은 포인트가 보이고 무료면 값이 없다', () => {
  const TP = load();
  const set = { examCode: 'TP-PRACTICE-2026-SET03', kind: 'PRACTICE', questionCount: 120, timeLimitSec: 5400, state: 'NEW', price: 6000 };
  assert.match(SG.info(set), /6,000포인트/);
  assert.strictEqual(SG.name({ examCode: 'TP-TOEIC-FULL-01', kind: 'TOEIC' }), '토익 실전 1회');
  assert.strictEqual(SG.name({ examCode: 'TP-TOEIC-RC-04', kind: 'TOEIC' }), '토익 읽기 4회');
  assert.match(SG.ask(set, 7000), /토플 3회는 6,000포인트예요\. 지금 7,000포인트가 있어요/);
  assert.doesNotMatch(SG.info({ ...set, price: 0 }), /포인트/);
  assert.strictEqual(TP.rewriteLabel({ rewrite: 200, points: 500 }), '다시 채점받기 (200포인트)');
  assert.strictEqual(TP.rewriteLabel({ rewrite: 0, points: null }), '다시 채점받기');
});

test('given 토익 10문제 연습 when 목록을 그리면 then 맨 위에 무료로 보이고 푼 뒤에는 점수 대신 맞힌 개수가 보인다', () => {
  const drill = { examCode: 'TP-TOEIC-DRILL-01', kind: 'TOEIC', title: '토익 연습 1 · 동사의 시제와 태', questionCount: 10, timeLimitSec: 600, state: 'DONE', attemptId: 3, score: null, correct: 8, price: 0 };
  const full = { examCode: 'TP-TOEIC-FULL-01', kind: 'TOEIC', questionCount: 200, timeLimitSec: 7200, state: 'NEW', price: 6000 };
  assert.deepStrictEqual(SG.order([full, drill]), [drill, full]);
  assert.match(SG.row(drill), /토익 연습 1 · 동사의 시제와 태.*10문항 · 10분<.*8개 맞음/s);
});

test('given 채점받는 문항이 있는 해설 when 바로 가기를 그리면 then 그 문항만 단추로 나온다', () => {
  const TP = load();
  const html = TP.openJumpHtml([{ questionId: 1, orderNo: 1, taskType: 'READ_PASSAGE' }, { questionId: 9, orderNo: 17, taskType: 'SPEAK_REPEAT', ai: {} }]);
  assert.match(html, /data-open-jump="9"[^>]*>17번 따라 말하기/);
  assert.doesNotMatch(html, /data-open-jump="1"/);
  assert.strictEqual(TP.openJumpHtml([{ questionId: 1, orderNo: 1 }]), '');
});

test('given 막 열린 해설 when 바로 가기를 누르면 then 곧바로 가고 자리를 두 번 더 맞추며, 사람이 화면을 움직이면 그만 맞춘다', () => {
  // given
  const TP = load();
  const later = [], on = {}, went = [];
  const card = { scrollIntoView: (o) => went.push(o.behavior) };
  TP.window.addEventListener = (k, f) => { on[k] = f; };
  // when
  TP.jumpTo(card, (f) => later.push(f));
  later[0]();
  on.touchmove();
  later[1]();
  // then
  assert.deepStrictEqual(went, ['instant', 'instant']);
});

test('given AP 에세이 채점 when 그리면 then 6점 만점이고 College Board 기준이라고 적는다', () => {
  const TP = load();
  const html = TP.aiScoreHtml({ status: 'DONE', score: 5, good: [], fix: [] }, true, 'AP_LANG_ARGUMENT');
  assert.match(html, /\/ 6 예상 점수/);
  assert.match(html, /College Board가 공개한/);
  assert.match(TP.openJumpHtml([{ ai: {}, taskType: 'AP_LANG_ARGUMENT', questionId: 1, orderNo: 48 }]), /에세이 점수 보기.*논증/);
  assert.strictEqual(TP.isEssay('AP_LANG_READING'), false);
});

test('given AP 점수 when 에세이 채점 전이면 then 환산 점수를 비우고, 끝나면 100점 환산을 보인다', () => {
  const TP = load();
  const mc = { section: 'MC', correct: 36, autoCount: 45, totalCount: 45 }, essay = { section: 'ESSAY', totalCount: 3 };
  assert.match(TP.apScoreHtml({ totalScaled: null, sections: [mc, essay] }), /채점 중/);
  const done = TP.apScoreHtml({ totalScaled: 69, sections: [{ ...mc, scaled: 36, scaleMax: 45 }, { ...essay, scaled: 33, scaleMax: 55 }] });
  assert.match(done, /69 \/ 100/);
  assert.match(done, /33 \/ 55/);
  assert.match(TP.apScoreHtml({ totalScaled: null, sections: [{ ...mc, correct: 2, autoCount: 3 }] }), /2 \/ 3/); // 틀린 문항만 다시 풀기
});

test('given AP 남은 시간 when 영역별로 보면 then 객관식은 에세이 135분을 뺀 시간이다', () => {
  const TP = load();
  assert.strictEqual(TP.apLeft(11700, 'MC'), 3600);
  assert.strictEqual(TP.apLeft(8000, 'MC'), 0);
  assert.strictEqual(TP.apLeft(8000, 'ESSAY'), 8000);
  // 경제는 객관식 70분, 서술형 60분이고 서술형 번호는 1번부터다.
  const econ = [{ taskType: 'AP_MICRO_MC', section: 'MC' }, { taskType: 'AP_MICRO_FRQ', section: 'ESSAY', orderNo: 61 }];
  assert.strictEqual(TP.apLeft(7800, 'MC', TP.apEssaySec(econ)), 4200);
  assert.strictEqual(TP.apNo(econ[1], 60), 1);
  assert.match(TP.apScoreHtml({ totalScaled: null, sections: [] }, true), /객관식 67%, 서술형 33%/);
});

test('given AP 미적분 when 화면 글자를 만들면 then 객관식 100분, 계산기 구간, 수식 자리가 맞다', () => {
  const TP = load();
  // given
  const calc = [{ taskType: 'AP_CALCAB_MC', section: 'MC', orderNo: 1 }, { taskType: 'AP_CALCAB_FRQ', section: 'ESSAY', orderNo: 43 }];
  // when / then
  assert.strictEqual(TP.apLeft(11400, 'MC', TP.apEssaySec(calc)), 6000);
  assert.strictEqual(TP.apNo(calc[1], 42), 1);
  assert.deepStrictEqual([29, 30, 42, 44, 45].map(orderNo => TP.calcNote({ taskType: 'AP_CALCBC_MC', orderNo }).slice(3)),
    ['계산기 없이', '계산기 사용', '계산기 사용', '계산기 사용', '계산기 없이']);
  assert.strictEqual(TP.calcNote({ taskType: 'AP_MICRO_MC', orderNo: 30 }), '');
  assert.match(TP.apScoreHtml({ totalScaled: 70, sections: [{ section: 'MC', correct: 21, autoCount: 42, scaled: 25, scaleMax: 50 }] }, true), /객관식 50%, 서술형 50%/);
  const parts = TP.mathParts('Let \\(f(x)=x^2\\). \\[\\int_0^1 f\\] End $5');
  assert.deepStrictEqual(Array.from(parts, p => [p.tex, p.block]), [[undefined, undefined], ['f(x)=x^2', false], [undefined, undefined], ['\\int_0^1 f', true], [undefined, undefined]]);
});

test('given 통계·심리학·화학·물리 when 형식을 찾으면 then 공식 문항 수와 시간이 나온다', () => {
  const TP = load();
  // given
  const total = { STAT: 180, PSYCH: 160, CHEM: 195, PHYS1: 180 };
  // when / then
  Object.entries(total).forEach(([c, min]) => {
    const f = TP.apFormat('TP-AP-' + c + '-01');
    assert.strictEqual(f.mcMin + f.frqMin, min, c);
    assert.strictEqual(TP.apNo({ taskType: 'AP_' + c + '_FRQ', section: 'ESSAY', orderNo: f.mc + 2 }, 0), 2);
    assert.strictEqual(TP.apEssaySec([{ taskType: 'AP_' + c + '_MC' }]), f.frqMin * 60);
  });
  assert.strictEqual(TP.apFormat('TP-AP-LANG-01'), null);
  assert.strictEqual(TP.apFormat('TP-SAT-FULL-01'), null);
});

test('given AP 세트 when 학생 앱 이름을 만들면 then 회차가 보인다', () => {
  assert.strictEqual(SG.name({ examCode: 'TP-AP-LANG-02', kind: 'AP' }), 'AP 영어(언어와 작문) 2회');
});

test('given 심리학 서술형 자료 when 소제목을 굵게 하면 then 제목만 있는 줄만 바뀐다', () => {
  // given
  const html = 'Read the source.\nSource 1\nIntroduction\nMethod matters here.\nMethod\nEach person read.';
  // when
  const out = load().sourceHeads(html);
  // then
  assert.strictEqual(out.split('src-head').length - 1, 3);
  assert.ok(out.includes('\nMethod matters here.\n'));
});
