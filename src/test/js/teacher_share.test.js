const test = require('node:test');
const assert = require('node:assert/strict');
const { wire, change } = require('../../main/resources/static/js/teacher_share.js');

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 27_0 like Mac OS X)';
const pixels = (value, changed = 0) => Uint8ClampedArray.from({ length: 16 * 32 * 4 }, (_, i) => (i / 4 < changed ? 255 : value));

function scene({ userAgent = IPHONE, capture = true, refuse = false } = {}) {
  const make = () => ({ hidden: true, textContent: '', on: {}, addEventListener(k, f) { this.on[k] = f; } });
  const el = { taShare: make(), taShareName: make(), taShareLine: make() }, sent = [], track = { on: {}, stopped: false, stop() { this.stopped = true; }, addEventListener(k, f) { this.on[k] = f; } };
  const s = { el, sent, track, frame: pixels(0), ticks: null };
  s.doc = { hidden: false, on: {}, getElementById: (id) => el[id], addEventListener(k, f) { this.on[k] = f; },
    createElement: (tag) => tag === 'video' ? { videoWidth: 1179, videoHeight: 2556, play: async () => {} }
      : { getContext: () => ({ drawImage() {}, getImageData: () => ({ data: s.frame }) }), toBlob(done) { done({ w: this.width, h: this.height }); } } };
  const nav = { userAgent, platform: '', maxTouchPoints: 5, mediaDevices: capture ? { getDisplayMedia: async () => { if (refuse) throw new Error('no'); return { getTracks: () => [track], getVideoTracks: () => [track] }; } } : {} };
  s.api = wire(s.doc, nav, async (url, options) => { sent.push([options.method, url, options.body]); return true; },
    { setInterval: (f) => { s.ticks = f; return 1; }, clearInterval: () => { s.ticks = null; } });
  return s;
}
const settle = () => new Promise((r) => setTimeout(r, 5));

test('given 안드로이드 when 열면 then 단추를 보이지 않는다', () => {
  // given / when
  const s = scene({ userAgent: 'Mozilla/5.0 (Linux; Android 16)' });
  // then
  assert.equal(s.api, null);
  assert.equal(s.el.taShare.hidden, true);
});

test('given 화면 공유가 없는 아이폰 when 누르면 then 무엇을 하면 되는지 알려 준다', async () => {
  // given
  const s = scene({ capture: false });
  // when
  await s.el.taShare.on.click();
  // then
  assert.match(s.el.taShareLine.textContent, /사파리에서.*iOS 27/);
  assert.equal(s.sent.length, 0);
});

test('given 공유 중 when 화면이 바뀌면 then 다른 화면은 새 장으로, 조금 바뀐 것은 덮어쓰고, 그대로면 보내지 않는다', async () => {
  // given
  const s = scene();
  await s.el.taShare.on.click(); await settle();
  // when
  await s.api.send();
  s.frame = pixels(0, 20); await s.api.send();
  s.frame = pixels(200); await s.api.send();
  // then
  assert.deepEqual(s.sent.map((x) => x[1]), ['/api/codi/phone/view?same=false', '/api/codi/phone/view?same=true', '/api/codi/phone/view?same=false']);
  assert.equal(s.sent[0][2].h, 1280);
});

test('given 공유 중 when 멈추거나 아이폰이 끝내면 then 보낸 화면을 지우라고 한다', async () => {
  for (const end of [(s) => s.el.taShare.on.click(), (s) => s.track.on.ended()]) {
    // given
    const s = scene();
    await s.el.taShare.on.click(); await settle();
    // when
    await end(s);
    // then
    assert.equal(s.sent.at(-1)[0], 'DELETE');
    assert.equal(s.track.stopped, true);
    assert.equal(s.ticks, null);
    assert.equal(s.el.taShareName.textContent, '화면 공유');
  }
});

test('given 다른 앱에 다녀옴 when 돌아오면 then 그동안 보냈는지 사실대로 말한다', async () => {
  // given
  const s = scene();
  await s.el.taShare.on.click(); await settle();
  // when
  s.doc.hidden = true; s.doc.on.visibilitychange();
  s.frame = pixels(200); await s.api.send();
  s.doc.hidden = false; s.doc.on.visibilitychange();
  const sentAway = s.el.taShareLine.textContent;
  s.doc.hidden = true; s.doc.on.visibilitychange();
  s.doc.hidden = false; s.doc.on.visibilitychange();
  // then
  assert.match(sentAway, /1번 보냈어요/);
  assert.match(s.el.taShareLine.textContent, /보내지 못했어요/);
});

test('given 거절 when 누르면 then 켜지지 않는다', async () => {
  // given
  const s = scene({ refuse: true });
  // when
  await s.el.taShare.on.click();
  // then
  assert.equal(s.ticks, null);
  assert.match(s.el.taShareLine.textContent, /시작하지 않았어요/);
  assert.equal(change(null, s.frame), 'new');
});
