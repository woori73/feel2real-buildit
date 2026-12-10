const { test } = require('node:test');
const assert = require('node:assert/strict');
const { normalize, safeHref, wantsBriefing, render, MAX } = require('../../main/resources/static/js/codi_proactive_alerts.js');

// 아주 작은 DOM 흉내: 만든 요소와 클릭 처리만 기록한다.
function fakeDoc() {
  const doc = {
    createElement(tag) {
      const node = { tag, children: [], dataset: {}, listeners: {}, className: '', textContent: '', ownerDocument: doc,
        append(...kids) { for (const k of kids) { k.parent = node; node.children.push(k); } },
        replaceChildren() { node.children = []; },
        remove() { if (node.parent) node.parent.children = node.parent.children.filter(c => c !== node); },
        addEventListener(type, fn) { node.listeners[type] = fn; },
        querySelector(sel) { return all(node).find(n => sel === '.' + n.className) || null; } };
      return node;
    }
  };
  return doc;
}
function all(node) { return node.children.flatMap(c => [c, ...all(c)]); }
function texts(node) { return all(node).map(n => n.textContent).filter(Boolean); }

const ALERT = {
  kind: 'GRADING', priority: 70, title: '원장님, 채점 기다리는 답지가 3건 있어요. 먼저 볼까요?',
  detail: '사진을 보고 제가 바로 채점해 드릴게요.', hideKey: 'GRADING',
  actions: [{ type: 'ASK', label: '코디에게 맡기기', value: '채점 대기 목록 보여 줘' }, { type: 'OPEN', label: '열기', value: '/easy/records' }]
};

test('given 서버 알림 목록 when 정리하면 then 숨기기 키가 없거나 위험한 링크는 빼고 최대 4개만 남긴다', () => {
  // given
  const list = [ALERT, { ...ALERT, hideKey: 'bad key' },
    { ...ALERT, actions: [{ type: 'OPEN', value: 'javascript:alert(1)' }, { type: 'RUN', value: 'x' }] },
    ALERT, ALERT, ALERT];
  // when
  const shown = normalize(list);
  // then
  assert.equal(shown.length, MAX);
  assert.deepEqual(shown[1].actions, []);
  assert.equal(safeHref('//evil.example'), false);
  assert.equal(safeHref('/dashboard/factory'), true);
});

test('given 알림 카드 when 「코디에게 맡기기」를 누르면 then 입력창만 채우고 보내지 않는다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const filled = [];
  // when
  render(box, [ALERT], { input: 'INPUT', box, fill: (input, text) => filled.push([input, text]) });
  const ask = all(box).find(n => n.className === 'codi-alert-ask');
  ask.listeners.click();
  // then
  assert.equal(box.hidden, false);
  assert.equal(box.open, true);
  assert.deepEqual(filled, [['INPUT', '채점 대기 목록 보여 줘']]);
  assert.equal(all(box).find(n => n.className === 'codi-alert-open').href, '/easy/records');
  assert.ok(all(box).some(n => n.tag === 'img' && n.src.startsWith('/img/agents/codi/')), '코디 얼굴 아이콘');
  assert.ok(texts(box).includes('코디가 먼저 찾은 일'));
});

test('given 알림 카드 when 「다음에」를 누르면 then 카드가 사라지고 오늘 숨김을 서버에 알린다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const hidden = [];
  render(box, [ALERT], { box, onHide: (key, scope) => hidden.push([key, scope]) });
  // when
  all(box).find(n => n.textContent === '다음에').listeners.click();
  // then
  assert.deepEqual(hidden, [['GRADING', 'TODAY']]);
  assert.equal(box.hidden, true);
});

test('given 「다시 보지 않기」 when 누르면 then 이 종류 숨김(KIND)으로 알린다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const hidden = [];
  render(box, [ALERT], { box, onHide: (key, scope) => hidden.push([key, scope]) });
  // when
  all(box).find(n => n.textContent === '다시 보지 않기').listeners.click();
  // then
  assert.deepEqual(hidden, [['GRADING', 'KIND']]);
});

test('given 아침 알림에서 들어온 주소 when 브리핑을 그리면 then 제목과 카드에 없는 줄을 맨 위에 보여 준다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const briefing = { title: '원장님, 좋은 아침이에요. 오늘 수업이 2개 있어요.',
    items: ['첫 수업은 오후 4시 중2반이에요.', '채점 기다리는 답지가 3건 있어요. 먼저 볼까요?'] };
  // when
  render(box, [{ ...ALERT, title: '채점 기다리는 답지가 3건 있어요. 먼저 볼까요?' }], { box, briefing });
  // then
  assert.equal(wantsBriefing('?briefing=1'), true);
  assert.equal(wantsBriefing('?voice=1'), false);
  const lines = texts(box);
  assert.ok(lines.includes(briefing.title));
  assert.equal(lines.filter(t => t === '첫 수업은 오후 4시 중2반이에요.').length, 1);
  assert.equal(lines.filter(t => t.startsWith('채점 기다리는')).length, 1, '카드와 같은 줄은 한 번만');
});

test('given 알림이 없는 날 when 그리면 then 자리를 차지하지 않는다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  // when
  render(box, [], { box });
  // then
  assert.equal(box.hidden, true);
  assert.equal(box.children.length, 0);
});
