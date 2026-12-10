const test = require('node:test');
const assert = require('node:assert/strict');
const tour = require('../../main/resources/static/js/codi_tour.js');

const memory = () => { const m = new Map(); return {getItem: k => m.get(k) ?? null, setItem: (k, v) => m.set(k, String(v))}; };

test('given 웹 브라우저(휴대폰 앱 기능 없음) when 카드 고르기 then 확인받기·말과 사진 카드만 남는다', () => {
  // given
  const env = tour.features(undefined, {});
  // when
  const ids = tour.guideCards(env).map(card => card.id);
  // then
  assert.deepEqual(ids, ['approve', 'talk']);
});

test('given 앱 열기·비서·점검이 있는 휴대폰 앱 when 카드 고르기 then 휴대폰 조작·비서실장 카드가 앞에 온다', () => {
  // given
  const cap = {
    isPluginAvailable: name => ['CodiIntents', 'CodiShare', 'CodiDeviceCheck'].includes(name),
    PluginHeaders: [{name: 'CodiIntents', methods: [{name: 'openApp'}]}],
  };
  // when
  const ids = tour.guideCards(tour.features(cap, {})).map(card => card.id);
  // then
  assert.deepEqual(ids, ['apps', 'assistants', 'checkup', 'approve', 'talk']);
});

test('given 앱 열기 메서드가 없는 예전 앱 when 기능 확인 then 「말하면 앱을 켜요」를 숨긴다', () => {
  // given
  const cap = {isPluginAvailable: () => true, PluginHeaders: [{name: 'CodiIntents', methods: [{name: 'dial'}]}]};
  // when
  const env = tour.features(cap, {});
  // then
  assert.equal(env.openApp, false);
  assert.equal(tour.guideCards(env)[0].id, 'assistants');
});

test('given 아침 알림 기능을 켠 화면 when 카드 고르기 then 아침 카드가 보인다', () => {
  // given
  const env = tour.features(undefined, {codiFeatures: {briefing: true}});
  // when
  const ids = tour.guideCards(env).map(card => card.id);
  // then
  assert.ok(ids.includes('morning'));
});

test('given 처음 온 사용자 when 제안 여부 then 제안하고, 괜찮아요 뒤에는 그 계정만 다시 묻지 않는다', () => {
  // given
  const storage = memory();
  // when
  const first = tour.shouldOffer({principal: 'TUTOR/7', storage, search: ''});
  tour.remember(storage, 'TUTOR/7');
  // then
  assert.equal(first, true);
  assert.equal(tour.shouldOffer({principal: 'TUTOR/7', storage, search: ''}), false);
  assert.equal(tour.shouldOffer({principal: 'TUTOR/8', storage, search: ''}), true);
});

test('given 아침 알림으로 들어옴·로그인 전 when 제안 여부 then 제안하지 않는다', () => {
  // given
  const storage = memory();
  // when / then
  assert.equal(tour.shouldOffer({principal: 'TUTOR/7', storage, search: '?briefing=1'}), false);
  assert.equal(tour.shouldOffer({principal: null, storage, search: ''}), false);
});

test('given 저장소가 막힌 브라우저 when 읽기·쓰기 then 오류 없이 처음 사용자로 본다', () => {
  // given
  const blocked = {getItem() { throw new Error('blocked'); }, setItem() { throw new Error('blocked'); }};
  // when
  tour.remember(blocked, 'TUTOR/7');
  // then
  assert.equal(tour.shouldOffer({principal: 'TUTOR/7', storage: blocked, search: ''}), true);
});

test('given 모든 카드 when 예시 문구 then 한 줄 제목과 예시가 있고 「원장님」이 없다', () => {
  // given / when
  const texts = tour.CARDS.map(card => card.title + card.example);
  // then
  for (const card of tour.CARDS) { assert.ok(card.title.length <= 20); assert.ok(card.example.length > 0); }
  assert.ok(texts.every(t => !t.includes('원장님')));
});
