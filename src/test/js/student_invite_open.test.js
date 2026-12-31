const test = require('node:test');
const assert = require('node:assert/strict');
const SI = require('../../main/resources/static/js/student_invite_open.js');

test('given 카카오톡 안 브라우저 when 기기를 확인하면 then 밖에서 열 대상이다', () => {
  // given
  const kakao = 'Mozilla/5.0 (Linux; Android 15; SM-F956N; wv) Chrome/140 Mobile Safari/537.36 KAKAOTALK/11.0.0';
  // when / then
  assert.equal(SI.inKakao(kakao), true);
});

test('given 크롬·사파리·빈 값 when 기기를 확인하면 then 바로 입장한다', () => {
  for (const ua of ['Mozilla/5.0 (Linux; Android 15) Chrome/140 Mobile', 'Mozilla/5.0 (iPhone) Version/19 Safari/604', '', undefined]) {
    assert.equal(SI.inKakao(ua), false);
  }
});

test('given 학생 링크 when 밖에서 열 주소를 만들면 then 링크가 그대로 담긴다', () => {
  // given
  const href = 'https://feel2real.co.kr/s/abc_DEF-1';
  // when
  const url = SI.externalUrl(href);
  // then
  assert.equal(url, 'kakaotalk://web/openExternal?url=https%3A%2F%2Ffeel2real.co.kr%2Fs%2Fabc_DEF-1');
});

test('given 카카오톡에서 누른 학생 링크 when 설치할 곳을 고르면 then 안드로이드는 크롬, 아이폰은 사파리로 바로 넘어간다', () => {
  // given
  const href = 'https://feel2real.co.kr/s/abc_DEF-1';
  // when / then
  assert.equal(SI.installUrl('Mozilla/5.0 (Linux; Android 15) KAKAOTALK/11', href),
    'intent://feel2real.co.kr/s/abc_DEF-1#Intent;scheme=https;package=com.android.chrome;end');
  assert.equal(SI.installUrl('Mozilla/5.0 (iPhone) KAKAOTALK/11', href), SI.externalUrl(href));
});
