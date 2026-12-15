const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { summaryText, fixedText, reachText, formBody, errorText } = require('../../main/resources/static/js/codi_assistant_lineup.js');
const root = path.join(__dirname, '../../main/resources');

test('given a lineup when summarising then fixed count and switched-on count only', () => {
  // given
  const view = { fixed: [{}, {}, {}, {}, {}, {}], optional: [{ enabled: true }, { enabled: false }], added: [{ enabled: true }] };
  // when / then
  assert.equal(summaryText(view), '고정 6 · 켠 비서 2');
  assert.equal(summaryText({ fixed: [{}, { coming: true }] }), '고정 1');
  assert.equal(summaryText(null), '고정 0');
});

test('given an added assistant when describing its reach then app name or package or room link', () => {
  // given / when / then
  assert.equal(reachText({ reach: 'APP', appName: '부동산 AI' }), '휴대폰 앱 · 부동산 AI');
  assert.equal(reachText({ reach: 'APP', androidPackage: 'com.example.app' }), '휴대폰 앱 · com.example.app');
  assert.equal(reachText({ reach: 'ROOM_LINK' }), '비서방 링크');
});

test('given form fields when building the body then trimmed values, blanks null, reach defaults to room link', () => {
  // given
  const fields = { name: ' 부동산봇 ', reach: 'APP', appName: '  ', androidPackage: 'com.example.app', goodAt: '청약' };
  // when
  const body = formBody(fields);
  // then
  assert.deepEqual(body, { name: '부동산봇', reach: 'APP', androidPackage: 'com.example.app', appName: null, goodAt: '청약' });
  assert.equal(formBody({ name: 'x' }).reach, 'ROOM_LINK');
});

test('given server errors when showing them then Korean reason or a plain fallback', () => {
  // given / when / then
  assert.equal(errorText(JSON.stringify({ message: '「피클」은 이미 있는 비서 이름이에요.' })), '「피클」은 이미 있는 비서 이름이에요.');
  assert.equal(errorText('Internal Server Error'), '저장하지 못했어요.');
});

test('given the chat settings sheet when opened then the lineup row and form live inside settings with versioned assets', () => {
  // given
  const chat = fs.readFileSync(path.join(root, 'templates/codi_chat.html'), 'utf8');
  // when
  const main = chat.slice(chat.indexOf('id="codiSettingsMain"'), chat.indexOf('id="codiAdvanced"'));
  // then
  assert.match(main, /id="codiLineupOpen"/);
  assert.match(main, /data-lineup-optional/);
  assert.match(main, /<select name="reach"/);
  assert.match(chat, /codi_assistant_lineup\.js\?v=\d/);
  assert.match(chat, /codi_assistant_lineup\.css\?v=\d/);
});

test('given fixed list with a coming assistant, when fixedText, then it shows with (곧)', () => {
  // given
  const view = { fixed: [{ label: '피클' }, { label: '네이버 버드', coming: true }] };

  // when
  const text = fixedText(view);

  // then
  assert.equal(text, '피클 · 네이버 버드 (곧)');
  assert.equal(fixedText(null), '');
});
