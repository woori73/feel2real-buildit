'use strict';
const test = require('node:test');
const assert = require('node:assert');
const hero = require('../../main/resources/static/js/eduholic_prehigh_hero.js');

/** 첫 화면 버튼 줄만 흉내 낸 작은 문서. */
function makeDoc(withLinkListButton) {
  const children = [];
  const actions = {
    children,
    appendChild(c) { c.parentNode = actions; children.push(c); return c; },
    removeChild(c) { children.splice(children.indexOf(c), 1); },
    querySelector(sel) {
      if (sel === '.' + hero.BTN_CLASS) return children.find(c => String(c.className).includes(hero.BTN_CLASS)) || null;
      if (sel === '[data-linklist-jump]') return children.find(c => c.linklist) || null;
      return null;
    }
  };
  ['상담 신청하기', '대표 수업 보기'].forEach(t => actions.appendChild({ textContent: t, className: 'btn' }));
  if (withLinkListButton) actions.appendChild({ textContent: hero.LABEL, className: 'btn outline bi-linklist-hero-btn', linklist: true });
  const doc = {
    querySelector: sel => (sel === '#sec-hero .hero-actions' ? actions : null),
    createElement: tag => ({ tag, className: '', href: '', textContent: '' })
  };
  return { doc, actions };
}

test('given 에듀홀릭 첫 화면 버튼 두 개 when apply then 세 번째로 수능 탭 링크를 붙인다', () => {
  // given
  const { doc, actions } = makeDoc(false);

  // when
  const changed = hero.apply(doc);

  // then
  assert.strictEqual(changed, true);
  assert.deepStrictEqual(actions.children.map(c => c.textContent), ['상담 신청하기', '대표 수업 보기', '예비고1 디지털 영어 모의고사']);
  const link = actions.children[2];
  assert.strictEqual(link.tag, 'a');
  assert.strictEqual(link.href, 'https://feel2real.co.kr/learn?tab=csat');
  assert.match(link.className, /^btn eduholic-prehigh-hero-btn$/);
});

test('given 이미 붙은 버튼 when 화면이 다시 그려져 apply가 또 불리면 then 두 번 붙이지 않는다', () => {
  // given
  const { doc, actions } = makeDoc(false);
  hero.apply(doc);

  // when
  const changed = hero.apply(doc);

  // then
  assert.strictEqual(changed, false);
  assert.strictEqual(actions.children.length, 3);
});

test('given 링크 목록의 같은 이름 버튼 when apply then 그 버튼을 빼고 링크 하나만 남긴다', () => {
  // given
  const { doc, actions } = makeDoc(true);

  // when
  hero.apply(doc);

  // then
  assert.deepStrictEqual(actions.children.map(c => c.textContent), ['상담 신청하기', '대표 수업 보기', '예비고1 디지털 영어 모의고사']);
  assert.ok(!actions.children.some(c => c.linklist));
});

test('given 다른 학원 주소 when allowed then 붙이지 않는다', () => {
  // given / when / then
  assert.strictEqual(hero.allowed('eduholic.feel2real.co.kr'), true);
  assert.strictEqual(hero.allowed('other.feel2real.co.kr'), false);
  assert.strictEqual(hero.allowed('feel2real.co.kr'), false);
});

test('given 스타일 when css then 다른 색과 휴대폰 폭 한 줄·줄바꿈 규칙이 있다', () => {
  // given / when
  const css = hero.css();

  // then
  assert.match(css, /background:#C2410C/);
  assert.match(css, /@media \(max-width:520px\)\{[^}]*flex:1 1 100%[^}]*white-space:normal/);
});
