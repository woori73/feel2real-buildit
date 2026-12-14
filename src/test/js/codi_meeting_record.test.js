const { test } = require('node:test');
const assert = require('node:assert/strict');
const { clock, recordingFormat } = require('../../main/resources/static/js/codi_meeting_record.js');

test('given 녹음한 초 when 시간을 보이면 then 분:초, 한 시간 넘으면 시:분:초', () => {
  // given / when / then
  assert.equal(clock(0), '0:00');
  assert.equal(clock(65.9), '1:05');
  assert.equal(clock(3725), '1:02:05');
  assert.equal(clock(-3), '0:00');
  assert.equal(clock('x'), '0:00');
});

test('given 앱에서 녹음한 형식 when 서버 형식으로 바꾸면 then webm·m4a만 받고 나머지는 null', () => {
  // given / when / then
  assert.equal(recordingFormat('audio/webm;codecs=opus'), 'webm');
  assert.equal(recordingFormat('audio/mp4'), 'm4a');
  assert.equal(recordingFormat('audio/wav'), null);
  assert.equal(recordingFormat(''), null);
});
