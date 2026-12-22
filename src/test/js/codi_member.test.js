const assert = require('node:assert/strict');
const test = require('node:test');
const { copyAddress } = require('../../main/resources/static/js/codi_member.js');

test('given 연결 주소 when 복사 then 클립보드에 넣고, 막히면 직접 고르게 한다', async () => {
  // given
  let copied = '', selected = false;
  const input = { value: 'https://feel2real.co.kr/mcp', focus() {}, select() { selected = true; } };
  // when
  const ok = await copyAddress(input, { writeText: async (v) => { copied = v; } });
  const blocked = await copyAddress(input, { writeText: async () => { throw new Error(); } });
  // then
  assert.equal(copied, input.value);
  assert.equal(ok, '주소를 복사했어요.');
  assert.equal(selected, true);
  assert.equal(blocked, '주소를 길게 눌러 복사해 주세요.');
});
