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
