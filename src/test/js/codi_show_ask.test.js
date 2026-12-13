const { test } = require('node:test');
const assert = require('node:assert/strict');
const { frameSize, shouldAttachFrame, dataUrlFile, cameraMessage } = require('../../main/resources/static/js/codi_show_ask.js');

test('given a 4K camera frame when sizing then the long side shrinks to 2000 like photo attachments', () => {
  // given
  const width = 3840, height = 2160;
  // when
  const size = frameSize(width, height);
  // then
  assert.deepEqual(size, { width: 2000, height: 1125 });
});

test('given a small frame or no picture yet when sizing then keep it or return null', () => {
  // given
  const small = [1280, 720], none = [0, 0];
  // when
  const kept = frameSize(...small), missing = frameSize(...none);
  // then
  assert.deepEqual(kept, { width: 1280, height: 720 });
  assert.equal(missing, null);
});

test('given an open camera and a typed question when submitting then attach the current frame', () => {
  // given
  const view = { open: true, ready: true, text: '이거 어떻게 써?', attached: false, blocked: false };
  // when
  const attach = shouldAttachFrame(view);
  // then
  assert.equal(attach, true);
});

test('given no question, a closed camera, a blocked composer or an existing attachment when submitting then do not attach', () => {
  // given
  const base = { open: true, ready: true, text: '이거 어떻게 써?', attached: false, blocked: false };
  const cases = [{ ...base, text: '  ' }, { ...base, open: false }, { ...base, ready: false }, { ...base, blocked: true }, { ...base, attached: true }];
  // when
  const results = cases.map(shouldAttachFrame);
  // then
  assert.deepEqual(results, [false, false, false, false, false]);
});

test('given a JPEG data URL when converting then it becomes a camera JPEG file with the same bytes', async () => {
  // given
  const dataUrl = 'data:image/jpeg;base64,' + Buffer.from([0xff, 0xd8, 0xff, 0xd9]).toString('base64');
  // when
  const file = dataUrlFile(dataUrl, 42);
  // then
  assert.equal(file.name, 'camera-42.jpg');
  assert.equal(file.type, 'image/jpeg');
  assert.deepEqual([...new Uint8Array(await file.arrayBuffer())], [0xff, 0xd8, 0xff, 0xd9]);
});

test('given an empty or non-JPEG data URL when converting then return null', () => {
  // given
  const inputs = ['data:,', 'data:image/png;base64,AAAA', ''];
  // when
  const files = inputs.map(value => dataUrlFile(value));
  // then
  assert.deepEqual(files, [null, null, null]);
});

test('given camera errors when explaining then the person gets one short next step', () => {
  // given
  const errors = [{ name: 'NotAllowedError' }, { name: 'NotFoundError' }, { name: 'NotReadableError' }, { name: 'Unsupported' }, new Error('x')];
  // when
  const messages = errors.map(cameraMessage);
  // then
  assert.match(messages[0], /권한에서 카메라를 허용/);
  assert.match(messages[1], /사진 찍기/);
  assert.match(messages[2], /다른 앱이 카메라/);
  assert.match(messages[3], /사진 찍기/);
  assert.match(messages[4], /다시 눌러/);
});
