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

const { summary } = require('../../main/resources/static/js/codi_assistant_settings.js');

test('given registered assistants when summarizing then only names are shown in order', () => {
  // given 앱이 돌려준 목록(번호·출처 포함)
  const list = [{ slot: 1, source: '비서 1', label: 'ChatGPT' }, { slot: 2, source: '비서 2', label: ' 제미나이 ' }];
  // when
  const text = summary(list);
  // then 이름만, 번호 없이
  assert.equal(text, '등록된 비서: ChatGPT, 제미나이');
  assert.doesNotMatch(text, /비서 \d|slot/);
});

test('given no or blank or repeated names when summarizing then empty or deduplicated', () => {
  // given / when / then
  assert.equal(summary([]), '');
  assert.equal(summary(undefined), '');
  assert.equal(summary([{ label: '  ' }, { label: null }]), '');
  assert.equal(summary([{ label: 'Claude' }, { label: 'Claude' }]), '등록된 비서: Claude');
});
