const test = require('node:test');
const assert = require('node:assert/strict');
const { wire, mini } = require('../../main/resources/static/js/app_ad.js');

function card() {
  const on = {}, log = [];
  const listen = name => ({ addEventListener: (type, run) => { on[name + ':' + type] = run; } });
  const video = { src: '', dataset: { src: '/ad.mp4' }, currentTime: 7, play() { log.push('play'); return Promise.reject(new Error('막힘')); }, pause() { log.push('pause'); } };
  const close = listen('닫기');
  const box = { ...listen('상자'), querySelector: s => s === 'video' ? video : close, showModal() { log.push('open'); }, close() { log.push('close'); on['상자:close'](); } };
  const opener = listen('카드');
  return { node: { querySelector: s => s === 'dialog' ? box : opener }, on, log, video };
}

test('given 앱 첫 화면 when 아직 안 누르면 then 전체 영상은 받지도 틀지도 않는다', () => {
  // given
  const c = card();
  // when
  wire(c.node);
  // then
  assert.equal(c.video.src, '');
  assert.deepEqual(c.log, []);
});

test('given 영상 카드 when 누르고 닫으면 then 처음부터 틀고 닫을 때 멈춘다', async () => {
  // given
  const c = card();
  wire(c.node);
  // when
  c.on['카드:click']();
  c.on['닫기:click']();
  await Promise.resolve();
  // then
  assert.equal(c.video.src, '/ad.mp4');
  assert.equal(c.video.currentTime, 0);
  assert.deepEqual(c.log, ['open', 'play', 'close', 'pause']);
});

function small(play) {
  const on = {}, log = [];
  const video = { src: '', dataset: { src: '/mini.mp4' }, addEventListener: (type, run) => { on[type] = run; }, play() { log.push('play'); return play(); }, pause() { log.push('pause'); } };
  let look;
  mini(video, (el, run) => { look = run; });
  return { video, on, log, look: v => look(v) };
}

test('given 작은 칸 when 화면에 보이면 then 저절로 틀고, 안 보이면 멈추고, 세 번 뒤에는 쉰다', () => {
  // given
  const m = small(() => Promise.resolve());
  const before = m.video.src;
  // when
  m.look(true);
  m.look(false);
  m.look(true);
  m.on.ended(); m.on.ended(); m.on.ended();
  m.look(true);
  // then
  assert.equal(before, '');
  assert.equal(m.video.src, '/mini.mp4');
  assert.deepEqual(m.log, ['play', 'pause', 'play', 'play', 'play']);
});

test('given 저절로 틀 수 없는 휴대폰 when 화면에 보이면 then 오류 없이 그림이 남는다', async () => {
  // given
  const m = small(() => Promise.reject(new Error('막힘')));
  // when
  m.look(true);
  await new Promise(r => setImmediate(r));
  // then
  assert.deepEqual(m.log, ['play']);
});
