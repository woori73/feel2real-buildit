const assert = require('node:assert/strict');
const test = require('node:test');
const { copyAddress } = require('../../main/resources/static/js/codi_member.js');

test('given 연결 주소 when 복사 then 클립보드에 넣고, 막히면 직접 복사하게 한다', async () => {
  // given
  let copied = '';
  const input = { textContent: 'https://feel2real.co.kr/mcp' };
  // when
  const ok = await copyAddress(input, { writeText: async (v) => { copied = v; } });
  const blocked = await copyAddress(input, { writeText: async () => { throw new Error(); } });
  const muse = await copyAddress({ textContent: '연결해 줘' }, { writeText: async () => {} }, '뮤즈에게 보낼 글을 복사했어요.');
  // then
  assert.equal(muse, '뮤즈에게 보낼 글을 복사했어요.');
  assert.equal(copied, input.textContent);
  assert.equal(ok, '주소를 복사했어요.');
  assert.equal(blocked, '글을 길게 눌러 복사해 주세요.');
});
