const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');

test('Given Android 앱, When 패키지 가시성 설정을 읽으면, Then 카메라는 조회하고 Claude 패키지는 조회하지 않는다', () => {
  const manifest = readFileSync('mobile/codi/android/app/src/main/AndroidManifest.xml', 'utf8');
  assert.match(manifest, /android.media.action.IMAGE_CAPTURE/);
  assert.doesNotMatch(manifest, /com.anthropic.claude/);
});

test('Given 네이티브 앱, When 플러그인을 빌드하면, Then 음성 입력을 유지하고 앱 열기와 복사 플러그인은 제외한다', () => {
  const { dependencies } = require('../../../mobile/codi/package.json');
  assert.ok(dependencies['@capacitor-community/speech-recognition']);
  assert.equal(dependencies['@capacitor/app-launcher'], undefined);
  assert.equal(dependencies['@capacitor/clipboard'], undefined);
});
