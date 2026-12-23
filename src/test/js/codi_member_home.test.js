const assert = require('node:assert/strict');
const test = require('node:test');
const { STORES, storeUrl, sendFeedback } = require('../../main/resources/static/js/codi_member_home.js');
const student = require('../../main/resources/static/js/student_codi.js');

test('given 재원생 앱 비서 목록 when 회원 앱과 견주면 then 설치 링크가 모두 같다', () => {
  // given
  const links = (list, url) => list.flatMap((s) => [url(s, true), url(s, false)]).sort();
  // when / then
  assert.deepEqual(links(STORES, storeUrl), links(student.ASSISTANTS, student.installUrl));
});

test('given 의견 when 보내면 then 됐을 때만 ok이고 실패하면 까닭을 알려 준다', async () => {
  // given
  let sent;
  const good = async (url, options) => { sent = { url, body: JSON.parse(options.body) }; return { ok: true, status: 200 }; };
  // when
  const ok = await sendFeedback('글씨가 작아요', 'r1', good);
  const out = await sendFeedback('글', 'r1', async () => ({ ok: false, status: 401 }));
  const broken = await sendFeedback('글', 'r1', async () => { throw new Error(); });
  // then
  assert.equal(ok.ok, true);
  assert.deepEqual(sent, { url: '/api/dashboard/codi-agent/member-feedback', body: { text: '글씨가 작아요', requestId: 'r1' } });
  assert.match(out.note, /로그인/);
  assert.equal(broken.ok, false);
});
