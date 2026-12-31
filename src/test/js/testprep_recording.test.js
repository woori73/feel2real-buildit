'use strict';
// 듣기 녹음(2026-12-30): 녹음 찾기, 틀기, 멈추기, 받지 못했을 때 브라우저 음성으로 넘어가기, 대본의 성우 나라 표시.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const ROOT = path.join(__dirname, '../../main/resources/static');
const read = f => fs.readFileSync(path.join(ROOT, f), 'utf8');

function load(audioList) {
  const players = [];
  function Audio(url) {
    const p = { src: url, heard: [], error: {}, plays: 0, pauses: 0, on: {}, addEventListener(t, f) { p.on[t] = f; }, pause() { p.pauses++; },
      play() { p.plays++; p.heard.push(p.src); return new Promise((ok, no) => { p.reject = no; }); } };
    players.push(p);
    return p;
  }
  const document = { cookie: '', body: { appendChild() {} }, addEventListener() {}, getElementById: () => null, createElement: () => ({}) };
  const window = { addEventListener() {}, TPAudio: audioList };
  const ctx = { window, document, Audio, location: { pathname: '/testprep', search: '', protocol: 'https:' }, fetch: async () => ({ ok: false, status: 401 }), URLSearchParams, encodeURIComponent, console };
  vm.createContext(ctx);
  vm.runInContext(read('js/testprep.js'), ctx);
  return { TP: window.TP, window, players };
}
const Q = { taskType: 'TOEIC_P2', bodyText: 'Where is it?\nA. A desk.\nB. At noon.\nC. Yes.' };
const P3 = { taskType: 'TOEIC_P3', bodyText: 'Questions 32 through 34 refer to the following conversation.\n\nWoman: Hi.\nMan: Hello.\nWoman: Bye.\n[[show]]\n| a | b |' };

test('given 대본, when 한 글자가 바뀌면, then 녹음 이름도 달라진다', () => {
  // given
  const { TP } = load({});
  // when, then
  assert.strictEqual(TP.audioName('Where is it?'), TP.audioName('Where is it?'));
  assert.notStrictEqual(TP.audioName('Where is it?'), TP.audioName('Where is it.'));
});

test('given 녹음이 있는 문항과 없는 문항, when recordingUrl을 부르면, then 주소와 null을 준다', () => {
  // given
  const { TP, window } = load({});
  const name = TP.audioName(TP.speechText(Q));
  window.TPAudio = { [name]: '' };
  // when, then
  assert.strictEqual(TP.recordingUrl(Q), '/testprep/img/audio/' + name + '.m4a?v=20261231');
  assert.strictEqual(TP.recordingUrl(P3), null);
  delete window.TPAudio;
  assert.strictEqual(TP.recordingUrl(Q), null);
});

test('given 틀어 둔 녹음, when 멈추면, then 녹음이 멈추고 그 뒤의 실패로 브라우저 음성이 나오지 않는다', async () => {
  // given
  const { TP, players } = load({});
  let fallback = 0;
  TP.playRecording(['/a.m4a'], () => fallback++);
  // when
  TP.stopSpeech();
  players[0].reject(new Error('aborted'));
  players[0].on.error();
  await new Promise(r => setImmediate(r));
  // then
  assert.deepStrictEqual([players[0].plays, players[0].pauses, fallback], [1, 1, 0]);
});

test('given 받지 못하는 녹음, when 오류가 두 번 와도, then 브라우저 음성으로 한 번만 넘어간다', async () => {
  // given
  const { TP, players } = load({});
  let fallback = 0;
  TP.playRecording(['/a.m4a'], () => fallback++);
  // when
  players[0].on.error();
  players[0].reject(new Error('no source'));
  await new Promise(r => setImmediate(r));
  // then
  assert.strictEqual(fallback, 1);
});

test('given 번호·디렉션·문제 녹음, when 하나씩 끝나면, then 플레이어 하나로 차례대로 튼다', () => {
  // given
  const { TP, players } = load({});
  TP.playRecording(['/69-70.m4a', '/conversation.m4a', '/q.m4a'], () => assert.fail());
  // when
  players[0].on.ended(); players[0].on.ended(); players[0].on.ended();
  // then
  assert.strictEqual(players.length, 1);
  assert.deepStrictEqual(players[0].heard, ['/69-70.m4a', '/conversation.m4a', '/q.m4a']);
});

test('given 받지 못한 번호 녹음, when 오류가 나면, then 건너뛰고 문제 녹음을 한 번만 튼다', async () => {
  // given
  const { TP, players } = load({});
  let fallback = 0;
  TP.playRecording(['/7.m4a', '/q.m4a'], () => fallback++);
  // when
  const reject = players[0].reject;
  players[0].on.error();
  reject(new Error('no source'));
  await new Promise(r => setImmediate(r));
  // then
  assert.deepStrictEqual([players[0].heard, fallback], [['/7.m4a', '/q.m4a'], 0]);
});

test('given 번호를 읽던 중, when 멈추면, then 다음 소리로 넘어가지 않는다', () => {
  // given
  const { TP, players } = load({});
  TP.playRecording(['/7.m4a', '/q.m4a'], () => assert.fail());
  // when
  TP.stopSpeech();
  players[0].on.ended();
  // then
  assert.deepStrictEqual(players[0].heard, ['/7.m4a']);
});

test('given 듣기 묶음, when introUrls를 부르면, then 화면 번호와 디렉션을 준다', () => {
  // given
  const { TP } = load({});
  const names = (taskType, start, count, orderNo) => TP.introUrls({ start, questions: Array(count).fill({ taskType, orderNo }) })
    .map(u => u.replace('/testprep/img/audio-intro/', '').replace(/\.m4a.*/, '')).join(' ');
  // when, then
  assert.strictEqual(names('LISTEN_RESPONSE', 50, 1, 99), '51');
  assert.strictEqual(names('LISTEN_CONVERSATION', 68, 2, 99), '69-70 conversation');
  assert.strictEqual(names('LISTEN_ANNOUNCEMENT', 80, 3, 99), '81-83 announcement');
  assert.strictEqual(names('LISTEN_TALK', 89, 4, 99), '90-93 talk');
  assert.strictEqual(names('LISTEN_TALK', 100, 2, 99), 'talk');
  assert.strictEqual(names('TOEIC_P1', 0, 1, 2), '2');
  assert.strictEqual(names('TOEIC_P2', 3, 1, 7), '7');
  assert.strictEqual(names('TOEIC_P3', 0, 3, 32), '');
  assert.strictEqual(names('VOCAB_E2S', 0, 1, 1), '');
});

test('given 번호와 디렉션 녹음, when 파일을 세면, then 1~100번과 2~4문항 묶음이 모두 있다', () => {
  // given
  const files = new Set(fs.readdirSync(path.join(ROOT, 'testprep/img/audio-intro')));
  // when
  const want = ['conversation', 'announcement', 'talk'];
  for (let a = 1; a <= 100; a++) for (let b = a; b <= Math.min(100, a + 3); b++) want.push(a === b ? String(a) : a + '-' + b);
  // then
  assert.deepStrictEqual(want.filter(n => !files.has(n + '.m4a')), []);
  assert.strictEqual(files.size, want.length);
});

test('given 성우가 정해진 토익 대본, when scriptWithVoices를 부르면, then 성우가 바뀌는 줄 앞에 나라가 붙는다', () => {
  // given
  const { TP, window } = load({});
  window.TPAudio = { [TP.audioName(TP.speechText(Q))]: 'M-Au,W-Am,W-Am,W-Am', [TP.audioName(TP.speechText(P3))]: 'M3,W-Br,M-Cn,W-Br' };
  // when, then
  assert.strictEqual(TP.scriptWithVoices(Q), 'M-Au  Where is it?\nW-Am  A. A desk.\nB. At noon.\nC. Yes.');
  assert.strictEqual(TP.scriptWithVoices(P3).trim(), 'Questions 32 through 34 refer to the following conversation.\n\nW-Br  Woman: Hi.\nM-Cn  Man: Hello.\nW-Br  Woman: Bye.');
});

test('given 녹음이 없는 대본, when scriptWithVoices를 부르면, then 대본 그대로다', () => {
  // given
  const { TP } = load({});
  // when, then
  assert.strictEqual(TP.scriptWithVoices(Q), Q.bodyText);
});

test('given 배포할 녹음 목록, when 파일과 대보면, then 목록과 파일이 같고 대본이 모두 녹음됐다', () => {
  // given
  const { window } = load();
  vm.runInNewContext(read('js/testprep_audio.js'), { window });
  const scripts = JSON.parse(fs.readFileSync(path.join(__dirname, '../../../ops/testprep-audio/scripts.json'), 'utf8'));
  // when
  const files = fs.readdirSync(path.join(ROOT, 'testprep/img/audio')).map(f => f.replace(/\.m4a$/, '')).sort();
  // then
  assert.deepStrictEqual(Object.keys(window.TPAudio).sort(), files);
  assert.deepStrictEqual(scripts.map(s => s.name).sort(), files);
  scripts.filter(s => s.type.startsWith('TOEIC')).forEach(s => {
    const voices = window.TPAudio[s.name].split(',');
    assert.strictEqual(voices.length, s.turns.length, s.name);
    assert.ok(voices.every(v => /^(M3|M-Au|M-Cn|W-Am|W-Br)$/.test(v)) && voices.some(v => v !== 'M3'), s.name);
  });
});
