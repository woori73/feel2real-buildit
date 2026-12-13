const { test } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

// 최소 DOM: 이 화면이 쓰는 요소만 흉내 낸다.
function setup() {
  const els = {};
  const el = id => els[id] || (els[id] = {
    id, hidden: false, disabled: false, value: '', textContent: '', files: [], listeners: {},
    options: [], selectedOptions: [{ textContent: '' }],
    setAttribute() {}, removeAttribute() {}, focus() {}, replaceChildren() { this.options = []; },
    add(option) { this.options.push(option); },
    addEventListener(type, fn) { this.listeners[type] = fn; }
  });
  el('uaPhotoForm').hidden = true;
  global.document = { getElementById: el };
  global.window = { addEventListener() {} };
  global.Option = function (text, value) { this.textContent = text; this.value = value; };
  global.URL.createObjectURL = () => 'blob:x';
  delete require.cache[require.resolve(path.resolve(__dirname, '../../main/resources/static/js/codi_grading_photo.js'))];
  require('../../main/resources/static/js/codi_grading_photo.js');
  let answer;
  const pending = new Promise(resolve => { answer = resolve; });
  const ui = window.bindCodiGradingPhoto({
    request: () => pending,
    context: () => ({ work: true, ready: true, businessId: 7, businessName: '시연 사업체' }),
    beginActivity: () => () => {}
  });
  return { els, ui, answer };
}
const tick = () => new Promise(resolve => setImmediate(resolve));

test('given 채점 기록 목록을 불러오는 중 when 빈 사진을 고르고 목록이 늦게 오면 then 용량 안내가 남는다', async () => {
  // given
  const { els, ui, answer } = setup();
  const empty = { size: 0, name: 'empty.jpg', slice: () => ({ arrayBuffer: async () => new ArrayBuffer(0) }) };
  // when
  ui.openFile(empty);
  await tick();
  answer({ targets: [{ gradingId: 9, studentId: 1, photoCount: 0 }], nextBefore: null });
  await tick();
  // then
  assert.match(els.uaPhotoFeedback.textContent, /10MB/);
});

test('given 사진을 고르지 않은 채 when 채점 기록 목록이 오면 then 불러오는 중 안내를 지운다', async () => {
  // given
  const { els, answer } = setup();
  els.uaPhotoOpen.listeners.click();
  assert.equal(els.uaPhotoFeedback.textContent, '채점 기록을 불러오고 있습니다.');
  // when
  answer({ targets: [{ gradingId: 9, studentId: 1, photoCount: 0 }], nextBefore: null });
  await tick();
  // then
  assert.equal(els.uaPhotoFeedback.textContent, '');
});
