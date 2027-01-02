const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const read = (f) => fs.readFileSync(`src/main/resources/templates/public/${f}`, 'utf8');

test('홈에서 주간지로 바로 들어간다', () => {
  // given
  const home = read('landing_codi.html');
  // when
  const order = ['id="harbor"', 'href="/study/w/1-1"', 'id="start"', 'id="coordinator"', 'id="price"', 'id="intro"'].map((s) => home.indexOf(s));
  // then: 별빛포구가 첫 화면이고 주간지는 그 안에 있다. 앱 시작은 바로 아래(2027-01-02 원장 지시)
  assert.ok(order.every((v, i) => v > 0 && (i === 0 || v > order[i - 1])));
  assert.match(home, /href="\/study\/w\/1-1"/);
  assert.match(home, /<nav[\s\S]*?href="\/study\/"[\s\S]*?<\/nav>/);
});

test('학습 자료 첫 화면은 주간지가 질문 목록보다 먼저 나온다', () => {
  // given
  const page = read('study/index.html');
  // when
  const weekly = page.indexOf('class="weekly"');
  // then: 질문 목록은 지우지 않고 접어 둔다
  assert.ok(weekly > 0 && weekly < page.indexOf('th:each="entry'));
  assert.match(page, /th:each="g : \$\{entry\.value\}"/);
});

test('주간지 링크를 보내면 표지 그림이 뜬다', () => {
  // given
  const pages = ['study/weekly_index.html', 'study/weekly_page.html'].map(read);
  // when / then
  for (const p of pages) assert.match(p, /og:image" content="https:\/\/feel2real\.co\.kr\/images\/weekly\/share\.jpg"/);
  assert.ok(fs.statSync('src/main/resources/static/images/weekly/share.jpg').size > 10000);
});

test('무료라는 것과 샘플을 주간지 두 화면에 적는다', () => {
  // given
  const pages = ['study/index.html', 'study/weekly_index.html'].map(read);
  // when / then
  for (const p of pages) {
    assert.match(p, />무료<\/span>/);
    assert.match(p, /샘플/);
    assert.match(p, /로그인하면[^<]*무료로 받습니다/);
  }
});
