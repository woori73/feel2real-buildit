const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function node(tag) {
  return { tag, children: [], attrs: {}, append(...items) { this.children.push(...items); }, setAttribute(k, v) { this.attrs[k] = String(v); },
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
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  // when
  render(root, '**공유 링크**: https://feel2real.co.kr/dashboard/parent-notices?draft=1bac5dce-47b6-3beb-a24d-20064c8ee01d');
  // then
  const [link] = links(root);
  assert.equal(link.href, 'https://feel2real.co.kr/dashboard/parent-notices?draft=1bac5dce-47b6-3beb-a24d-20064c8ee01d');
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

const textOf = n => n.tag === '#text' ? n.text : n.textContent ?? (n.children || []).map(textOf).join('');

test('given 「>」 줄이 이어진 답 when 그리면 then 한 인용 상자이고 빈 「>」 줄은 문단을 나눈다', () => {
  // given
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  const quotes = [];
  // when
  render(root, '안내문 초안입니다.\n> 안녕하세요, **예시학원**입니다.\n> 내일은 휴강입니다.\n>\n> 감사합니다.\n끝.',
    { quoteActions: (box, text) => quotes.push({ box, text }) });
  // then
  const [intro, box, outro] = root.children;
  assert.equal(intro.tag, 'p');
  assert.equal(box.tag, 'blockquote');
  assert.equal(box.className, 'codi-quote');
  assert.equal(outro.tag, 'p');
  const paragraphs = box.children.filter(c => c.tag === 'p');
  assert.equal(paragraphs.length, 2);
  assert.ok(paragraphs[0].children.some(c => c.tag === 'br'));
  assert.ok(paragraphs[0].children.some(c => c.tag === 'strong' && textOf(c) === '예시학원'));
  assert.equal(quotes.length, 1);
  assert.equal(quotes[0].text, '안녕하세요, 예시학원입니다.\n내일은 휴강입니다.\n\n감사합니다.');
  assert.ok(!textOf(root).includes('>'));
});

test('given 인용 속 HTML 같은 글 when 그리면 then 글자 그대로 텍스트 노드다', () => {
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  render(root, '> <img src=x onerror=alert(1)>');
  const [box] = root.children;
  assert.equal(box.tag, 'blockquote');
  assert.equal(textOf(box), '<img src=x onerror=alert(1)>');
  assert.ok(!JSON.stringify(box).includes('"tag":"img"'));
});

test('given 따로 떨어진 두 인용 when 그리면 then 상자 두 개, 빈 인용은 그리지 않는다', () => {
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  render(root, '> 첫째\n\n> 둘째\n\n>\n> ');
  assert.deepEqual(root.children.map(c => c.tag), ['blockquote', 'blockquote']);
});

test('given 수납 계좌 설정 링크 when 그리면 then 같은 앱의 설정 화면 링크가 된다', () => {
  // given
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  // when
  render(root, '수납 계좌는 학원 설정 화면에서 직접 입력해 주세요.\n\n[수납 계좌 설정](/codi/setup#billing-account)');
  // then
  const [link] = links(root);
  assert.equal(link.href, '/codi/setup#billing-account');
  assert.equal(link.textContent, '수납 계좌 설정');
});

test('given 비서들에게 묻기 영수증 when 그리면 then /codi/ask/{번호}만 앱 링크가 된다', () => {
  // given
  const render = load('https://feel2real.co.kr');
  const root = node('div');
  // when
  render(root, '비서 2곳에 묻는 중이에요.\n[비서들에게 묻는 중](/codi/ask/4)\n[다른 곳](/codi/ask/x)');
  // then
  const found = links(root);
  assert.equal(found.length, 1);
  assert.equal(found[0].href, '/codi/ask/4');
  assert.equal(found[0].textContent, '비서들에게 묻는 중');
});

test('given 두 칸 표 when 표 틀을 만들면 then 화면 너비에 맞춰 줄바꿈하는 틀이고 표는 표 그대로다', () => {
  // given
  const render = load('https://feel2real.co.kr');
  const table = { tag: 'table', children: [] };
  // when
  const frame = render.tableFrame(table, 2);
  // then
  assert.equal(frame.className, 'codi-table-scroll');
  assert.equal(frame.children[0], table);
  assert.equal(frame.attrs.role, 'region');
});

test('given 다섯 칸 표 when 표 틀을 만들면 then 옆으로 밀어 보는 넓은 표 틀이고 손가락·키보드로 밀 수 있다', () => {
  // given
  const render = load('https://feel2real.co.kr');
  // when
  const frame = render.tableFrame({ tag: 'table', children: [] }, 5);
  // then
  assert.equal(frame.className, 'codi-table-scroll codi-table-wide');
  assert.equal(frame.tabIndex, 0);
  assert.equal(frame.attrs['aria-label'], '표, 옆으로 밀어 보기');
});
