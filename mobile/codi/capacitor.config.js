// The launcher and the WebView allowlist must come from the same build.
const { origin } = require('./.build/target.json');
module.exports = {
  appId: 'kr.co.feel2real.codi',
  appName: 'F2R 코디',
  // Native bridge debug payloads can contain recognized speech. Never log them.
  loggingBehavior: 'none',
  android: { webContentsDebuggingEnabled: false },
  webDir: '.build/www',
  // The document-start native bridge is injected into server.url's origin.
  // A localhost shell redirect plus allowNavigation alone leaves modern
  // Android WebViews at /codi without Capacitor or SpeechRecognition.
  server: {
    url: origin,
    appStartPath: '/codi',
    cleartext: false,
    allowNavigation: [new URL(origin).hostname],
    errorPath: 'offline.html'
  }
};
