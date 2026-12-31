'use strict';
// 말하기 녹음(testprep_run.js): 「끝내기」를 안 누르고 다음으로 가거나 제출해도 녹음이 멈추고 답이 저장되는지 본다(2026-12-27 실사용에서 발견).
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const JS = path.join(__dirname, '../../main/resources/static/js');
const wait = ms => new Promise(r => setTimeout(r, ms));

async function open() {
  const els = {}, calls = [], recorders = [], tracks = [];
  const make = id => ({ id, innerHTML: '', textContent: '', hidden: true, dataset: {}, handlers: {}, isConnected: true,
    classList: { toggle() {}, add() {}, remove() {} }, addEventListener(t, f) { this.handlers[t] = f; }, querySelectorAll: () => [], querySelector: () => null });
  const el = id => els[id] || (els[id] = make(id));
  class MediaRecorder {
    constructor() { this.state = 'inactive'; this.mimeType = 'audio/webm'; recorders.push(this); }
    start() { this.state = 'recording'; }
    stop() { this.state = 'inactive'; setTimeout(() => { this.ondataavailable({ data: 'x' }); this.onstop(); }, 5); }
  }
  class FileReader { readAsDataURL() { this.result = 'data:audio/wav;base64,AAAA'; setTimeout(() => this.onload(), 5); } }
  const q = (id, type) => ({ questionId: id, orderNo: id, section: 'SPEAKING', taskType: type, prompt: 'p', bodyText: null, audioMode: null, choices: [] });
  const attempt = { attemptId: 1, examCode: 'X', kind: 'PRACTICE', title: 't', status: 'IN_PROGRESS', remainingSec: 600, savedAnswers: {}, questions: [q(1, 'SPEAK_REPEAT'), q(2, 'SPEAK_INTERVIEW')] };
  const ctx = {
    document: { cookie: '', body: { appendChild() {}, hasAttribute: () => false }, addEventListener() {}, createElement: () => ({}), querySelectorAll: () => [],
      getElementById: id => (['wta', 'sbox'].includes(id) ? null : el(id)) },
    location: { pathname: '/testprep/run', search: '?attempt=1', protocol: 'https:' }, fetch: async () => ({ ok: false, status: 401 }), addEventListener() {},
    navigator: { mediaDevices: { getUserMedia: async () => { const t = { stopped: false, stop() { this.stopped = true; } }; tracks.push(t); return { getTracks: () => [t] }; } } },
    MediaRecorder, FileReader, Blob, URLSearchParams, encodeURIComponent, console, setTimeout, clearTimeout, setInterval: () => 0, clearInterval() {}, confirm: () => true, alert() {}
  };
  ctx.window = ctx;
  vm.createContext(ctx);
  ['sat_rich.js', 'testprep.js'].forEach(f => vm.runInContext(fs.readFileSync(path.join(JS, f), 'utf8'), ctx));
  ctx.TP.loadMe = async () => null;
  ctx.TP.speechBlob = async () => ({ size: 10 });
  ctx.TP.api = async (url, o) => {
    if (o && o.method === 'PUT') { const b = JSON.parse(o.body); calls.push('저장 ' + b.questionId); return null; }
    if (o && /submit/.test(url)) { calls.push('제출'); return { attemptId: 1, kind: 'PRACTICE', sections: [] }; }
    return attempt;
  };
  vm.runInContext(fs.readFileSync(path.join(JS, 'testprep_run.js'), 'utf8'), ctx);
  await wait(10);
  return { click: id => el(id).handlers.click(), calls, recorders, tracks };
}

test('given 녹음 중 when 다음 문항으로 가면 then 녹음이 멈추고 앞 문항의 답으로 저장된다', async () => {
  const page = await open();
  await page.click('rec-btn');
  assert.strictEqual(page.recorders[0].state, 'recording');
  page.click('next');
  assert.strictEqual(page.recorders[0].state, 'inactive');
  await wait(750);
  assert.strictEqual(page.tracks[0].stopped, true);
  assert.deepStrictEqual(page.calls, ['저장 1']);
});

test('given 녹음 중 when 바로 제출하면 then 녹음을 저장한 다음에 제출한다', async () => {
  const page = await open();
  await page.click('rec-btn');
  await page.click('btn-submit');
  await wait(50);
  assert.deepStrictEqual(page.calls, ['저장 1', '제출']);
});

test('given 한 번 녹음한 문항 when 끝내고 다시 녹음하면 then 새 녹음이 따로 시작된다', async () => {
  const page = await open();
  await page.click('rec-btn');
  await page.click('rec-btn');
  await wait(30);
  await page.click('rec-btn');
  assert.deepStrictEqual(page.recorders.map(r => r.state), ['inactive', 'recording']);
});
