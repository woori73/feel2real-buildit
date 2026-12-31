const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { openFor, showPosters, watchStart, topButton } = require('../../main/resources/static/js/f2r_home_open.js');

test('Given 접힌 칸 안의 주소, When 그 주소로 들어오면, Then 칸을 펴고 그 요소를 돌려준다', () => {
  // given
  const fold = { open: false };
  const el = { closest: () => fold };
  const doc = { getElementById: (id) => (id === 'short-5' ? el : null) };
  // when
  const got = openFor(doc, '#short-5');
  // then
  assert.equal(got, el);
  assert.equal(fold.open, true);
});

test('Given 접힌 칸 밖이거나 없는 주소, When 열려고 하면, Then 아무 일도 하지 않는다', () => {
  // given
  const doc = { getElementById: (id) => (id === 'weekly' ? { closest: () => null } : null) };
  // when / then
  for (const h of ['', '#', '#weekly', '#nope', null]) assert.equal(openFor(doc, h), null);
});

test('Given 새 홈, When 예전 주소와 연결을 보면, Then 모두 남아 있다', () => {
  // given
  const html = fs.readFileSync('src/main/resources/templates/public/landing_codi.html', 'utf8');
  // when / then
  for (const id of ['how', 'tech', 'proof', 'students', 'contact', 'coordinator', 'intro', 'codi-app', 'gather', 'weekly', 'study-entry']) {
    assert.equal(html.split(`id="${id}"`).length, 2, id);
  }
  for (const href of ['/learn', '/naesintest', '/testprep', '/csat/2027-english', '/study/', '/study/w/1-1', '/admissions/articles', '/faq', '/policies/terms', '/codi/consult', 'tel:02-6324-1453']) {
    assert.ok(html.includes(`href="${href}"`), href);
  }
});

test('Given 휴대폰 홈, When 첫 화면의 시작 단추가 보였다가 지나가면, Then 아래 「앱 시작하기」 단추는 숨었다가 나온다', () => {
  // given
  const away = new Set();
  const bar = { classList: { toggle: (c, on) => (on ? away.add(c) : away.delete(c)) } };
  const start = {};
  let seen;
  const win = { IntersectionObserver: function (f) { seen = f; this.observe = (el) => assert.equal(el, start); } };
  watchStart({ querySelector: (q) => (q === '.fr-bar' ? bar : start) }, win);
  // when / then
  seen([{ isIntersecting: true }]);
  assert.ok(away.has('is-away'));
  seen([{ isIntersecting: false }]);
  assert.ok(!away.has('is-away'));
});

test('Given 긴 홈, When 한 화면 넘게 내려갔다가 화살표를 누르면, Then 화살표가 나오고 바로 맨 위로 간다', () => {
  // given
  const away = new Set(), on = {};
  const b = { classList: { toggle: (c, v) => (v ? away.add(c) : away.delete(c)) }, addEventListener: (k, f) => { on[k] = f; } };
  const win = { scrollY: 0, innerHeight: 800, addEventListener: (k, f) => { on[k] = f; }, scrollTo: (o) => { win.scrollY = o.top; on.scroll(); } };
  topButton({ querySelector: (q) => (q === '.fr-top' ? b : null) }, win);
  assert.ok(away.has('is-away'));
  // when
  win.scrollY = 900; on.scroll();
  // then
  assert.ok(!away.has('is-away'));
  on.click();
  assert.equal(win.scrollY, 0);
  assert.ok(away.has('is-away'));
});

test('Given 접힌 칸의 쇼츠, When 칸을 펴면, Then 미뤄 둔 표지가 진짜 표지가 된다', () => {
  // given
  const a = { 'data-fold-poster': '/video/shorts/ep01-attend.jpg' };
  const v = { getAttribute: k => a[k], setAttribute: (k, x) => { a[k] = x; }, removeAttribute: k => { delete a[k]; } };
  // when
  showPosters({ querySelectorAll: () => [v] });
  // then
  assert.deepEqual(a, { poster: '/video/shorts/ep01-attend.jpg' });
});

test('Given 새 홈, When 쇼츠 표지와 공유 그림을 보면, Then 표지는 펼칠 때 받고 공유 그림 파일이 있다', () => {
  // given
  const html = fs.readFileSync('src/main/resources/templates/public/landing_codi.html', 'utf8');
  const orbit = fs.readFileSync('src/main/resources/static/js/f2r_home_orbit.js', 'utf8');
  // when
  const shorts = html.match(/<video data-short-video [^>]*>/g);
  const share = html.match(/ogImage='https:\/\/feel2real\.co\.kr([^']+)'/)[1];
  // then
  assert.equal(shorts.length, 23);
  shorts.forEach(s => assert.ok(/ data-fold-poster="/.test(s) && !/ poster="/.test(s), s));
  assert.equal((html.match(/<noscript><img src="\/video\/shorts\//g) || []).length, 23);
  assert.ok(orbit.includes("getAttribute('data-fold-poster')"));
  assert.ok(fs.statSync('src/main/resources/static' + share).size > 10000);
});
