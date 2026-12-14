const { test } = require('node:test');
const assert = require('node:assert/strict');
const { splitByDefault, pickRoom, roomOptions, videoAttachmentId, resultMessage, errorMessage, retryable, cardOptions, VIEW_TYPE } =
  require('../../main/resources/static/js/codi_video_to_room.js');

const MB = 1024 * 1024;

test('given 영상 크기 when 나누기 기본값을 정하면 then 30MB가 넘을 때만 켠다', () => {
  // given / when / then
  assert.equal(splitByDefault(31 * MB), true);
  assert.equal(splitByDefault(30 * MB), false);
  assert.equal(splitByDefault(5 * MB), false);
  assert.equal(splitByDefault(25 * MB, 20), true);
});

test('given 방 목록(최근 순) when 고를 방을 정하면 then 지난번 방이 열려 있으면 그 방, 아니면 최근 열린 방, 없으면 기본 방', () => {
  // given
  const rooms = [{ roomId: 3, status: 'CLOSED' }, { roomId: 5, status: 'OPEN' }, { roomId: 9, status: 'OPEN' }];
  // when / then
  assert.equal(pickRoom(rooms, '9'), 9);
  assert.equal(pickRoom(rooms, 3), 5);
  assert.equal(pickRoom(rooms, null), 5);
  assert.equal(pickRoom([], 9), 'default');
  assert.equal(pickRoom([{ roomId: 3, status: 'CLOSED' }]), 'default');
});

test('given 열린 방이 없을 때 when 방 고르기 줄을 만들면 then 「내 비서방 (새로 만들기)」 하나', () => {
  // given / when / then
  assert.deepEqual(roomOptions([]), [{ value: 'default', label: '내 비서방 (새로 만들기)' }]);
  assert.deepEqual(roomOptions([{ roomId: 4, title: '겨울 특강', status: 'OPEN' }, { roomId: 2, title: '닫힌 방', status: 'CLOSED' }]),
    [{ value: '4', label: '겨울 특강' }]);
});

test('given 올린 글 when 나눌 영상 첨부를 찾으면 then 같은 이름의 영상, 없으면 첫 영상', () => {
  // given
  const post = { attachments: [
    { attachmentId: 1, filename: '안내.pdf', contentType: 'application/pdf' },
    { attachmentId: 2, filename: 'a.mp4', contentType: 'video/mp4' },
    { attachmentId: 3, filename: 'b.mov', contentType: 'video/quicktime' }] };
  // when / then
  assert.equal(videoAttachmentId(post, 'b.mov'), 3);
  assert.equal(videoAttachmentId(post, '없음.mp4'), 2);
  assert.equal(videoAttachmentId({ attachments: [] }, 'a.mp4'), null);
});

test('given 올린 결과 when 결과 한 줄을 만들면 then 방 이름과 조각 수', () => {
  // given / when / then
  assert.equal(resultMessage('겨울   특강', 6), '비서방 「겨울 특강」에 올렸어요 · 6조각으로 나눴어요');
  assert.equal(resultMessage('내 비서방', 0), '비서방 「내 비서방」에 올렸어요');
  assert.equal(resultMessage('', 0, '나눌 필요가 없었어요'), '비서방 「비서방」에 올렸어요 · 나눌 필요가 없었어요');
});

test('given 실패 상태 when 안내를 고르면 then 쉬운 한국어와 다시 시도 여부', () => {
  // given / when / then
  assert.match(errorMessage(413, 'upload'), /300MB/);
  assert.match(errorMessage(0, 'upload'), /연결이 끊겼어요/);
  assert.match(errorMessage(503, 'split'), /영상은 올렸어요.*바빠요/);
  assert.match(errorMessage(404, 'upload'), /비서방을 찾을 수 없어요/);
  assert.equal(retryable(0), true);
  assert.equal(retryable(503), true);
  assert.equal(retryable(413), false);
});

test('given 코디가 띄운 보기 카드 when 카드 설정을 읽으면 then 방 번호와 조각 크기(없으면 최근 방·30MB)', () => {
  // given
  const view = { type: VIEW_TYPE, rows: [{ label: 'roomId', value: 7 }, { label: 'splitMb', value: 20 }] };
  // when / then
  assert.equal(VIEW_TYPE, 'ROOM_VIDEO_UPLOAD');
  assert.deepEqual(cardOptions(view), { roomId: 7, splitMb: 20 });
  assert.deepEqual(cardOptions({ type: VIEW_TYPE, rows: [{ label: 'roomId', value: null }, { label: 'splitMb', value: 30 }] }), { roomId: null, splitMb: 30 });
  assert.deepEqual(cardOptions({}), { roomId: null, splitMb: 30 });
});
