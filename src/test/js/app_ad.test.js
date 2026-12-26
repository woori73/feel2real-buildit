const test = require('node:test');
const assert = require('node:assert/strict');
const { wire } = require('../../main/resources/static/js/app_ad.js');

function card() {
  const on = {}, log = [];
  const listen = name => ({ addEventListener: (type, run) => { on[name + ':' + type] = run; } });
  const video = { src: '', dataset: { src: '/ad.mp4' }, currentTime: 7, play() { log.push('play'); return Promise.reject(new Error('막힘')); }, pause() { log.push('pause'); } };
  const close = listen('닫기');
  const box = { ...listen('상자'), querySelector: s => s === 'video' ? video : close, showModal() { log.push('open'); }, close() { log.push('close'); on['상자:close'](); } };
  const opener = listen('카드');
  return { node: { querySelector: s => s === 'dialog' ? box : opener }, on, log, video };
}

test('given 앱 첫 화면 when 아직 안 누르면 then 영상을 받지도 틀지도 않는다', () => {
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
