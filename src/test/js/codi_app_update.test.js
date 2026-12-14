const { test } = require('node:test');
const assert = require('node:assert/strict');
const { assetsIn, outdated } = require('../../main/resources/static/js/codi_app_update.js');

const page = v => '<link rel="stylesheet" href="/css/codi_chat.css?v=a-1">'
  + '<script defer src="/js/codi_voice_talk.js?v=' + v + '"></script><script defer src="/js/pwa.js"></script>'
  + '<script src="https://t1.kakaocdn.net/kakao.min.js"></script>';

test('given 서버 화면 HTML when 판 주소를 뽑으면 then 같은 사이트의 ?v= 붙은 스크립트·스타일만 나온다', () => {
  // given
  const html = page('no-listen-1');
  // when
  const found = assetsIn(html);
  // then
  assert.deepEqual([...found].sort(), ['/css/codi_chat.css?v=a-1', '/js/codi_voice_talk.js?v=no-listen-1']);
});

test('given 배포 전에 연 화면 when 서버 화면의 판이 바뀌었으면 then 새로 읽어야 한다', () => {
  // given
  const current = assetsIn(page('read-aloud-2'));
  // when
  const stale = outdated(current, assetsIn(page('no-listen-1')));
  // then
  assert.equal(stale, true);
});

test('given 같은 판 when 비교하면 then 새로 읽지 않는다', () => {
  // given
  const current = assetsIn(page('no-listen-1'));
  // when / then
  assert.equal(outdated(current, assetsIn(page('no-listen-1'))), false);
});

test('given 로그인 화면처럼 판이 없는 응답 when 비교하면 then 새로 읽지 않는다', () => {
  // given / when / then
  assert.equal(outdated(assetsIn(page('x')), assetsIn('<html><body>로그인</body></html>')), false);
});
