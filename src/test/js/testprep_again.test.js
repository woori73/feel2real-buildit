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
