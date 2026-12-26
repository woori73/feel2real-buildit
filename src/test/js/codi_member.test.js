const assert = require('node:assert/strict');
const test = require('node:test');
const { copyAddress, keepFold, takeAsk, start } = require('../../main/resources/static/js/codi_member.js');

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

test('given 연결 안내 when 접으면 then 다음에도 접혀 있고, 저장소가 막혀도 열린다', () => {
  // given
  const kept = new Map();
  const storage = { getItem: (k) => kept.get(k), setItem: (k, v) => kept.set(k, v), removeItem: (k) => kept.delete(k) };
  const card = () => ({ open: true, addEventListener(_, f) { this.toggle = f; } });
  // when
  const first = card(); keepFold(first, storage); const shown = first.open;
  first.open = false; first.toggle();
  const second = card(); keepFold(second, storage);
  const blocked = card(); keepFold(blocked, null);
  // then
  assert.equal(shown, true);
  assert.equal(second.open, false);
  assert.equal(blocked.open, true);
});

test('given 첫 화면에서 넘긴 질문 when 꺼내면 then 한 번만 나오고 저장소가 막혀도 빈 글이다', () => {
  // given
  const kept = new Map([['codiMemberAsk', '추심 대응']]);
  const storage = { getItem: (k) => kept.get(k), removeItem: (k) => kept.delete(k) };
  // when / then
  assert.equal(takeAsk(storage), '추심 대응');
  assert.equal(takeAsk(storage), '');
  assert.equal(takeAsk(null), '');
});

test('given 함께 채울 신청 화면 when 대화가 열리면 then 화면을 먼저 열고 질문을 보내며, 못 열어도 질문은 간다', async () => {
  // given
  const store = () => { const kept = new Map([['codiMemberAsk', '민원 같이 내 주세요'], ['codiMemberAskSite', 'https://www.fss.or.kr/a']]);
    return { getItem: (k) => kept.get(k) ?? null, removeItem: (k) => kept.delete(k) }; };
  const steps = []; const counted = [];
  // when
  await start(store(), async (url) => { steps.push('open ' + url); }, (text) => steps.push(text), (kind) => counted.push(kind));
  await start(store(), async () => { throw new Error('invalid_url'); }, (text) => steps.push(text));
  await start(store(), undefined, (text) => steps.push(text));
  // then
  assert.deepEqual(counted, ['FSS_START']);
  assert.equal(steps[0], 'open https://www.fss.or.kr/a');
  assert.match(steps[1], /^민원 같이 내 주세요\n\(신청 화면은 이미 위에 열려/);
  assert.deepEqual(steps.slice(2), ['민원 같이 내 주세요', '민원 같이 내 주세요']);
});
