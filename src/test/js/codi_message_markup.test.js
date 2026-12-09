const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function node(tag) {
  return { tag, children: [], attrs: {}, append(...items) { this.children.push(...items); },
    createTHead() { return node('thead'); }, createTBody() { return node('tbody'); } };
}
function load(origin) {
  const document = { createElement: node, createTextNode: text => ({ tag: '#text', text }) };
  const context = vm.createContext({ document, URL, location: { origin } });
  vm.runInContext(fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/codi_message_markup.js'), 'utf8'), context);
  return context.codiMessageMarkup;
}
const links = root => root.children.flatMap(p => p.children).filter(c => c.tag === 'a');

test('given 같은 서버의 공유 주소가 그대로 적힌 답 when 그리면 then 같은 창에서 열리는 링크가 된다', () => {
  // given
  const render = load('https://codi-staging.feel2real.co.kr');
  const root = node('div');
  // when
  render(root, '**공유 링크**: https://codi-staging.feel2real.co.kr/dashboard/parent-notices?draft=1bac5dce-47b6-3beb-a24d-20064c8ee01d');
  // then
  const [link] = links(root);
  assert.equal(link.href, 'https://codi-staging.feel2real.co.kr/dashboard/parent-notices?draft=1bac5dce-47b6-3beb-a24d-20064c8ee01d');
  assert.equal(link.target, undefined);
});

test('given 문장 끝 마침표가 붙은 외부 주소 when 그리면 then 마침표는 글자로 남고 새 창 링크가 된다', () => {
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  render(root, '자세한 내용은 https://example.com/a?b=1. 을 보세요');
  const [link] = links(root);
  assert.equal(link.href, 'https://example.com/a?b=1');
  assert.equal(link.target, '_blank');
  assert.equal(link.rel, 'noopener noreferrer');
});

test('given 아이디·비밀번호가 붙은 주소 when 그리면 then 링크로 만들지 않는다', () => {
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  render(root, '주소 https://user:pw@example.com/x');
  assert.equal(links(root).length, 0);
});

test('given 마크다운 링크 when 그리면 then 기존처럼 이름이 보이는 링크 하나만 된다', () => {
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  render(root, '[안내 보기](https://example.com/notice)');
  const found = links(root);
  assert.equal(found.length, 1);
  assert.equal(found[0].textContent, '안내 보기');
});
