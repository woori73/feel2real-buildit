import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const read = file => readFileSync(new URL('../' + file, import.meta.url), 'utf8');

test('given the show-and-ask camera when reading the manifest then CAMERA is declared and the camera is optional hardware', () => {
  // given
  const manifest = read('android/app/src/main/AndroidManifest.xml');
  // when
  const permission = /<uses-permission android:name="android\.permission\.CAMERA" \/>/.test(manifest);
  const optional = /<uses-feature android:name="android\.hardware\.camera" android:required="false" \/>/.test(manifest);
  // then: WebView getUserMedia is granted only with CAMERA declared; phones without a camera can still install
  assert.ok(permission);
  assert.ok(optional);
});

test('given the show-and-ask release when reading versions then code and name moved to 0.4.25 (32) together', () => {
  // given
  const gradle = read('android/app/build.gradle');
  const pkg = JSON.parse(read('package.json'));
  // when
  const code = Number(gradle.match(/versionCode (\d+)/)[1]);
  const name = gradle.match(/versionName "([^"]+)"/)[1];
  // then
  assert.ok(code >= 32);
  assert.equal(name, pkg.version);
});
