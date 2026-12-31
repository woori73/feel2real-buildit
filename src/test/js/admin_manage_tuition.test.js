'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.join(__dirname, '..', '..', 'main', 'resources');
const js = fs.readFileSync(path.join(root, 'static/js/admin_manage.js'), 'utf8');
const html = fs.readFileSync(path.join(root, 'templates/admin/academy_manage.html'), 'utf8');

function node() {
  const n = {
    value: '', textContent: '', hidden: false, dataset: { academyId: '7' }, style: {}, children: [], on: {},
    classList: { toggle() {}, add() {}, remove() {} },
    setAttribute() {}, focus() {},
    appendChild(c) { this.children.push(c); return c; },
    addEventListener(t, f) { this.on[t] = f; },
    querySelectorAll() { return []; }, querySelector() { return null; }
  };
  return n;
}
const flush = async () => { for (let i = 0; i < 20; i++) await new Promise((r) => setImmediate(r)); };

/** 관리 화면을 가짜 화면·가짜 서버로 연다. */
async function open(monthlyTuition, dirty = false) {
  const nodes = {};
  const puts = [];
  const state = { revision: 3, intro: '소개', dirty, pageSettings: { builderDraft: { designPreset: '', monthlyTuition } } };
  const document = {
    getElementById: (id) => (nodes[id] = nodes[id] || node()),
    createElement: node, createTextNode: (t) => ({ textContent: t }), addEventListener() {}, body: node()
  };
  const fetch = async (url, opt) => {
    let body = [];
    if (opt.method === 'PUT') { puts.push(JSON.parse(opt.body)); body = state; }
    else if (url.endsWith('/builder')) {
      body = { ...state, live: { intro: '소개', builderDraft: { monthlyTuition: '35-58만원' } },
        academy: { academyId: 7, name: '학원', handle: 'h', slug: 's', status: 'PUBLISHED', confirmKey: 'h' } };
    }
    return { ok: true, status: 200, json: async () => body };
  };
  const window = { confirm: () => true, scrollTo() {} };
  vm.runInNewContext(js, { document, window, fetch, setTimeout: () => 0, clearTimeout() {}, console, encodeURIComponent });
  await flush();
  return { nodes, puts };
}

test('given 저장된 월 수강료, when 관리 화면을 열면, then 칸에 지금 값이 보인다', async () => {
  const { nodes } = await open('35-58만원');
  assert.equal(nodes.amTuition.value, '35-58만원');
  assert.match(html, /<input[^>]*id="amTuition"/);
});

test('given 월 수강료만 고침, when 저장하면, then 그 값만 작업본으로 보낸다', async () => {
  const { nodes, puts } = await open('35-58만원');
  nodes.amTuition.value = ' 30~58만원 ';
  nodes.amSave.on.click();
  await flush();
  assert.deepEqual(puts, [{ revision: 3, intro: '소개', pageSettings: { builderDraft: { monthlyTuition: '30~58만원' } } }]);
});

test('given 고치지 않음, when 저장하면, then 월 수강료를 보내지 않는다', async () => {
  const { nodes, puts } = await open('35-58만원');
  nodes.amSave.on.click();
  await flush();
  assert.equal(puts.length, 1);
  assert.equal(puts[0].pageSettings, null);
});

test('given 작업본의 월 수강료가 공개와 다름, when 게시 창을 열면, then 바뀐 값을 우리말 이름으로 보여 준다', async () => {
  const { nodes } = await open('30~58만원', true);
  nodes.amPublish.on.click();
  const text = (n) => (n.textContent || '') + (n.children || []).map(text).join('');
  assert.match(text(nodes.amDiff), /월 수강료35-58만원 → 30~58만원/);
});
