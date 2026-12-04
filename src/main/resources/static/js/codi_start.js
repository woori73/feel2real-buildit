'use strict';

const codiConnectorAddress = 'https://feel2real.co.kr/mcp';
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

function bindCodiStart(win, doc) {
  const platform = win.Capacitor?.getPlatform?.() ?? 'web';
  const native = platform === 'android' || platform === 'ios';
  const plugins = win.Capacitor?.Plugins;
  const start = doc.getElementById('codiStart');
  const guide = doc.getElementById('codiConnectGuide');
  const copy = doc.getElementById('codiCopyAddress');
  const proceed = doc.getElementById('codiContinue');
  const launchStatus = doc.getElementById('codiLaunchStatus');
  const guideStatus = doc.getElementById('codiGuideStatus');
  let toastTimer;
  if (!native) proceed.textContent = 'Claude 다운로드 페이지 열기';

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
      if (native) {
        const controller = new AbortController();
        const timeout = win.setTimeout(() => controller.abort(), 5000);
        let connected = false;
        try {
          const response = await win.fetch('/api/mcp/connections/active', {
            headers: { Accept: 'application/json' }, cache: 'no-store', signal: controller.signal
          });
          connected = response.ok && (await response.json()) === true;
        } catch {
          // The setup guide is still usable without the status service.
        } finally {
          win.clearTimeout(timeout);
        }
        if (connected) {
          await openCodiApp(platform, plugins?.AppLauncher);
          return;
        }
      }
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

  copy.addEventListener('click', async () => {
    win.clearTimeout(toastTimer);
    try {
      if (native) await plugins.Clipboard.write({ string: codiConnectorAddress });
      else await win.navigator.clipboard.writeText(codiConnectorAddress);
      guideStatus.textContent = '주소를 복사했습니다';
      toastTimer = win.setTimeout(() => { guideStatus.textContent = ''; }, 2500);
    } catch {
      guideStatus.textContent = '위 주소를 길게 눌러 복사하세요.';
    }
  });

  proceed.addEventListener('click', async () => {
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

if (typeof module !== 'undefined' && module.exports) module.exports = { bindCodiStart, openCodiApp };
if (typeof document !== 'undefined') bindCodiStart(window, document);
