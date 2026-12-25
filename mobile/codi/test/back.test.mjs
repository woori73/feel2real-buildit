import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const read = file => readFileSync(new URL('../' + file, import.meta.url), 'utf8');
const activity = read('android/app/src/main/java/kr/co/feel2real/codi/MainActivity.java');

test('given the Codi activity when Android back is pressed then it is handled by the WebView history first', () => {
  // given
  const body = activity.slice(activity.indexOf('void goBackOrBackground()'));
  // when
  const registered = /getOnBackPressedDispatcher\(\)\.addCallback\(this, new OnBackPressedCallback\(true\)/.test(activity)
    && /handleOnBackPressed\(\) \{\s*goBackOrBackground\(\);/.test(activity);
  // then
  assert.ok(registered, 'back callback must be registered in onCreate');
  assert.match(body, /BackNavigation\.onBack\(view != null && view\.canGoBack\(\), onError\)/);
  assert.match(body, /CodiErrorPage\.isShowing\(view\.getUrl\(\)/, 'an error screen goes back to Codi, not to the failed screen');
  assert.match(body, /Action\.TO_CODI\) view\.loadUrl\(codiOrigin\(\) \+ BuildConfig\.ENTRY_PATH\)/);
  assert.match(body, /view\.goBack\(\)/);
  assert.match(body, /moveTaskToBack\(true\)/, 'with no history the app goes to background instead of closing');
  assert.ok(!/\bfinish\(\)/.test(body));
});

test('given the back-button release when reading versions then code and name moved past 0.4.11 (18) together', () => {
  // given
  const gradle = read('android/app/build.gradle');
  const pkg = JSON.parse(read('package.json'));
  // when
  const code = Number(gradle.match(/versionCode (\d+)/)[1]);
  const name = gradle.match(/versionName "([^"]+)"/)[1];
  // then
  assert.ok(code > 18);
  assert.equal(name, pkg.version);
  assert.notEqual(name, '0.4.11');
});
