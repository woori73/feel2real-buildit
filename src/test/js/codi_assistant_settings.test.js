const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '../../main/resources');

test('given the settings sheet when looking for assistant settings then the row says just 비서 with a grey names value', () => {
  // given
  const chat = fs.readFileSync(path.join(root, 'templates/codi_chat.html'), 'utf8');
  // when
  const button = chat.match(/<button[^>]*id="codiRegisterAssistant"[^>]*>(.*?)<\/button>/);
  // then
  assert.match(button[1], /<span class="codi-row-label">비서<\/span>/);
  assert.match(button[1], /<span class="codi-row-value" id="codiAssistantNames"><\/span>/);
  assert.ok(chat.indexOf('id="codiRegisterAssistant"') > chat.indexOf('id="codiSettingsMain"'));
});

const { summary, shortSummary, shortName, buttonLabel } = require('../../main/resources/static/js/codi_assistant_settings.js');

test('given an assistant saved when the button updates then the button keeps its short text', () => {
  // given 앱이 칸 번호를 돌려줌
  const result = { slot: 7 };
  // when
  const text = buttonLabel(result);
  // then: 원장에게 번호로 말하지 않는다
  assert.equal(text, '비서');
  assert.doesNotMatch(text, /7/);
});

test('given the settings dialog closed without data when the button updates then it keeps its text', () => {
  // given 앱이 call.resolve() 만 함(취소·하위 메뉴 닫기) → result 는 undefined
  const result = undefined;
  // when
  const text = buttonLabel(result);
  // then 오류 문구 없이 원래 글
  assert.equal(text, '비서');
  assert.equal(buttonLabel({}), '비서');
  assert.equal(buttonLabel({ removed: true }), '비서');
});

test('given a script error when the button updates then the raw message is never shown', () => {
  // given
  const error = new TypeError("Cannot read properties of undefined (reading 'slot')");
  // when
  const text = buttonLabel(undefined, error);
  // then
  assert.equal(text, '저장하지 못했어요.');
  assert.equal(buttonLabel(undefined, {}), '저장하지 못했어요.');
});

test('given a Korean notice from the app when the button updates then it is shown', () => {
  // given
  const error = new Error('비서는 10개까지 등록할 수 있어요.');
  // when / then
  assert.equal(buttonLabel(undefined, error), '비서는 10개까지 등록할 수 있어요.');
});

test('given registered assistants when summarizing then only names are shown in order', () => {
  // given 앱이 돌려준 목록(번호·출처 포함)
  const list = [{ slot: 1, source: '비서 1', label: 'ChatGPT' }, { slot: 2, source: '비서 2', label: ' 제미나이 ' }];
  // when
  const text = summary(list);
  // then 이름만, 번호 없이
  assert.equal(text, 'ChatGPT · 제미나이');
  assert.doesNotMatch(text, /비서 \d|slot/);
});

test('given no or blank or repeated names when summarizing then empty or deduplicated', () => {
  // given / when / then
  assert.equal(summary([]), '');
  assert.equal(summary(undefined), '');
  assert.equal(summary([{ label: '  ' }, { label: null }]), '');
  assert.equal(summary([{ label: 'Claude' }, { label: 'Claude' }]), 'Claude');
});

test('given share-screen names like Muse에게 질문하기 when summarizing then only the app name is shown', () => {
  // given 공유 화면 이름으로 저장된 비서들
  const list = [{ label: 'Muse에게 질문하기' }, { label: 'Claude에게 질문하기' }, { label: 'DeepSeek' }, { label: '피클' }];
  // when
  const text = summary(list);
  // then
  assert.equal(text, 'Muse · Claude · DeepSeek · 피클');
  assert.equal(shortName('Copilot에 공유'), 'Copilot');
  assert.equal(shortName('에게 질문하기'), '');
});

test('given many registered assistants when making the grey value then only two names and the rest count are shown', () => {
  // given
  const list = [{ label: 'Muse에게 질문하기' }, { label: 'Claude' }, { label: 'DeepSeek' }, { label: '피클' }];
  // when
  const text = shortSummary(list);
  // then
  assert.equal(text, 'Muse · Claude 외 2');
  assert.equal(shortSummary([{ label: 'ChatGPT' }]), 'ChatGPT');
  assert.equal(shortSummary([]), '');
});
