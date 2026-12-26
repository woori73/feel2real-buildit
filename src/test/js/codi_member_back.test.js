const assert = require('node:assert/strict');
const test = require('node:test');
const { needsBar } = require('../../main/resources/static/js/codi_member_back.js');

test('given 회원 앱에서 연 화면 when 주소를 보면 then 앱 첫 화면과 대화가 아닌 곳에만 돌아가는 줄을 붙인다', () => {
  // given / when / then
  for (const path of ['/newstart', '/newstart/updates/5', '/privacy', '/', '/points']) assert.equal(needsBar(path), true, path);
  for (const path of ['/codi', '/codi/in', '/codi/phone']) assert.equal(needsBar(path), false, path);
});
