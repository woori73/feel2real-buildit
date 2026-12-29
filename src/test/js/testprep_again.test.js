'use strict';
// 배포로 서버가 잠깐 멈춘 사이에 시험 화면을 열어도, 단추가 눌리지 않는 화면으로 남지 않아야 한다(원장 2026-12-29).
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const RES = path.join(__dirname, '../../main/resources');
const read = f => fs.readFileSync(path.join(RES, f), 'utf8');
const PAGES = ['templates/testprep/sat_run.html', 'templates/fragments/tp_base.html'];

// 화면에 든 tpAgain을 꺼내 차례로 정해 둔 응답을 돌려주며 실행한다.
async function runAgain(page, statuses) {
  const code = read(page).match(/<script>([\s\S]*?)<\/script>/)[1];
  const seen = { notes: 0, reloads: 0, checks: 0 };
  let after;
  const done = new Promise(r => { after = r; });
  const ctx = {
    document: { createElement: () => ({ style: {}, setAttribute() {} }), body: { appendChild() { seen.notes++; } } },
    location: { href: 'https://x/testprep/run?attempt=1', reload() { seen.reloads++; after(); } },
    setTimeout: fn => setImmediate(fn),
    fetch: () => { const s = statuses[seen.checks++]; return s ? Promise.resolve({ status: s }) : Promise.reject(new Error('끊김')); }
  };
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(code, ctx);
  ctx.tpAgain();
  ctx.tpAgain();
  await done;
  return seen;
}

for (const page of PAGES) {
  test('서버가 돌아올 때까지 기다렸다가 한 번만 다시 연다: ' + page, async () => {
    // given 끊김 → 502 → 정상, when 파일 두 개가 빠져 두 번 불려도
    const seen = await runAgain(page, [0, 502, 200]);
    // then 안내는 하나, 확인은 세 번, 다시 열기는 한 번
    assert.deepStrictEqual(seen, { notes: 1, reloads: 1, checks: 3 });
  });
}

test('시험 화면의 모든 파일은 빠지면 tpAgain을 부른다', () => {
  // given SAT·AP 시험 화면
  const html = read('templates/testprep/sat_run.html') + read('templates/testprep/run.html');
  // when 화면이 받는 파일을 모으면
  const tags = html.match(/<script defer src=[^>]*>|<link rel="stylesheet" href="\/css[^>]*>/g);
  // then 하나도 빠짐없이 되살리는 길이 있다
  assert.ok(tags.length >= 8);
  tags.forEach(t => assert.match(t, /onerror="tpAgain\(\)"/));
});

test('응시를 읽다가 502를 받으면 상태를 함께 알려 준다', async () => {
  // given 502를 주는 서버
  const ctx = { document: { addEventListener() {}, body: null }, fetch: async () => ({ ok: false, status: 502, statusText: 'Bad Gateway', json: async () => { throw new Error(); } }) };
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(read('static/js/testprep.js'), ctx);
  // when 응시를 읽으면 then 화면이 502를 알아볼 수 있다
  await assert.rejects(ctx.TP.api('/api/testprep/attempts/1'), e => e.status === 502);
});

// 푸는 중에 서버가 멈춘 경우
function loadTP() {
  const notes = new Map(), asks = [];
  const ctx = {
    document: { addEventListener() {}, body: { appendChild(n) { n.remove = () => notes.delete(n.id); notes.set(n.id, n); } },
      createElement: () => ({ style: {}, setAttribute() {} }), getElementById: id => notes.get(id) || null },
    addEventListener: t => asks.push(t), removeEventListener: () => asks.pop(), setTimeout
  };
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(read('static/js/testprep.js'), ctx);
  return { TP: ctx.TP, notes, asks };
}
const fail = status => Object.assign(new Error('x'), status ? { status } : {});

test('푸는 중 서버가 멈추면 안내를 띄우고 돌아올 때까지 같은 답을 다시 보낸다', async () => {
  // given 끊김 → 502 → 503 → 저장됨
  const { TP, notes, asks } = loadTP();
  const steps = [fail(), fail(502), fail(503)];
  let sent = 0, seen = [];
  // when
  const result = await TP.untilServed(async () => { sent++; if (steps.length) throw steps.shift(); return '저장'; },
    async () => { seen.push(notes.size + ':' + asks.length); });
  // then 안내는 하나만 떴다가 사라지고, 닫기 전에 묻는 것도 풀린다
  assert.strictEqual(result, '저장');
  assert.strictEqual(sent, 4);
  assert.deepStrictEqual(seen, ['1:1', '1:1', '1:1']);
  assert.strictEqual(notes.size + asks.length, 0);
});

test('서버가 분명히 거절하면 다시 보내지 않고 바로 알린다', async () => {
  for (const status of [401, 409, 410, 500]) {
    // given 거절하는 서버
    const { TP, notes } = loadTP();
    let sent = 0;
    // when then
    await assert.rejects(TP.untilServed(async () => { sent++; throw fail(status); }, async () => {}), e => e.status === status);
    assert.strictEqual(sent + notes.size, 1);
  }
});

test('끝내 돌아오지 않으면 안내를 거두고 오류를 돌려준다', async () => {
  // given 계속 멈춘 서버
  const { TP, notes } = loadTP();
  // when then
  await assert.rejects(TP.untilServed(async () => { throw fail(502); }, async () => {}), e => e.status === 502);
  assert.strictEqual(notes.size, 0);
});

test('시험 화면의 답 저장과 제출은 모두 다시 보내기를 거친다', () => {
  // given 두 시험 화면
  for (const f of ['static/js/sat_run.js', 'static/js/testprep_run.js']) {
    // when 저장·제출 요청을 모으면 then 빠짐없이 untilServed 안에 있다
    const calls = read(f).split('\n').filter(l => /TP\.api\(.*\/(answers|submit)'/.test(l));
    assert.strictEqual(calls.length, 2);
    calls.forEach(l => assert.match(l, /TP\.untilServed\(/));
  }
});
