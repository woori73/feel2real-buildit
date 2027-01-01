const test = require('node:test');
const assert = require('node:assert/strict');
const { point, gesture, noteOf } = require('../../main/resources/static/js/codi_phone_take.js');

const box = { left: 10, top: 20, width: 100, height: 200 };
const size = { width: 1000, height: 2000 };

test('given a finger on the picture when mapped then it is the same spot on the phone', () => {
  assert.deepEqual(point(box, size, 60, 120), { x: 500, y: 1000 });
  assert.deepEqual(point(box, size, 110, 220), { x: 999, y: 1999 });
  assert.equal(point(box, size, 5, 120), null);
  assert.equal(point(box, null, 60, 120), null);
});

test('given finger down and up when judged then tap, long press and swipe differ', () => {
  const a = { x: 1, y: 2 }, b = { x: 1, y: 900 };
  assert.deepEqual(gesture(a, a, 3, 90), { action: 'tap', x: 1, y: 2 });
  assert.equal(gesture(a, a, 3, 800).action, 'long_press');
  assert.deepEqual(gesture(a, b, 80, 20), { action: 'swipe', x: 1, y: 2, x2: 1, y2: 900, ms: 80 });
  assert.equal(gesture(null, b, 80, 20), null);
});

test('given each phone state when shown then the note says what to do', () => {
  assert.equal(noteOf({ status: 'OK', state: 'on', image: 'x' }), '');
  assert.match(noteOf({ status: 'OK', state: 'off' }), /꺼져/);
  assert.match(noteOf({ status: 'OK', state: 'locked' }), /휴대폰에서 풀어/);
  assert.match(noteOf({ status: 'OK', state: 'closed' }), /웹 일/);
  assert.equal(noteOf({ status: 'UPDATE_NEEDED', message: '올려 주세요' }), '올려 주세요');
  assert.match(noteOf({ status: 'FAILED', message: '' }), /다시 잇고/);
});
