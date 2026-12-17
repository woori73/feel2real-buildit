const { test } = require('node:test');
const assert = require('node:assert/strict');
const lab = require('../../main/resources/static/js/codi_voice_lab.js');

const start = (id, source) => ({ event_type: 'output.transcript.start', transcript_id: id, source });
const delta = (id, text, type) => ({ event_type: 'output.transcript.delta', transcript_id: id, text, transcription_type: type });
const stop = (id) => ({ event_type: 'output.transcript.stop', transcript_id: id });

test('given 대화id와 짧은 열쇠 when SDP 교환 주소를 만들면 then 문서대로 :webrtc?auth_token= 이고 값은 인코딩된다', () => {
  // given
  const id = 'int/1';
  const token = 'auth_tokens/abc';
  // when
  const url = lab.signalingUrl(id, token);
  // then
  assert.equal(url, 'https://generativelanguage.googleapis.com/v1beta/interactions/int%2F1:webrtc?auth_token=auth_tokens%2Fabc');
});

test('given 코디가 말하는 중 원장님 맞장구 when 자막이 겹치면 then 코디 줄은 이어지고 원장님은 다른 줄이다', () => {
  // given
  let t = 0;
  const captions = lab.createRollingCaptions(() => t);
  captions.handleEvent(start('m1', 'model'));
  captions.handleEvent(delta('m1', '오늘 일정은', 'final'));
  // when
  t = 300;
  captions.handleEvent(start('u1', 'user'));
  captions.handleEvent(delta('u1', '응', 'final'));
  t = 600;
  const rows = captions.handleEvent(delta('m1', ' 세 가지예요', 'final'));
  // then
  assert.deepEqual(rows.map((r) => [r.source, r.text]), [['model', '오늘 일정은 세 가지예요'], ['user', '응']]);
});

test('given 임시 자막 when 들어오면 then 화면에 쓰지 않는다', () => {
  // given
  const captions = lab.createRollingCaptions(() => 0);
  captions.handleEvent(start('u1', 'user'));
  // when
  const rows = captions.handleEvent(delta('u1', '유튜', 'interim'));
  // then
  assert.deepEqual(rows, []);
});

test('given 0.9초 넘게 쉬었다 when 같은 사람이 다시 말하면 then 새 줄이고 3줄까지만 남는다', () => {
  // given
  let t = 0;
  const captions = lab.createRollingCaptions(() => t);
  captions.handleEvent(start('m1', 'model'));
  // when
  let rows;
  for (const word of ['하나', '둘', '셋', '넷']) {
    rows = captions.handleEvent(delta('m1', word, 'final'));
    t += 1000;
  }
  // then
  assert.deepEqual(rows.map((r) => r.text), ['둘', '셋', '넷']);
});

test('given 코디가 말하는 중 when 원장님 자막이 시작되면 then 겹침으로 세고 과금초는 누적 최대값이다', () => {
  // given
  const stats = lab.createTalkStats();
  stats.handleEvent(start('m1', 'model'));
  // when
  stats.handleEvent(start('u1', 'user'));
  stats.handleEvent(stop('u1'));
  stats.handleEvent(stop('m1'));
  stats.handleEvent(start('u2', 'user'));
  stats.handleEvent(start('m2', 'model'));
  stats.handleEvent({ event_type: 'interaction.status_update', usage: { total_audio_seconds: 15 } });
  const result = stats.handleEvent({ event_type: 'interaction.completed', usage: { total_audio_seconds: 12, total_audio_video_seconds: 9 } });
  // then
  assert.deepEqual(result, { userTurns: 2, modelTurns: 2, userOverModel: 1, modelOverUser: 1, billedSeconds: 21 });
});

test('given 통계와 시간 when 요약을 만들면 then 숫자와 고정 분류만 담는다', () => {
  // given
  const stats = { userTurns: 3, modelTurns: 4, userOverModel: 1, modelOverUser: 0, billedSeconds: 60.4 };
  // when
  const report = lab.reportOf(stats, 61.6, 1, undefined);
  // then
  assert.deepEqual(report, { seconds: 62, userTurns: 3, modelTurns: 4, userOverModel: 1, modelOverUser: 0, billedSeconds: 60, camera: true, error: null });
});

test('given 카메라 한 장 when 데이터 채널 한도와 비교하면 then JSON 포장까지 넣어 판단하고 한도를 모르면 64KiB다', () => {
  // given / when / then
  assert.equal(lab.frameFits(60000, 0), true);
  assert.equal(lab.frameFits(65500, undefined), false);
  assert.equal(lab.frameFits(200000, 262144), true);
});

test('given 서버 오류 사건 when 분류하면 then 기호를 걸러 짧은 코드만 남긴다', () => {
  // given / when / then
  assert.equal(lab.errorCode({ error: { code: 'RESOURCE_EXHAUSTED' } }), 'RESOURCE_EXHAUSTED');
  assert.equal(lab.errorCode({ error: { message: 'x' } }), 'server_error');
  assert.equal(lab.errorCode({ error: { code: '한글 오류' } }), 'server_error');
});

test('given 대화 열기 실패 상태 when 화면 문구로 바꾸면 then 한도·꺼짐·그 밖을 구분한다', () => {
  // given / when / then
  assert.match(lab.openFailure(429), /무료 사용 한도/);
  assert.match(lab.openFailure(503), /쓸 수 없어요/);
  assert.match(lab.openFailure(502), /시작하지 못했어요/);
});
