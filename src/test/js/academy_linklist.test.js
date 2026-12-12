const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { bothRenderers, primeRenderer, academyFixture, loadRenderHooks } = require('./helpers/academy_render_hooks');

// 링크 목록(sec-linklist, 2026-12-12): 여러 칸 바로가기 목록. 데이터가 없으면 섹션도 첫 화면 버튼도 내지 않는다.

const CSS = path.resolve(__dirname, '../../main/resources/static/css/academy_linklist.css');
const TEMPLATES = path.resolve(__dirname, '../../main/resources/templates');

function academy(builderDraft, sectionVisibility = {}) {
  return academyFixture({ name: '테스트영어교실', pageSettings: { sectionVisibility, builderDraft } });
}

const LIST = {
  title: '예비고1 디지털 영어 모의고사',
  heroButton: '예비고1 디지털 영어 모의고사',
  columns: [
    { heading: '예비고1 (1~4부)', items: [
      { label: '1부 · 고1 기출 독해·어휘', meta: '35회', url: 'https://feel2real.co.kr/learn?tab=csat#prehigh-1' },
      { label: '2부 · 고1 실전 독해', meta: '22회', url: 'https://feel2real.co.kr/learn?tab=csat#prehigh-2' }
    ] },
    { heading: '고2 (5~7부)', items: [
      { label: '5부 · 고2 기출 독해·어휘', meta: '36회', url: 'https://feel2real.co.kr/learn?tab=csat#prehigh-5' }
    ] }
  ],
  notes: ['풀이는 네이버 로그인 후 이용', '카카오톡·인스타에서 열었다면 크롬이나 사파리로 열어 주세요']
};
const json = (v) => JSON.stringify(v);

test('given 링크 목록 데이터 없음·깨짐 when 렌더 then 공개·빌더 모두 섹션과 첫 화면 버튼을 내지 않는다', () => {
  for (const [kind, hooks] of bothRenderers()) {
    for (const draft of [{}, { linkListJson: '' }, { linkListJson: '깨진 JSON' }, { linkListJson: '[]' },
      { linkListJson: json({ columns: [] }) }, { linkListJson: json({ columns: [{ items: [{ label: '주소 없음' }] }] }) }]) {
      const a = academy(draft);
      primeRenderer(hooks, a);
      assert.equal(hooks.renderLinkList(a), '', `${kind}: ${JSON.stringify(draft)}`);
      assert.doesNotMatch(hooks.renderHero(a), /data-linklist-jump/, `${kind}: hero ${JSON.stringify(draft)}`);
    }
  }
});

test('given 두 칸 링크 목록 when 렌더 then 제목·칸 제목·항목(이름·회차 수·주소)·안내 두 줄이 그대로 나온다', () => {
  for (const [kind, hooks] of bothRenderers()) {
    const a = academy({ linkListJson: json(LIST) });
    primeRenderer(hooks, a);
    const html = hooks.renderLinkList(a);
    assert.match(html, /<section id="sec-linklist"[^>]*class="[^"]*bi-linklist/, `${kind}: section`);
    assert.match(html, /예비고1 디지털 영어 모의고사/, `${kind}: title`);
    assert.match(html, /예비고1 \(1~4부\)/, `${kind}: column 1`);
    assert.match(html, /고2 \(5~7부\)/, `${kind}: column 2`);
    assert.match(html, /href="https:\/\/feel2real\.co\.kr\/learn\?tab=csat#prehigh-1"[^>]*>\s*<span class="bi-linklist__label">1부 · 고1 기출 독해·어휘<\/span>\s*<span class="bi-linklist__meta">35회<\/span>/, `${kind}: item`);
    assert.match(html, /풀이는 네이버 로그인 후 이용/, `${kind}: note 1`);
    assert.match(html, /크롬이나 사파리로 열어 주세요/, `${kind}: note 2`);
    assert.equal((html.match(/class="bi-linklist__item"/g) || []).length, 3, `${kind}: 항목 수`);
  }
});

test('given heroButton이 있는 링크 목록 when 첫 화면을 그리면 then 「상담 신청하기」 바로 옆에 링크 목록으로 내려가는 버튼 1개', () => {
  for (const [kind, hooks] of bothRenderers()) {
    const a = academy({ linkListJson: json(LIST) });
    primeRenderer(hooks, a);
    const html = hooks.renderHero(a);
    const consult = html.indexOf('상담 신청하기');
    const jump = html.indexOf('data-linklist-jump');
    const lessons = html.indexOf('대표 수업 보기');
    assert.ok(consult >= 0 && jump > consult && lessons > jump, `${kind}: 상담 신청 → 모의고사 → 대표 수업 순서`);
    assert.match(html, /onclick="scrollToId\('sec-linklist'\)">예비고1 디지털 영어 모의고사<\/button>/, `${kind}: button`);
    assert.equal((html.match(/data-linklist-jump/g) || []).length, 1, `${kind}: 버튼 1개`);
  }
});

test('given heroButton이 없거나 섹션을 숨긴 링크 목록 when 첫 화면을 그리면 then 버튼을 내지 않는다', () => {
  for (const [kind, hooks] of bothRenderers()) {
    const noButton = academy({ linkListJson: json({ ...LIST, heroButton: '' }) });
    primeRenderer(hooks, noButton);
    assert.doesNotMatch(hooks.renderHero(noButton), /data-linklist-jump/, `${kind}: no heroButton`);
    const hidden = academy({ linkListJson: json(LIST) }, { 'sec-linklist': false });
    primeRenderer(hooks, hidden);
    assert.doesNotMatch(hooks.renderHero(hidden), /data-linklist-jump/, `${kind}: hidden hero`);
    assert.equal(hooks.renderLinkList(hidden), '', `${kind}: hidden section`);
  }
});

test('given 위험한 주소·HTML이 섞인 값 when 렌더 then 주소는 버리고 글자는 이스케이프한다', () => {
  for (const [kind, hooks] of bothRenderers()) {
    const a = academy({ linkListJson: json({ title: '<img src=x onerror=alert(1)>', columns: [{ heading: 'h', items: [
      { label: '스크립트', url: 'javascript:alert(1)' },
      { label: '데이터', url: 'data:text/html,x' },
      { label: '다른 사이트 경로', url: '//evil.example/x' },
      { label: '평문 http', url: 'http://feel2real.co.kr/learn' },
      { label: '<b>같은 사이트</b>', url: '/learn?tab=csat#prehigh-3' }
    ] }] }) });
    primeRenderer(hooks, a);
    const html = hooks.renderLinkList(a);
    assert.doesNotMatch(html, /javascript:|data:text|\/\/evil|http:\/\/feel2real|<img src=x|<b>같은/, `${kind}: 걸러짐`);
    assert.match(html, /&lt;img src=x/, `${kind}: 제목 이스케이프`);
    assert.match(html, /href="\/learn\?tab=csat#prehigh-3"/, `${kind}: 같은 사이트 경로는 통과`);
    assert.equal((html.match(/class="bi-linklist__item"/g) || []).length, 1, `${kind}: 안전한 항목만`);
  }
});

test('given 기본 섹션 순서 when 공개 페이지 전체를 그리면 then 링크 목록은 첫 화면 바로 다음에 온다', () => {
  const hooks = loadRenderHooks('public');
  const a = academy({ linkListJson: json(LIST), principalDesc: '원장 소개' });
  const html = hooks.renderPage(a);
  const hero = html.indexOf('id="sec-hero"');
  const list = html.indexOf('id="sec-linklist"');
  assert.ok(hero >= 0 && list > hero, '첫 화면 뒤');
  const afterHero = html.slice(hero, list);
  assert.doesNotMatch(afterHero, /<section[^>]+id="sec-(?!hero)/, '사이에 다른 섹션 없음');
});

test('given academy_linklist.css·템플릿 when 읽기 then bi-linklist 아래로 격리되고 공개·빌더가 모두 로드한다', () => {
  const css = fs.readFileSync(CSS, 'utf8');
  const selectors = css.replace(/\/\*[\s\S]*?\*\//g, '').split('}').map((b) => b.split('{')[0].trim()).filter((s) => s && !s.startsWith('@'));
  for (const sel of selectors) {
    for (const part of sel.split(',')) assert.match(part.trim(), /^\.bi-linklist(-hero-btn)?[ .]/, `격리: ${part.trim()}`);
  }
  assert.match(css, /@media \(max-width: 640px\)[\s\S]*grid-template-columns: 1fr/, '휴대폰은 한 칸');
  for (const file of ['public/academy_public.html', 'tutor/academy_builder.html']) {
    assert.match(fs.readFileSync(path.join(TEMPLATES, file), 'utf8'), /\/css\/academy_linklist\.css/, file);
  }
});

test('given 관리자 학원 관리 화면 when 읽기 then 링크 목록 입력칸이 있고 저장 때 builderDraft.linkListJson으로 보낸다', () => {
  // given
  const html = fs.readFileSync(path.join(TEMPLATES, 'admin/academy_manage.html'), 'utf8');
  const js = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/admin_manage.js'), 'utf8');
  // when / then
  assert.match(html, /<textarea[^>]*id="amLinkList"/);
  assert.match(js, /bdPatch\.linkListJson = ll/);
  assert.match(js, /\$\('amLinkList'\)\.value = bd\.linkListJson \|\| ''/);
});
