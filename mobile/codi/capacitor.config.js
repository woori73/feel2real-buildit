// The launcher and the WebView allowlist must come from the same build.
const { origin } = require('./.build/target.json');
module.exports = {
  appId: 'kr.co.feel2real.codi',
  appName: 'F2R 코디',
  // Native bridge debug payloads can contain recognized speech. Never log them.
  loggingBehavior: 'none',
  ios: { includePlugins: ['@capacitor/app-launcher', '@capacitor/clipboard'] },
  android: { webContentsDebuggingEnabled: false },
  webDir: '.build/www',
  server: { allowNavigation: [new URL(origin).hostname], errorPath: 'offline.html' }
};
