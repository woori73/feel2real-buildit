const { test } = require('node:test');
const assert = require('node:assert/strict');
const { normalize, hideButtons, safeHref, wantsBriefing, render, takeRef, dropRef, MAX } = require('../../main/resources/static/js/codi_proactive_alerts.js');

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
  kind: 'GRADING', priority: 70, title: '채점 기다리는 답지가 3건 있어요. 먼저 볼까요?',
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

test('given 알림 카드 when 「코디에게 맡기기」를 누르면 then 채운 요청을 한 번에 바로 보낸다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const filled = [];
  let sent = 0;
  // when
  render(box, [ALERT], { input: 'INPUT', box, fill: (input, text) => filled.push([input, text]), submit: () => sent++ });
  const ask = all(box).find(n => n.className === 'codi-alert-ask');
  ask.listeners.click();
  // then
  assert.equal(sent, 1);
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
  const briefing = { title: '좋은 아침이에요. 오늘 수업이 2개 있어요.',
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

const ABSENCE = {
  kind: 'ABSENCE_MAKEUP', priority: 72, title: '최근 일주일 결석 2명, 보강이 아직 안 잡혔어요.',
  detail: '김○수(중2반, 12월 8일), 이○(고1반, 12월 9일). 보강 안내문 초안은 제가 쓸게요. 보내기는 직접 해 주세요.',
  hideKey: 'ABSENCE_MAKEUP:12',
  actions: [{ type: 'ASK', label: '보강 안내문 만들기', value: '보강 안내문 초안 써 줘' },
    { type: 'HIDE', label: '이번 건만 넘기기', value: 'ITEM' }, { type: 'HIDE', label: '이 알림 끄기', value: 'KIND' }]
};

test('given HIDE 동작이 없는 알림 when 숨기기 단추를 고르면 then 기본 「다음에」·「다시 보지 않기」', () => {
  // given / when
  const buttons = hideButtons(ALERT.actions);
  // then
  assert.deepEqual(buttons, [{ scope: 'TODAY', label: '다음에' }, { scope: 'KIND', label: '다시 보지 않기' }]);
});

test('given 이상한 HIDE 동작 when 숨기기 단추를 고르면 then ITEM·KIND만 받고 없으면 기본 단추', () => {
  // given
  const odd = [{ type: 'HIDE', label: '영원히', value: 'FOREVER' }, { type: 'HIDE', label: ' ', value: 'ITEM' }];
  // when / then
  assert.deepEqual(hideButtons(odd).map(b => b.scope), ['TODAY', 'KIND']);
  assert.deepEqual(hideButtons(null).map(b => b.scope), ['TODAY', 'KIND']);
});

test('given 보강 알림 when 그리면 then 「보강 안내문 만들기」 하나와 서버가 준 숨기기 단추 둘만 보인다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const filled = [];
  // when
  render(box, [ABSENCE], { input: 'INPUT', box, fill: (input, text) => filled.push([input, text]) });
  all(box).find(n => n.className === 'codi-alert-ask').listeners.click();
  // then
  const labels = all(box).filter(n => n.tag === 'button').map(n => n.textContent);
  assert.deepEqual(labels, ['보강 안내문 만들기', '이번 건만 넘기기', '이 알림 끄기']);
  assert.deepEqual(filled, [['INPUT', '보강 안내문 초안 써 줘']]);
  assert.ok(!texts(box).includes('다음에'));
});

test('given 보강 알림 when 「이번 건만 넘기기」·「이 알림 끄기」를 누르면 then ITEM·KIND로 서버에 알린다', () => {
  // given
  const hidden = [];
  for (const label of ['이번 건만 넘기기', '이 알림 끄기']) {
    const doc = fakeDoc();
    const box = doc.createElement('details');
    render(box, [ABSENCE], { box, onHide: (key, scope) => hidden.push([key, scope]) });
    // when
    all(box).find(n => n.textContent === label).listeners.click();
    // then
    assert.equal(box.hidden, true);
  }
  assert.deepEqual(hidden, [['ABSENCE_MAKEUP:12', 'ITEM'], ['ABSENCE_MAKEUP:12', 'KIND']]);
});

const TWO_STUDENTS = {
  ...ABSENCE,
  actions: [{ type: 'ASK', label: '김○수 안내문', value: '김○수(중2반, 12월 8일) 보강 안내문 초안 써 줘', ref: 'ABSENCE_MAKEUP:10' },
    { type: 'ASK', label: '이○ 안내문', value: '이○(고1반, 12월 9일) 보강 안내문 초안 써 줘', ref: 'ABSENCE_MAKEUP:12' },
    { type: 'HIDE', label: '이번 건만 넘기기', value: 'ITEM' }, { type: 'HIDE', label: '이 알림 끄기', value: 'KIND' }]
};

test('given 학생별 보강 단추 when A 학생 단추를 누르고 보내면 then A 학생 결석 연결값만 한 번 붙는다', () => {
  // given
  dropRef();
  const doc = fakeDoc();
  const box = doc.createElement('details');
  render(box, [TWO_STUDENTS], { input: 'INPUT', box, fill: () => {} });
  // when
  all(box).find(n => n.textContent === '김○수 안내문').listeners.click();
  const first = takeRef('김○수(중2반, 12월 8일) 보강 안내문 초안 써 줘');
  const second = takeRef('다른 일');
  // then
  assert.deepEqual(all(box).filter(n => n.tag === 'button').map(n => n.textContent),
    ['김○수 안내문', '이○ 안내문', '이번 건만 넘기기', '이 알림 끄기']);
  assert.equal(first, 'ABSENCE_MAKEUP:10');
  assert.equal(second, null);
});

test('given 단추로 채운 뒤 when 입력창을 비우거나 연결값이 이상하면 then 아무것도 붙지 않는다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  const odd = { ...ABSENCE, actions: [{ type: 'ASK', label: '안내문', value: '보강 안내문', ref: 'ABSENCE_MAKEUP:1;DROP' }] };
  render(box, [TWO_STUDENTS], { input: 'INPUT', box, fill: () => {} });
  all(box).find(n => n.textContent === '이○ 안내문').listeners.click();
  // when
  dropRef();
  const afterClear = takeRef('일반 공지 써 줘');
  // then
  assert.equal(afterClear, null);
  assert.equal(normalize([odd])[0].actions[0].ref, undefined);
  assert.equal(normalize([ALERT])[0].actions[0].ref, undefined);
});

test('given 맡긴 일 카드와 일반 알림 when 정리하면 then 맡긴 일 카드는 따로 세고 펼침 줄은 「자세히」 안에만 보인다', () => {
  // given
  const work = { kind: 'WORK', title: '세븐이 「장부 정리」 하고 있어요.', detail: '', hideKey: 'WORK:abc-1',
    actions: [], more: ['이번 일 약 120원 · 이번 달 청구 예정 1,200원 (MVP 기간 무료)'] };
  const list = [work, ALERT, ALERT, ALERT, ALERT];
  const doc = fakeDoc();
  const box = doc.createElement('details');
  // when
  const shown = normalize(list);
  render(box, [work], { box });
  // then
  assert.equal(shown.length, MAX + 1);
  const more = all(box).find(n => n.className === 'codi-alert-more');
  assert.ok(more, '펼침 영역');
  assert.deepEqual(texts(more), ['자세히', work.more[0]]);
});

test('given 화면이 숨겨진 상태 when 주기가 돌면 then 다시 읽지 않고 보일 때만 읽는다', () => {
  // given
  const { startPolling } = require('../../main/resources/static/js/codi_proactive_alerts.js');
  let tickFn = null; let ticks = 0; const listeners = {};
  const win = { setInterval(fn) { tickFn = fn; return 1; } };
  const doc = { visibilityState: 'hidden', addEventListener(type, fn) { listeners[type] = fn; } };
  startPolling(win, doc, () => ticks++);
  // when
  tickFn();
  doc.visibilityState = 'visible';
  tickFn();
  listeners.visibilitychange();
  // then
  assert.equal(ticks, 2);
});

test('given 입력창이 잠겨 채우지 못하면 when 카드 단추를 누르면 then 보내지 않는다', () => {
  // given
  const doc = fakeDoc();
  const box = doc.createElement('details');
  let sent = 0;
  // when
  render(box, [ALERT], { input: 'INPUT', box, fill: () => false, submit: () => sent++ });
  all(box).find(n => n.className === 'codi-alert-ask').listeners.click();
  // then
  assert.equal(sent, 0);
});
