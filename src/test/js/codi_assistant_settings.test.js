const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '../../main/resources');

test('given the Codi menu when looking for assistant settings then the button says 비서 설정 · 이름 붙이기', () => {
  // given
  const chat = fs.readFileSync(path.join(root, 'templates/codi_chat.html'), 'utf8');
  // when
  const button = chat.match(/<button[^>]*id="codiRegisterAssistant"[^>]*>([^<]*)<\/button>/);
  // then
  assert.equal(button[1], '비서 설정 · 이름 붙이기');
});

test('given an assistant saved when the button updates then no slot number is shown', () => {
  // given
  const script = fs.readFileSync(path.join(root, 'static/js/codi_assistant_settings.js'), 'utf8');
  // when
  const saved = script.match(/if \(result\.slot\) button\.textContent = ([^;]*);/)[1];
  // then: 원장에게 번호로 말하지 않는다
  assert.equal(saved, "'저장했어요 · 비서 설정 · 이름 붙이기'");
  assert.doesNotMatch(saved, /result\.slot/);
});
