import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const app = new URL('../', import.meta.url);
const res = 'android/app/src/main/res/';
const ios = 'ios/App/App/';
const assets = ios + 'Assets.xcassets/';
const source = path => readFileSync(new URL(path, app), 'utf8');

function png(path, edge, colorType) {
  const bytes = readFileSync(new URL(path, app));
  assert.equal(bytes.subarray(0, 8).toString('hex'), '89504e470d0a1a0a', path);
  assert.equal(bytes.toString('ascii', 12, 16), 'IHDR', path);
  assert.deepEqual([bytes.readUInt32BE(16), bytes.readUInt32BE(20), bytes[25]],
    [edge, edge, colorType], path);
}

test('given five Android densities when loading each launcher then all PNG sizes match the platform', () => {
  for (const [density, scale] of Object.entries({ mdpi: 1, hdpi: 1.5, xhdpi: 2, xxhdpi: 3, xxxhdpi: 4 })) {
    const folder = res + 'mipmap-' + density + '/';
    png(folder + 'ic_launcher.png', 48 * scale, 2);
    png(folder + 'ic_launcher_round.png', 48 * scale, 6);
    png(folder + 'ic_launcher_foreground.png', 108 * scale, 6);
  }
  for (const icon of ['ic_launcher', 'ic_launcher_round']) {
    const xml = source(res + 'mipmap-anydpi-v26/' + icon + '.xml');
    assert.match(xml, /<background android:drawable="@color\/ic_launcher_background"/);
    assert.match(xml, /<foreground android:drawable="@mipmap\/ic_launcher_foreground"/);
  }
  assert.match(source(res + 'values/ic_launcher_background.xml'), />#CFF1E4</);
});

test('given native splash and iOS icon catalogs when resolving assets then each uses its own artwork at the declared scale', () => {
  const [icon] = JSON.parse(source(assets + 'AppIcon.appiconset/Contents.json')).images;
  png(assets + 'AppIcon.appiconset/' + icon.filename, 1024, 2);
  const splashes = JSON.parse(source(assets + 'Splash.imageset/Contents.json')).images;
  assert.deepEqual(splashes.map(entry => entry.scale).sort(), ['1x', '2x', '3x']);
  for (const splash of splashes) {
    png(assets + 'Splash.imageset/' + splash.filename, 160 * parseInt(splash.scale, 10), 2);
  }
  png(res + 'drawable-xxhdpi/codi_splash.png', 864, 6);
  assert.match(source(res + 'drawable/splash.xml'), /@drawable\/codi_splash/);
  assert.match(source(res + 'values/styles.xml'), /windowSplashScreenAnimatedIcon">@drawable\/codi_splash/);
});

test('given the 0.4.2 launcher when resolving platform labels and package IDs then 코디 keeps the installed identity', () => {
  const strings = source(res + 'values/strings.xml');
  assert.match(strings, /name="app_name">코디<\/string>/);
  assert.match(strings, /name="title_activity_main">코디<\/string>/);
  assert.match(source(ios + 'Info.plist'), /<key>CFBundleDisplayName<\/key>\s*<string>코디<\/string>/);
  assert.match(source('android/app/build.gradle'), /applicationId member \? "kr\.co\.feel2real\.newstart" : "kr\.co\.feel2real\.codi"/);
  assert.match(source('scripts/build-web.cjs'), /codi: \{ id: 'kr\.co\.feel2real\.codi', name: '코디', entry: '\/codi' \}/);
  const project = source('ios/App/App.xcodeproj/project.pbxproj');
  const ids = [...project.matchAll(/PRODUCT_BUNDLE_IDENTIFIER = ([^;]+);/g)].map(match => match[1]);
  assert.deepEqual([...new Set(ids)], ['kr.co.feel2real.codi']);
});

test('given the Codi app when the first screen opens then the server already sees the app login mark', () => {
  // given / when
  const config = source('capacitor.config.js');
  const marker = source('android/app/src/main/java/kr/co/feel2real/codi/AppLogin.java');

  // then
  assert.match(config, /appendUserAgent: 'CodiApp\/login1'/);
  assert.match(marker, /UA_MARK = "CodiApp\/login1"/);
});
