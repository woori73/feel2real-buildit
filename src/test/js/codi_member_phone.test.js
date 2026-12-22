const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '../../main/resources');
const { memberState } = require(path.join(root, 'static/js/codi_member_phone.js'));

test('꺼진 회원이 브라우저로 열면 앱 받기 안내만 보인다', () => {
  // given
  const view = { enabled: false, phoneReady: false, apps: [] };
  // when
  const now = memberState(view, false);
  // then
  assert.deepStrictEqual(now, { text: '꺼져 있어요', install: true, connect: false, canAllow: false, off: false });
});

test('앱 안에서 연결하고 켜면 끄기가 보인다', () => {
  // given
  const view = { enabled: true, phoneReady: true, apps: [{ packageName: 'a', label: '지도', picked: true }] };
  // when
  const now = memberState(view, true);
  // then
  assert.deepStrictEqual(now, { text: '켜져 있어요', install: false, connect: false, canAllow: true, off: true });
});

test('켜는 단추 이름은 비서가 누를 수 없는 「허용」이다', () => {
  // given
  const html = fs.readFileSync(path.join(root, 'templates/codi_phone.html'), 'utf8');
  // when
  const label = html.match(/id="memberAllow"[^>]*>([^<]*)</)[1];
  // then
  assert.strictEqual(label, '허용');
  assert.match(html, /id="memberPhone" class="phone-card" hidden/);
});
