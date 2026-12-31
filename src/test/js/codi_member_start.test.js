const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { place, guide, outside } = require('../../main/resources/static/js/codi_member_start.js');

const ANDROID = 'Mozilla/5.0 (Linux; Android 16) Chrome/140 Mobile Safari/537.36';
const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 26_0 like Mac OS X) Mobile/15E148 Safari/604.1';

test('given 여는 앱 when 자리를 보면 then 카톡·네이버 앱·아이폰·설치된 앱을 가려낸다', () => {
  // given / when / then
  assert.equal(place(ANDROID, false), 'android');
  assert.equal(place(IPHONE, false), 'ios');
  assert.equal(place(ANDROID, true), 'installed');
  assert.equal(place(ANDROID + ' KAKAOTALK 11', false), 'kakao');
  assert.equal(place(ANDROID + ' NAVER(inapp; search; 2000)', false), 'naver-android');
  assert.equal(place(IPHONE + ' NAVER(inapp; search; 2000)', false), 'naver-ios');
  assert.equal(place('', false), 'other');
});

test('given 자리 when 안내를 만들면 then 누를 수 있을 때만 단추가 보인다', () => {
  // given / when / then
  assert.equal(guide('android', true).button, '설치하기');
  assert.equal(guide('android', false).button, '');
  assert.equal(guide('ios', false).button, '');
  assert.match(guide('ios', false).how, /홈 화면에 추가/);
  assert.equal(guide('kakao', false).button, '인터넷 앱에서 열기');
  assert.equal(guide('naver-ios', false).button, '');
});

test('given 카톡·네이버 앱 안 when 바깥에서 열면 then 같은 주소로 브라우저를 부른다', () => {
  // given
  const href = 'https://feel2real.co.kr/codi/in';
  // when / then
  assert.equal(outside('kakao', href), 'kakaotalk://web/openExternal?url=https%3A%2F%2Ffeel2real.co.kr%2Fcodi%2Fin');
  assert.equal(outside('naver-android', href), 'intent://feel2real.co.kr/codi/in#Intent;scheme=https;package=com.android.chrome;end');
});

test('given 설치 정보 when 읽으면 then 회원 입구로 열리고 아이콘 파일이 있다', () => {
  // given
  const base = path.join(__dirname, '../../main/resources/static');
  // when
  const app = JSON.parse(fs.readFileSync(path.join(base, 'manifest-member.json'), 'utf8'));
  // then
  assert.equal(app.start_url, '/codi/in?app=1');
  app.icons.forEach((icon) => assert.ok(fs.existsSync(path.join(base, icon.src))));
});
