const { test } = require('node:test');
const assert = require('node:assert/strict');
const { bindCodiQuick } = require('../../main/resources/static/js/codi_quick.js');

function dashboard(prompt) {
  const copies = [], launches = [];
  const button = { dataset: { codiPrompt: prompt }, href: 'https://claude.ai/new',
    addEventListener(type, callback) { this[type] = callback; } };
  const win = { open: url => launches.push(url), navigator: { clipboard: { writeText: text => copies.push(text) } },
    CodiHandoff: { bindHandoff(doc, shell, copy, open) { return sentence => { button.go = open; return copy(sentence); }; } } };
  bindCodiQuick(win, { querySelectorAll: () => [button] });
  return { button, copies, launches };
}

test('given 한글·특수문자 시작 문구 when 대시보드에서 클릭 then 안내 후 문장 없는 주소로 열림', async () => {
  // given
  const prompt = '출결 & 초안 → 승인?';
  const { button, copies, launches } = dashboard(prompt);
  // when
  let prevented = false;
  await button.click({ preventDefault() { prevented = true; } });
  // then
  assert.equal(prevented, true);
  assert.deepEqual(copies, [prompt]);
  assert.equal(button.href, 'https://claude.ai/new');
  assert.deepEqual(launches, []);
  button.go();
  assert.deepEqual(launches, ['https://claude.ai/new']);
});

test('given 빈 문구·공백·문자열 없음 when 대시보드에서 클릭 then 기본 새 대화 주소만 사용', () => {
  for (const prompt of ['', '   ', null]) {
    // given
    const { button, copies } = dashboard(prompt);
    // when
    button.click({ preventDefault: assert.fail });
    // then
    assert.equal(button.href, 'https://claude.ai/new');
    assert.deepEqual(copies, []);
  }
});
