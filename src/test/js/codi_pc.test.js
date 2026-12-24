const test = require('node:test');
const assert = require('node:assert/strict');
const { linkFrom, isLocal, connect } = require('../../main/resources/static/js/codi_pc.js');

test('주소에서 연결 값을 읽는다', () => {
  // given
  const search = '?port=50123&state=abc&challenge=xyz';
  // when / then
  assert.deepEqual(linkFrom(search), { port: 50123, state: 'abc', challenge: 'xyz' });
});

test('이 PC 주소만 연다', () => {
  // given / when / then
  assert.equal(isLocal('http://127.0.0.1:50123/codi?code=a&state=b'), true);
  assert.equal(isLocal('http://127.0.0.1.evil.example:50123/codi?code=a'), false);
  assert.equal(isLocal('https://evil.example/codi?code=a'), false);
});

test('단추를 누르면 코드가 담긴 이 PC 주소로 간다', async () => {
  // given
  const url = 'http://127.0.0.1:50123/codi?code=a&state=b';
  let sent, went;
  const fetcher = async (path, options) => { sent = [path, JSON.parse(options.body).port]; return { ok: true, json: async () => ({ url }) }; };
  // when
  await connect('?port=50123&state=b&challenge=c', fetcher, (to) => { went = to; });
  // then
  assert.deepEqual(sent, ['/api/codi/pc/link', 50123]);
  assert.equal(went, url);
});

test('서버가 거절하면 옮겨 가지 않는다', async () => {
  // given
  let went = null;
  // when / then
  await assert.rejects(connect('?port=1', async () => ({ ok: false }), (to) => { went = to; }));
  assert.equal(went, null);
});
