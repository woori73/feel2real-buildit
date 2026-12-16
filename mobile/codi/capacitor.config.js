// The launcher and the WebView allowlist must come from the same build.
const { origin } = require('./.build/target.json');
module.exports = {
  appId: 'kr.co.feel2real.codi',
  appName: '코디',
  // Native bridge debug payloads can contain recognized speech. Never log them.
  loggingBehavior: 'none',
  ios: { includePlugins: ['@capacitor/app-launcher', '@capacitor/camera', '@capacitor/clipboard'] },
  // 서버가 「앱 간편 로그인」(크롬 로그인 → 앱으로 돌아오기)을 쓸 새 앱인지 알도록, 첫 화면을 열기 전부터 표시를 붙인다(AppLogin.UA_MARK).
  android: { webContentsDebuggingEnabled: false, appendUserAgent: 'CodiApp/login1' },
  webDir: '.build/www',
  server: { allowNavigation: [new URL(origin).hostname, 'nid.naver.com', 'kauth.kakao.com', 'accounts.kakao.com'], errorPath: 'offline.html' }
};
