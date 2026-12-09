const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const source = fs.readFileSync(
  path.resolve(__dirname, '../../main/resources/static/js/parent_notices.js'), 'utf8');
const wait = () => new Promise(resolve => setImmediate(resolve));

async function setup(key, search, getMonthly, nativeOpen) {
  const ids = new Map();
  const posted = [];
  const shared = [];
  const clipboard = [];
  const node = () => ({
    value: '', textContent: '', hidden: true, checked: false,
    children: [], events: {},
    addEventListener(event, fn) { this.events[event] = fn; },
    append(...nodes) { this.children.push(...nodes); },
    appendChild(child) { this.append(child); },
    replaceChildren() { this.children = []; },
    focus() {}, select() {}
  });
  const get = id => {
    if (!ids.has(id)) ids.set(id, node());
    return ids.get(id);
  };
  get('pnKind').value = 'NOTICE';
  get('pnTitle').value = '공지';
  const head = node();
  const document = {
    head, getElementById: get, createElement: node,
    addEventListener(event, fn) { this[event] = fn; }
  };
  let issues = 0;
  const context = vm.createContext({
    window: { Capacitor: {isPluginAvailable: () => Boolean(nativeOpen), Plugins:{CodiKakaoShare:{open:nativeOpen}}}, Kakao: { init(key) { assert.equal(key, 'public-js-key'); },
      Share: { sendDefault(message) { shared.push(message); } } } },
    document,
    location: { origin: 'https://feel2real.co.kr', search: search || '' },
    URLSearchParams, URL,
    navigator: { clipboard: { async writeText(value) { clipboard.push(value); } },
      async share(value) { shared.push(value); } },
    crypto: { randomUUID: () => 'd1c86876-1c4b-4cec-96ac-2a3f4a23fbd4' },
    fetchAuth: async (url, opts) => {
      if (url.endsWith('/monthly-confirmed')) {
        if (getMonthly) return getMonthly();
        return { ok: true, json: async () => ({ monthlyConfirmed: 0 }) };
      }
      if (url.endsWith('/share')) { issues++; return {ok: true, json: async () => ({shareUrl: '/parent-notices/read/example'})}; }
      if (opts.method === 'POST') {
        const draft = JSON.parse(opts.body);
        posted.push(draft);
        return {ok: true, json: async () => ({...draft, id: 'test-draft'})};
      }
      return { ok: true, json: async () => ({ javascriptKey: key, drafts: [{
        id: '6f1c2b3a-0000-4000-8000-000000000001', kind: 'NOTICE', source: 'MCP', title: '예시 공지', body: '12월은 정상 수업입니다.',
        createdAt: '2026-11-18T00:00:00Z'
      }] }) };
    }
  });
  vm.runInContext(fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/codi_kakao_share.js'), 'utf8'), context);
  vm.runInContext(source, context);
  document.DOMContentLoaded();
  await wait();
  return { get, head, posted, shared, clipboard, issues:() => issues };
}

test('greeting draft from MCP becomes editable and creates an idempotent dashboard save', async () => {
  const { get, posted } = await setup('');
  const draftButton = get('pnDrafts').children[0].children[0];
  draftButton.events.click();
  assert.equal(get('pnPreview').textContent, '12월은 정상 수업입니다.');
  for (let i = 0; i < 2; i++) await get('pnForm').events.submit({ preventDefault() {} });
  assert.deepEqual(posted[0], posted[1]);
  assert.equal(posted[0].body, '12월은 정상 수업입니다.');
});

test('sharing a promotion requires owner confirmation and the Kakao picker gets only the agreed text', async () => {
  const { get, shared, head } = await setup('public-js-key');
  assert.match(head.children[0].integrity, /^sha384-[A-Za-z0-9+/]{64}$/);
  head.children[0].onload();
  get('pnKind').value = 'PROMOTION';
  get('pnKind').events.change();
  get('pnBody').value = 'F2R 겨울특강 안내';
  get('pnBody').events.input();
  await get('pnKakao').events.click();
  assert.equal(shared.length, 0);
  get('pnConsent').checked = true;
  get('pnConsent').events.change();
  await get('pnKakao').events.click();
  assert.equal(shared[0].text, '(광고) F2R 겨울특강 안내');
  assert.equal(shared[0].link.webUrl, 'https://feel2real.co.kr/parent-notices/read/example');
  assert.equal(Object.hasOwn(shared[0], 'receiver_uuids'), false);
});

test('unconfigured SDK still permits system sharing and a draft-only MCP prompt', async () => {
  const { get, head, clipboard, shared } = await setup('');
  assert.equal(head.children.length, 0);
  assert.equal(get('pnKakao').hidden, true);
  get('pnBrief').value = '월요일 휴강 안내';
  get('pnCopyPrompt').events.click();
  await wait();
  assert.match(clipboard[0], /save_parent_notice_draft/);
  get('pnBody').value = '월요일 휴강입니다.';
  get('pnBody').events.input();
  await get('pnNative').events.click();
  assert.equal(shared[0].text, '월요일 휴강입니다.');
});

test('AI가 준 ?draft= 링크로 열면 그 초안이 바로 편집 칸에 뜨고 공유 안내가 나온다(보내기는 사람이)', async () => {
  // given & when
  const { get, shared } = await setup('', '?draft=6f1c2b3a-0000-4000-8000-000000000001');

  // then
  assert.equal(get('pnBody').value, '12월은 정상 수업입니다.');
  assert.match(get('pnStatus').textContent, /공유 버튼/);
  assert.equal(shared.length, 0);
});

test('?draft= 값이 이상하거나 없는 초안이면 아무것도 띄우지 않는다', async () => {
  // given & when
  const bad = await setup('', '?draft=../../x');
  const missing = await setup('', '?draft=00000000-0000-4000-8000-000000000000');

  // then
  assert.equal(bad.get('pnBody').value, '');
  assert.equal(missing.get('pnBody').value, '');
});

test('워크스페이스를 열고 초안을 저장하면 서버의 월간 건수를 다시 표시한다', async () => {
  let count = 3;
  let reads = 0;
  const { get } = await setup('', '', () => {
    reads++;
    return { ok: true, json: async () => ({ monthlyConfirmed: count }) };
  });
  assert.equal(get('pnMonthlyConfirmed').textContent, '3건');
  get('pnTitle').value = '수업 안내';
  get('pnBody').value = '정상 수업입니다.';
  count = 4;
  await get('pnForm').events.submit({ preventDefault() {} });
  assert.equal(get('pnMonthlyConfirmed').textContent, '4건');
  assert.equal(reads, 2);
});

test('월간 건수 조회만 실패해도 초안은 사용할 수 있고 새로고침에서 0건을 복구한다', async () => {
  let ok = false;
  const { get } = await setup('', '', () => ({ ok, json: async () => ({ monthlyConfirmed: 0 }) }));
  assert.equal(get('pnMonthlyConfirmed').textContent, '조회할 수 없습니다');
  assert.equal(get('pnWorkspace').hidden, false);
  ok = true;
  await get('pnReload').events.click();
  assert.equal(get('pnMonthlyConfirmed').textContent, '0건');
});

test('저장 전 조회가 늦게 도착해도 저장 후 받은 건수가 유지된다', async () => {
  let finishEarlier;
  const earlier = new Promise(resolve => { finishEarlier = resolve; });
  let current = earlier;
  const { get } = await setup('', '', () => current);
  get('pnTitle').value = '수업 안내';
  get('pnBody').value = '정상 수업입니다.';
  current = { ok: true, json: async () => ({ monthlyConfirmed: 2 }) };
  await get('pnForm').events.submit({ preventDefault() {} });
  finishEarlier({ ok: true, json: async () => ({ monthlyConfirmed: 1 }) });
  await wait();
  assert.equal(get('pnMonthlyConfirmed').textContent, '2건');
});

test('given 900자 공지 when 저장 후 카톡 공유 then 전문은 저장하고 카드는 200자 요약과 읽기 링크', async () => {
  const {get, posted, shared, head} = await setup('public-js-key');
  head.children[0].onload();
  get('pnBody').value = '가'.repeat(900);
  await get('pnForm').events.submit({preventDefault() {}});
  assert.equal(posted[0].body.length, 900);
  assert.equal(shared.length, 0);
  await get('pnKakao').events.click();
  assert.equal(shared[0].text, '가'.repeat(199) + '…');
  assert.match(shared[0].link.webUrl, /parent-notices\/read\//);
});


test('given 승인한 안내문 when 카톡 열기가 실패하고 다시 누르면 then 같은 링크로 수신자 선택만 재시도한다', async () => {
  const attempts = [];
  const {get,posted,issues} = await setup('', '', null, async payload => {
    attempts.push(payload);
    if (attempts.length === 1) throw new Error('picker unavailable');
  });
  get('pnDrafts').children[0].children[0].events.click();
  const open = get('pnKakao');
  await open.events.click();
  assert.equal(open.hidden, false);
  assert.equal(open.disabled, false);
  assert.equal(open.textContent, '카톡 열기');
  assert.match(get('pnShareStatus').textContent, /다시/);
  await open.events.click();
  assert.equal(issues(), 1);
  assert.equal(posted.length, 0);
  assert.deepEqual(attempts[0], attempts[1]);
  assert.match(get('pnShareStatus').textContent, /선택/);
});
