'use strict';
// 응시 화면(testprep_run.js) 한국어 글자(2026-12-13 재원생 실증 리허설): 예비고1(PREHIGH)·내신 시험이거나 재원생 앱에서 열면 한국어,
// 회원 TOEIC·iBT·SAT 화면은 영어 그대로. 앱 첫 화면 → 응시 화면 시작 응답 넘기기(TP.handoffView)도 검사한다.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const JS = path.join(__dirname, '../../main/resources/static/js');
const read = file => fs.readFileSync(path.join(JS, file), 'utf8');

// app = true면 재원생 앱 화면(<body data-tp-app>)이다.
function context(app, extra) {
  const body = { appendChild() {}, hasAttribute: name => app && name === 'data-tp-app' };
  const ctx = Object.assign({
    document: { cookie: '', body, addEventListener() {}, getElementById: () => null, createElement: () => ({}), querySelectorAll: () => [] },
    location: { pathname: app ? '/naesintest/app/tp-run' : '/testprep/run', search: '', protocol: 'https:' },
    fetch: async () => ({ ok: false, status: 401 }), addEventListener() {}, URLSearchParams, encodeURIComponent, console
  }, extra || {});
  ctx.window = ctx;
  return ctx;
}

function loadTP(app) {
  const ctx = context(app);
  vm.createContext(ctx);
  vm.runInContext(read('sat_rich.js'), ctx);
  vm.runInContext(read('testprep.js'), ctx);
  return ctx.TP;
}

async function bootRun(attempt, opts) {
  opts = opts || {};
  const PAGE_IDS = ['stage', 'exam-title', 'sec-tabs', 'timer', 'progress', 'btn-submit', 'prev', 'next', 'save-note'];
  const els = {};
  const el = id => els[id] || (els[id] = {
    id, innerHTML: '', textContent: '', disabled: false, dataset: {}, handlers: {},
    classList: { toggle() {} },
    addEventListener(type, fn) { this.handlers[type] = fn; },
    querySelectorAll: () => [],
    querySelector: () => null
  });
  const apiCalls = [];
  const ctx = context(!!opts.app, {
    setInterval: () => 0, clearInterval() {}, setTimeout, clearTimeout, confirm: () => true, alert() {}
  });
  ctx.document.getElementById = id => (PAGE_IDS.includes(id) ? el(id) : null);
  ctx.location.search = '?attempt=' + attempt.attemptId;
  if (opts.storage) ctx.sessionStorage = opts.storage;
  vm.createContext(ctx);
  vm.runInContext(read('sat_rich.js'), ctx);
  vm.runInContext(read('testprep.js'), ctx);
  ctx.TP.loadMe = async () => null;
  ctx.TP.api = async (url, o) => { apiCalls.push(url); return (o && o.method) ? null : attempt; };
  vm.runInContext(read('testprep_run.js'), ctx);
  await new Promise(r => setTimeout(r, 10));
  return { el, apiCalls, stage: () => el('stage').innerHTML, click: async id => { await el(id).handlers.click(); await new Promise(r => setTimeout(r, 10)); } };
}

const q = (id, section, over) => Object.assign({ questionId: id, section, taskType: section === 'VOCAB' ? 'VOCAB_E2S' : 'READ_PASSAGE',
  orderNo: id, prompt: 'Prompt ' + id, audioMode: null, choices: ['a', 'b', 'c', 'd', 'e'], bodyText: null }, over);
const PREHIGH_ATTEMPT = { attemptId: 31, kind: 'PREHIGH', status: 'IN_PROGRESS', title: '예비고1 1부 1회', remainingSec: 1200, savedAnswers: {},
  questions: [q(1, 'READING', { bodyText: 'Passage one.' }), q(2, 'VOCAB')] };
const TOEIC_ATTEMPT = { attemptId: 9, kind: 'TOEIC', status: 'IN_PROGRESS', title: 'TOEIC', remainingSec: 600, savedAnswers: {},
  questions: [q(1, 'READING', { taskType: 'TOEIC_P5', orderNo: 101 }), q(2, 'READING', { taskType: 'TOEIC_P5', orderNo: 102 })] };

test('given 예비고1·내신 시험이나 재원생 앱, when 한국어 화면인지 물으면, then 한국어이고 회원 TOEIC·iBT·SAT는 영어다', () => {
  // given
  const site = loadTP(false);
  const app = loadTP(true);
  // when / then
  assert.strictEqual(site.isKoreanRun('PREHIGH'), true);
  assert.strictEqual(site.isKoreanRun('NAESIN'), true);
  ['TOEIC', 'PRACTICE', 'SAT', 'VOCAB', null].forEach(k => assert.strictEqual(site.isKoreanRun(k), false, String(k)));
  assert.strictEqual(app.isKoreanRun('TOEIC'), true);
  assert.strictEqual(app.isKoreanRun(null), true);
});

test('given 한국어 글자, when 진행·영역·머리말을 만들면, then 「문항 답함」·독해/어휘·「3/21번」이고 TOEIC 번호 머리말은 그대로다', () => {
  // given
  const TP = loadTP(false);
  const ko = TP.runLabels('PREHIGH');
  // when / then
  assert.strictEqual(ko.answered(21, 21), '21 / 21 문항 답함');
  assert.strictEqual(TP.runLabels('TOEIC').answered(0, 21), '0 / 21 answered');
  assert.deepStrictEqual([ko.submit, ko.prev, ko.next, ko.reviewSubmit, ko.saved, ko.loading],
    ['제출', '← 이전', '다음 →', '검토하고 제출', '답 저장됨', '불러오는 중…']);
  assert.strictEqual(TP.sectionName('READING', true), '독해');
  assert.strictEqual(TP.sectionName('VOCAB', true), '어휘');
  assert.strictEqual(TP.sectionName('Part 5', true), 'Part 5');
  assert.strictEqual(TP.sectionName('READING', false), 'READING');
  assert.strictEqual(TP.runQuestionLabel(q(1, 'READING'), 2, 21, true), '독해 · 3/21번');
  assert.strictEqual(TP.runQuestionLabel(q(1, 'READING'), 2, 21, false), 'READING · READ PASSAGE · Q3/21');
  assert.strictEqual(TP.runQuestionLabel(q(1, 'READING', { taskType: 'TOEIC_P5', orderNo: 101 }), 0, 2, true), 'Part 5 · Incomplete Sentences · No. 101');
  assert.strictEqual(TP.runGroupLabel({ start: 2, questions: [q(3, 'READING'), q(4, 'READING'), q(5, 'READING')] }, 21, true), '독해 · 3–5/21번');
});

test('given 예비고1 응시, when 응시 화면을 열고 끝까지 넘기면, then 머리·탭·버튼·저장 표시가 모두 한국어다', async () => {
  // given / when
  const run = await bootRun(PREHIGH_ATTEMPT);
  // then
  assert.strictEqual(run.el('btn-submit').textContent, '제출');
  assert.strictEqual(run.el('progress').textContent, '0 / 2 문항 답함');
  const tabs = run.el('sec-tabs').innerHTML;
  assert.ok(tabs.includes('data-sec="READING">독해<') && tabs.includes('data-sec="VOCAB">어휘<'), tabs);
  assert.ok(run.stage().includes('독해 · 1/2번'));
  assert.ok(run.stage().includes('>← 이전<') && run.stage().includes('>다음 →<'));
  ['Previous', 'Next', 'answered', 'Submit'].forEach(w => assert.ok(!run.stage().includes(w), w));
  // when — 마지막 문항
  await run.click('next');
  // then
  assert.ok(run.stage().includes('>검토하고 제출<'));
});

test('given 회원 TOEIC 응시, when 응시 화면을 열면, then 영어 글자 그대로다', async () => {
  // given / when
  const run = await bootRun(TOEIC_ATTEMPT);
  // then
  assert.strictEqual(run.el('btn-submit').textContent, 'Submit');
  assert.strictEqual(run.el('progress').textContent, '0 / 2 answered');
  assert.ok(run.stage().includes('Next →') && run.stage().includes('Part 5 · Incomplete Sentences · No. 101'));
});

test('given 재원생 앱의 TOEIC 응시, when 응시 화면을 열면, then 버튼은 한국어이고 TOEIC 번호 머리말은 그대로다', async () => {
  // given / when
  const run = await bootRun(TOEIC_ATTEMPT, { app: true });
  // then
  assert.strictEqual(run.el('btn-submit').textContent, '제출');
  assert.ok(run.stage().includes('다음 →') && run.stage().includes('No. 101'));
});

test('given 앱 첫 화면이 넘긴 시작 응답, when 응시 화면을 열면, then 서버에서 다시 읽지 않고 넘긴 응답은 지운다', async () => {
  // given
  const data = { 'tp-attempt:31': JSON.stringify({ at: Date.now(), view: PREHIGH_ATTEMPT }) };
  const storage = { getItem: k => (k in data ? data[k] : null), setItem(k, v) { data[k] = String(v); }, removeItem(k) { delete data[k]; } };
  // when
  const run = await bootRun(PREHIGH_ATTEMPT, { app: true, storage });
  // then
  assert.deepStrictEqual(run.apiCalls.filter(u => u.endsWith('/31')), []);
  assert.ok(!('tp-attempt:31' in data));
  assert.ok(run.stage().includes('Prompt 1'));
});

test('given 넘긴 시작 응답, when 읽으면, then 지난 시간만큼 남은 시간을 줄이고 오래되거나 다른 응시·끝난 응시면 쓰지 않는다', () => {
  // given
  const TP = loadTP(true);
  const raw = at => JSON.stringify({ at, view: { attemptId: 31, status: 'IN_PROGRESS', remainingSec: 100 } });
  // when / then
  assert.strictEqual(TP.handoffView(raw(1000), '31', 3500).remainingSec, 97);
  assert.strictEqual(TP.handoffView(raw(1000), '32', 1500), null);
  assert.strictEqual(TP.handoffView(raw(1000), '31', 1000 + 60001), null);
  assert.strictEqual(TP.handoffView(raw(5000), '31', 1000), null);
  assert.strictEqual(TP.handoffView(JSON.stringify({ at: 1000, view: { attemptId: 31, status: 'SUBMITTED', remainingSec: 0 } }), '31', 1000), null);
  assert.strictEqual(TP.handoffView('not json', '31', 1000), null);
  assert.strictEqual(TP.handoffView(null, '31', 1000), null);
});
