const test = require('node:test');
const assert = require('node:assert/strict');
const mod = require('../../main/resources/static/js/sat_rich.js');
const render = (mod.render || globalThis.SATRich.render);
const count = (html, tag) => (html.match(new RegExp('<' + tag + '>', 'g')) || []).length;

test('모든 줄이 |로 끝나는 표는 빈 칸이 더 생기지 않는다', () => {
  // given
  const text = '|Reach|Before|After|\n|Upper|12|27|';
  // when
  const html = render(text);
  // then
  assert.equal(count(html, 'th'), 3);
  assert.equal(count(html, 'td'), 3);
});

test('끝에 |가 없는 예전 표는 칸 수가 그대로다', () => {
  // given
  const text = '|Reach|Before|After\n|Upper|12|';
  // when
  const html = render(text);
  // then
  assert.equal(count(html, 'th'), 3);
  assert.equal(count(html, 'td'), 3);
});
