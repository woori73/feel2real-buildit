const { test } = require('node:test');
const assert = require('node:assert/strict');
const { summaryPrompt, authorChip, timeLabel, failure, instructionText, linkLine, postsPath, farFromBottom, outsideSheet } = require('../../main/resources/static/js/codi_assistant_room.js');

test('given 비서방 when 정리 부탁 문장을 만들면 then 방 번호와 네 가지 정리 항목이 들어간다', () => {
  // given
  const room = { roomId: 12, title: '겨울   특강\n준비' };
  // when
  const prompt = summaryPrompt(room);
  // then
  assert.match(prompt, /비서방 「겨울 특강 준비」\(roomId 12\)/);
  assert.match(prompt, /assistant_room_read/);
  for (const part of ['요약', '누가 무엇을 제안', '정하지 못한 질문', '맡으면']) assert.ok(prompt.includes(part), part);
});

test('given 방 번호가 없는 값 when 정리 부탁 문장을 만들면 then 빈 문장', () => {
  // given / when / then
  assert.equal(summaryPrompt(null), '');
  assert.equal(summaryPrompt({ roomId: '3', title: 'x' }), '');
});

test('given 연결 이름이 다른 AI 글 when 칩을 그리면 then 연결 이름을 괄호로 함께 보인다', () => {
  // given
  const post = { authorLabel: '비서', authorKind: 'AI_CONNECTOR', mcpClientName: 'ChatGPT' };
  // when / then
  assert.equal(authorChip(post), '비서 (ChatGPT)');
  assert.equal(authorChip({ authorLabel: 'Claude', authorKind: 'AI_CONNECTOR', mcpClientName: 'Claude' }), 'Claude');
  assert.equal(authorChip({ authorLabel: '원장', authorKind: 'OWNER', mcpClientName: null }), '원장');
});

test('given 서버 한국 시각 when 시각 글자를 만들면 then 월.일 시:분', () => {
  // given / when / then
  assert.equal(timeLabel('2026-12-10T14:03+09:00'), '12.10 14:03');
  assert.equal(timeLabel(''), '');
});

test('given 실패 상태 코드 when 안내를 고르면 then 상황별 한국어 안내', () => {
  // given / when / then
  assert.match(failure(400), /4000자/);
  assert.match(failure(409), /닫힌 방/);
  assert.match(failure(500), /다시 시도/);
});

test('given 링크로 쓴 비서 글 when 칩을 그리면 then 이름 뒤에 (링크)를 붙인다', () => {
  // given
  const post = { authorLabel: '피클', authorKind: 'AI_LINK', mcpClientName: null };
  // when / then
  assert.equal(authorChip(post), '피클 (링크)');
});

test('given 비서 이름과 링크 when 안내문을 만들면 then 링크·이름·규칙·매시간 반복 요청이 들어간다', () => {
  // given
  const url = 'https://feel2real.co.kr/r/' + 'A'.repeat(43);
  // when
  const text = instructionText(' 피클 ', url);
  // then
  assert.equal(text, url + '\n이 링크를 열어 비서방 글을 모두 읽고, 피클 이름으로 의견을 남겨 줘. '
    + '새 글이 없으면 아무것도 올리지 마. 학생 이름·전화번호·비밀번호는 쓰지 마. 잘 되면 매시간 반복 작업으로 등록해 줘.');
});

test('given 써 본 켜진 링크 when 목록 한 줄로 그리면 then 이름·상태·만든 날·마지막 사용·만료가 보이고 주소는 없다', () => {
  // given
  const link = { linkId: 3, label: '그록', status: 'ACTIVE', createdAt: '2026-12-10T14:03:00+09:00',
    lastUsedAt: '2026-12-10T15:00:00+09:00', expiresAt: '2027-01-09T14:03:00+09:00' };
  // when
  const line = linkLine(link);
  // then
  assert.equal(line, '그록 · 켜짐 · 만든 날 12.10 14:03 · 마지막 사용 12.10 15:00 · ~1.9 14:03');
  assert.ok(!line.includes('/r/'));
});

test('given 안 써 본 꺼진 링크 when 목록 한 줄로 그리면 then 꺼짐과 아직 안 씀', () => {
  // given
  const link = { label: '제미나이', status: 'REVOKED', createdAt: '2026-12-10T14:03:00+09:00', lastUsedAt: null,
    expiresAt: '2027-01-09T14:03:00+09:00' };
  // when / then
  assert.equal(linkLine(link), '제미나이 · 꺼짐 · 만든 날 12.10 14:03 · 아직 안 씀 · ~1.9 14:03');
});

test('given 비서방 화면 when 방을 열면 then 비서 링크 칸이 처음부터 펼쳐져 있다', () => {
  // given
  const html = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../main/resources/templates/codi_chat.html'), 'utf8');
  // when
  const tag = html.match(/<details id="codiRoomLinks"[^>]*>/)[0];
  // then
  assert.match(tag, /\sopen>$/);
});

test('given active, revoked and expired links when listing then only active assistants are shown', () => {
  // given
  const { visibleLinks } = require('../../main/resources/static/js/codi_assistant_room.js');
  const list = [{ label: '제미나이', status: 'ACTIVE' }, { label: 'DeepSeek', status: 'REVOKED' }, { label: '뮤즈', status: 'EXPIRED' }];
  // when
  const shown = visibleLinks(list);
  // then
  assert.deepEqual(shown.map(l => l.label), ['제미나이']);
  assert.deepEqual(visibleLinks(undefined), []);
});

test('given 첨부가 붙은 글 when 첨부 줄을 만들면 then 「첨부 N개」와 원장 내려받기 주소, 기간 지난 파일은 주소 없음', () => {
  // given
  const post = { attachments: [
    { attachmentId: 5, filename: '카드내역.xlsx', byteSize: 2048, available: true },
    { attachmentId: 6, filename: '은행.pdf', byteSize: 10, available: false }
  ] };
  // when
  const shown = require('../../main/resources/static/js/codi_assistant_room.js').attachmentLinks(3, post);
  // then
  assert.equal(shown.label, '첨부 2개');
  assert.equal(shown.files[0].href, '/api/dashboard/codi-agent/assistant-rooms/3/attachments/5');
  assert.equal(shown.files[0].size, '2KB');
  assert.equal(shown.files[1].href, '');
});

test('given 첨부 없는 글 when 첨부 줄을 만들면 then 아무것도 보이지 않는다', () => {
  // given / when / then
  assert.equal(require('../../main/resources/static/js/codi_assistant_room.js').attachmentLinks(3, { body: 'x' }).label, '');
});

test('given 방 번호 when 글 주소를 만들면 then 최신 글부터, 더 보기는 가장 오래 본 글 앞부터', () => {
  // given / when / then
  assert.equal(postsPath(3, 0), '/3?newest=true');
  assert.equal(postsPath(3, 120), '/3?newest=true&before=120');
});

test('given 스크롤 위치 when 아래까지 거리를 보면 then 멀 때만 ↓ 단추를 보인다', () => {
  // given
  const top = { scrollHeight: 3000, scrollTop: 0, clientHeight: 800 };
  const bottom = { scrollHeight: 3000, scrollTop: 2150, clientHeight: 800 };
  // when / then
  assert.equal(farFromBottom(top), true);
  assert.equal(farFromBottom(bottom), false);
  assert.equal(farFromBottom(null), false);
});

test('given 비서방 시트 when 시트 바깥 어두운 곳을 누르면 then 닫기 대상이고 시트 안은 아니다', () => {
  // given
  const rect = { left: 0, right: 400, top: 80, bottom: 800 };
  // when
  const above = outsideSheet(rect, 200, 40);
  const inside = outsideSheet(rect, 200, 300);
  // then
  assert.equal(above, true);
  assert.equal(inside, false);
  assert.equal(outsideSheet(null, 1, 1), false);
});

const room = require('../../main/resources/static/js/codi_assistant_room.js');
const MB = 1024 * 1024;

test('given 영상·문서 파일 when 고른 파일을 검사하면 then 영상 300MB·그 밖 10MB·5개 규칙을 지킨다', () => {
  // given
  const ok = [{ name: '화면녹화.MP4', size: 250 * MB }, { name: '카드.xlsx', size: 2 * MB }];
  const bigVideo = [{ name: 'a.mov', size: 301 * MB }];
  const bigPdf = [{ name: 'a.pdf', size: 11 * MB }];
  const six = Array.from({ length: 6 }, (_, i) => ({ name: i + '.png', size: 1 }));
  const wrong = [{ name: 'a.exe', size: 1 }];
  // when / then
  assert.equal(room.checkFiles(ok), '');
  assert.match(room.checkFiles(bigVideo), /300MB/);
  assert.match(room.checkFiles(bigPdf), /10MB/);
  assert.match(room.checkFiles(six), /5개/);
  assert.match(room.checkFiles(wrong), /영상/);
  assert.match(room.checkFiles([{ name: 'a.webm', size: 0 }]), /빈 파일/);
});

test('given 큰 영상 여러 개 when 요청 묶음을 나누면 then 묶음마다 합계가 300MB 이하이고 순서를 지킨다', () => {
  // given
  const files = [{ name: '1.mp4', size: 200 * MB }, { name: '2.mp4', size: 150 * MB }, { name: '3.pdf', size: 5 * MB }];
  // when
  const batches = room.uploadBatches(files);
  // then
  assert.deepEqual(batches.map(b => b.map(f => f.name)), [['1.mp4'], ['2.mp4', '3.pdf']]);
  assert.deepEqual(room.uploadBatches([]), []);
});

test('given 크기·진행 when 글자를 만들면 then KB·MB와 퍼센트·단계', () => {
  // given / when / then
  assert.equal(room.sizeLabel(2048), '2KB');
  assert.equal(room.sizeLabel(12.5 * MB), '12.5MB');
  assert.equal(room.sizeLabel(170 * MB), '170MB');
  assert.equal(room.progressLabel(45, 100, 1, 1), '올리는 중 45%');
  assert.equal(room.progressLabel(1, 2, 2, 3), '올리는 중 50% (2/3)');
  assert.equal(room.progressLabel(0, 0, 1, 1), '올리는 중 0%');
});

test('given 영상 첨부 when 첨부 주소를 만들면 then 재생 주소·내려받기 주소와 30MB 넘으면 나누기 표시', () => {
  // given
  const post = { attachments: [
    { attachmentId: 5, filename: '수업.mp4', contentType: 'video/mp4', byteSize: 170 * MB, available: true },
    { attachmentId: 6, filename: '짧은.webm', contentType: 'video/webm', byteSize: 3 * MB, available: true },
    { attachmentId: 7, filename: '카드.csv', contentType: 'text/csv', byteSize: 500, available: true }] };
  // when
  const { label, files } = room.attachmentLinks(3, post);
  // then
  assert.equal(label, '첨부 3개');
  assert.equal(files[0].href, room.API + '/3/attachments/5');
  assert.equal(files[0].downloadHref, room.API + '/3/attachments/5?download=true');
  assert.equal(files[0].video, true);
  assert.equal(files[0].splittable, true);
  assert.equal(files[1].splittable, false);
  assert.equal(files[2].video, false);
  assert.equal(files[2].downloadHref, room.API + '/3/attachments/7');
  assert.equal(room.splitPath(3, 5), '/3/attachments/5/split');
});

test('given 큰 파일·나누기 실패 상태 when 안내를 고르면 then 상황별 안내', () => {
  // given / when / then
  assert.match(room.failure(413), /300MB/);
  assert.match(room.failure(422), /나누지 못/);
  assert.match(room.failure(503), /잠시 후/);
});

test('given 원장 📎 고르기 창 when accept 목록을 보면 then 영상 형식(MIME)이 들어 있어 안드로이드가 영상을 숨기지 않는다', () => {
  // given
  const { ACCEPT, VIDEO_ACCEPT } = require('../../main/resources/static/js/codi_assistant_room.js');
  // when
  const types = ACCEPT.split(',');
  // then
  for (const type of ['video/*', 'video/mp4', 'video/quicktime', 'video/webm', 'image/jpeg', 'application/pdf', 'text/csv', '.xlsx', '.mp4'])
    assert.ok(types.includes(type), type);
  assert.equal(VIDEO_ACCEPT, 'video/*');
});

test('given 영상·사진 파일 when 영상인지 보면 then 형식이나 이름으로 영상만 고른다', () => {
  // given
  const { isVideoFile } = require('../../main/resources/static/js/codi_assistant_room.js');
  // when / then
  assert.equal(isVideoFile({ name: '20261214_101010.mp4', type: '' }), true);
  assert.equal(isVideoFile({ name: '1000012345', type: 'video/mp4' }), true);
  assert.equal(isVideoFile({ name: 'clip.MOV', type: 'video/quicktime' }), true);
  assert.equal(isVideoFile({ name: '답지.jpg', type: 'image/jpeg' }), false);
  assert.equal(isVideoFile(null), false);
});

test('given 확장자 없는 갤러리 영상 when 올릴 이름을 만들고 검사하면 then 형식으로 확장자를 붙여 통과한다', () => {
  // given
  const { uploadName, checkFiles } = require('../../main/resources/static/js/codi_assistant_room.js');
  const file = { name: '1000012345', type: 'video/mp4', size: 40 * 1024 * 1024 };
  // when
  const name = uploadName(file);
  // then
  assert.equal(name, '1000012345.mp4');
  assert.equal(uploadName({ name: '', type: 'video/webm' }), 'video.webm');
  assert.equal(uploadName({ name: 'a.mov', type: 'video/quicktime' }), 'a.mov');
  assert.equal(checkFiles([file]), '');
  assert.match(checkFiles([{ name: 'clip.3gp', type: 'video/3gpp', size: 10 }]), /mp4·mov·webm/);
});

test('given 30MB보다 큰 영상과 작은 사진 when 올린 뒤 나눌 대상을 고르면 then 큰 영상의 첨부 번호만', () => {
  // given
  const files = [
    { name: 'clip.mp4', type: 'video/mp4', size: 105 * room.MB },
    { name: 'small.mp4', type: 'video/mp4', size: 10 * room.MB },
    { name: 'photo.jpg', type: 'image/jpeg', size: 2 * room.MB },
  ];
  const post = { attachments: [
    { attachmentId: 7, filename: 'clip.mp4', contentType: 'video/mp4' },
    { attachmentId: 8, filename: 'small.mp4', contentType: 'video/mp4' },
    { attachmentId: 9, filename: 'photo.jpg', contentType: 'image/jpeg' },
  ] };
  // when
  const ids = room.splitTargets(files, post);
  // then
  assert.deepEqual(ids, [7]);
});

test('given 서버가 이름을 바꿔 저장 when 나눌 대상을 고르면 then 영상 첨부로 찾는다', () => {
  // given
  const files = [{ name: '1000035496', type: 'video/mp4', size: 105 * room.MB }];
  const post = { attachments: [{ attachmentId: 3, filename: 'video-1.mp4', contentType: 'video/mp4' }] };
  // when / then
  assert.deepEqual(room.splitTargets(files, post), [3]);
});

test('given 올리기 결과 when 한 줄을 만들면 then 성공·조각 수·나누기 실패를 알린다', () => {
  // given / when / then
  assert.equal(room.uploadDoneMessage(0, false), '올렸어요.');
  assert.equal(room.uploadDoneMessage(4, false), '올렸어요. 30MB 이하 4조각으로 나눴어요.');
  assert.match(room.uploadDoneMessage(0, true), /올렸어요\. 30MB로 나누지 못했어요/);
});

test('given 비서 긴 글·짧은 글·원장 글 when 접을지 정하면 then 비서의 긴 글만 접는다', () => {
  // given
  const long = { authorKind: 'AI_LINK', body: '가'.repeat(121) };
  const lines = { authorKind: 'RELAYED', body: '1\n2\n3\n4' };
  const short = { authorKind: 'AI_LINK', body: '짧은 글' };
  const owner = { authorKind: 'OWNER', body: '가'.repeat(500) };

  // when / then
  assert.equal(room.foldBody(long), true);
  assert.equal(room.foldBody(lines), true);
  assert.equal(room.foldBody(short), false);
  assert.equal(room.foldBody(owner), false);
});

