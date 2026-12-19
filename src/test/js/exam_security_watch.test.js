const { test } = require('node:test');
const assert = require('node:assert/strict');
const W = require('../../main/resources/static/js/exam_security_watch.js');

const empty = { wifi: [{ id: 'r1', kind: 'router', rssi: -50 }], ble: [{ id: 'b1', kind: 'other', rssi: -80 }] };

test('newSignals: 기준에 있던 신호는 알리지 않는다', () => {
  // given: 빈 교실 기준
  const baseline = W.baselineOf([empty]);
  // when: 같은 신호만 다시 읽음
  const found = W.newSignals(baseline, empty);
  // then
  assert.deepEqual(found, []);
  assert.equal(W.verdict(found).level, 'NONE');
});

test('newSignals: 새 핫스팟·스마트안경은 멀어도, 그 밖의 새 기기는 가까울 때만 알린다', () => {
  // given
  const baseline = W.baselineOf([empty]);
  const during = {
    wifi: [{ id: 'r1', kind: 'router', rssi: -50 }, { id: 'h1', kind: 'hotspot', rssi: -85 }],
    ble: [{ id: 'g1', kind: 'glasses', rssi: -90 }, { id: 'o1', kind: 'other', rssi: -82 }, { id: 'o2', kind: 'other', rssi: -60 }],
  };
  // when
  const found = W.newSignals(baseline, during);
  // then: 먼 기타 기기(o1)는 빠지고 센 것부터
  assert.deepEqual(found.map((s) => s.id), ['o2', 'h1', 'g1']);
});

test('verdict: 알릴 것이 있으면 확인 필요이고 부정행위라고 쓰지 않는다', () => {
  // given
  const signals = [{ source: 'wifi', id: 'h1', kind: 'hotspot', rssi: -55 }];
  // when
  const v = W.verdict(signals);
  // then
  assert.equal(v.level, 'REVIEW');
  assert.equal(v.title, '확인 필요 1건');
  assert.match(v.detail, /핫스팟.*아주 가까움/);
  assert.doesNotMatch(v.title + v.detail, /부정행위/);
});

test('closeness: 신호 세기를 사람 말로 바꾼다', () => {
  // given & when & then
  assert.equal(W.closeness(-55), '아주 가까움');
  assert.equal(W.closeness(-68), '가까움');
  assert.equal(W.closeness(-90), '멂');
  assert.equal(W.closeness(undefined), '세기 모름');
});
