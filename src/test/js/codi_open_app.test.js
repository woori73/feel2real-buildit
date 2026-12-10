const { test } = require('node:test');
const assert = require('node:assert/strict');
const { describe, supported, UNSUPPORTED } = require('../../main/resources/static/js/codi_open_app.js');

test('given the device opened an app when describing then show a clear opened line', () => {
  // given
  const result = { opened: true, label: '카카오맵' };
  // when
  const view = describe(result, '카카오맵 켜 줘');
  // then
  assert.deepEqual(view, { text: '카카오맵 열었습니다.', candidates: [] });
});

test('given several candidates when describing then ask which one with name buttons only', () => {
  // given
  const result = { opened: false, candidates: [{ label: '배달의민족', key: 'a' }, { label: '쿠팡이츠', key: 'b' }, { label: 1 }] };
  // when
  const view = describe(result, '배달앱');
  // then
  assert.equal(view.text, '어느 앱을 열까요?');
  assert.deepEqual(view.candidates.map(c => c.label), ['배달의민족', '쿠팡이츠']);
});

test('given no match when describing then say it was not found', () => {
  // given / when
  const fromDevice = describe({ opened: false, message: '「없는앱」 앱을 이 휴대폰에서 찾지 못했어요.' }, '없는앱');
  const fallback = describe({ opened: false }, '없는앱');
  // then
  assert.match(fromDevice.text, /찾지 못했어요/);
  assert.match(fallback.text, /「없는앱」.*찾지 못했어요/);
});

test('given a browser or an older app when describing then say it works in the new Codi app', () => {
  // given / when / then
  assert.equal(describe({ unsupported: true }).text, UNSUPPORTED);
  assert.match(UNSUPPORTED, /코디 앱\(새 버전\)/);
  assert.equal(supported(undefined), false);
  assert.equal(supported({ isNativePlatform: () => false }), false);
});

test('given native plugin headers when checking support then require the openApp method', () => {
  // given
  const native = methods => ({ isNativePlatform: () => true, isPluginAvailable: name => name === 'CodiIntents',
    PluginHeaders: [{ name: 'CodiIntents', methods: methods.map(name => ({ name })) }] });
  // when / then
  assert.equal(supported(native(['open', 'openApp', 'launchApp'])), true);
  assert.equal(supported(native(['open'])), false);
});
