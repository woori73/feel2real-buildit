const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');

test('Given 준비 중인 학원, When 시작 화면을 보면, Then 기능 동그라미 대신 로그인·문의만 표시한다', () => {
  const html = readFileSync('src/main/resources/templates/codi_preparing.html', 'utf8');
  assert.doesNotMatch(html, /codiOrbit|data-say/);
  assert.match(html, />로그인</);
  assert.match(html, />문의</);
});

test('Given 허용된 원장, When 업무 화면을 보면, Then 출결 등을 바로 입력할 수 있다', () => {
  const html = readFileSync('src/main/resources/templates/codi_chat.html', 'utf8');
  assert.match(html, /id="codiWorkCommand"/);
  assert.match(html, /id="codiWorkSend"/);
});
