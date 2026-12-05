'use strict';

const codiLaunchTargets = {
  android: ['intent://#Intent;package=com.anthropic.claude;end',
    'https://play.google.com/store/apps/details?id=com.anthropic.claude'],
  ios: ['claude://', 'https://apps.apple.com/app/id6473753684']
};

async function openCodiApp(platform, launcher) {
  const [app, store] = codiLaunchTargets[platform];
  try {
    if ((await launcher.openUrl({ url: app })).completed) return;
  } catch {
    // The OS may reject the scheme or report completed=false when the app is absent.
  }
  if (!(await launcher.openUrl({ url: store })).completed) throw new Error('store_unavailable');
}

// The installed Android app loads F2R in a WebView without the native bridge, so it looks like 'web'.
// There, opening an outside https link hands it to Android: the Play Store page shows 「열기」 when Claude is installed.
function inAndroidAppShell(win) {
  return !win.Capacitor?.getPlatform && /Android.*; wv\)/.test(win.navigator?.userAgent || '');
}

function connectionHistory(rows, now) {
  if (!Array.isArray(rows)) throw new Error('invalid_status');
  if (rows.some(row => row.revoked === false && Date.parse(row.expires_at) > now)) return 'active';
  return rows.length ? 'disconnected' : 'first';
}

function bindCodiStart(win, doc) {
  const platform = win.Capacitor?.getPlatform?.() ?? 'web';
  const native = platform === 'android' || platform === 'ios';
  const shell = !native && inAndroidAppShell(win);
  const plugins = win.Capacitor?.Plugins;
  const start = doc.getElementById('codiStart');
  const guide = doc.getElementById('codiConnectGuide');
  const title = doc.getElementById('codiGuideTitle');
  const intro = doc.getElementById('codiGuideIntro');
  const proceed = doc.getElementById('codiContinue');
  const launchStatus = doc.getElementById('codiLaunchStatus');
  const guideStatus = doc.getElementById('codiGuideStatus');
  if (!native && !shell) proceed.textContent = 'Claude 다운로드 페이지 열기';
  const openFromShell = () => win.location.assign(codiLaunchTargets.android[1]);

  function closeGuide() {
    if (guide.close) guide.close();
    else guide.removeAttribute('open');
    start.focus();
  }
  doc.getElementById('codiGuideClose').addEventListener('click', closeGuide);

  start.addEventListener('click', async () => {
    start.disabled = true;
    launchStatus.textContent = '';
    guideStatus.textContent = '';
    try {
      let state;
      const controller = new AbortController();
      const timeout = win.setTimeout(() => controller.abort(), 5000);
      try {
        const response = await win.fetch('/api/mcp/connections?view=status', {
          headers: { Accept: 'application/json' }, cache: 'no-store', signal: controller.signal
        });
        if (response.ok) state = connectionHistory(await response.json(), Date.now());
      } catch {
        // Without status the native launcher remains available.
      } finally {
        win.clearTimeout(timeout);
      }
      if ((native || shell) && (state === 'active' || !state)) {
        if (shell) openFromShell();
        else await openCodiApp(platform, plugins?.AppLauncher);
        return;
      }
      title.textContent = state === 'disconnected' ? '연결이 끊겼어요' : 'F2R 코디 연결하기';
      intro.textContent = state === 'disconnected'
        ? 'F2R 코디 연결이 끊겼어요. 30일 동안 쓰지 않았거나 비밀번호를 바꾸면 끊깁니다. 아래 순서로 다시 연결해 주세요.'
        : '처음 한 번, 약 3분이면 됩니다.';
      if (guide.showModal) guide.showModal();
      else {
        guide.setAttribute('open', '');
        doc.getElementById('codiGuideClose').focus();
      }
    } catch {
      launchStatus.textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
    } finally {
      start.disabled = false;
    }
  });

  proceed.addEventListener('click', async () => {
    if (shell) {
      openFromShell();
      closeGuide();
      return;
    }
    if (!native) {
      win.location.assign('https://claude.ai/download');
      return;
    }
    proceed.disabled = true;
    try {
      await openCodiApp(platform, plugins?.AppLauncher);
      closeGuide();
    } catch {
      guideStatus.textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
    } finally {
      proceed.disabled = false;
    }
  });
}

if (typeof module !== 'undefined' && module.exports) module.exports = { bindCodiStart, openCodiApp, connectionHistory, inAndroidAppShell };
if (typeof document !== 'undefined') bindCodiStart(window, document);
