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

  async function copySentence(sentence) {
    if (!sentence) return false;
    try {
      if (native) await plugins.Clipboard.write({ string: sentence });
      else await win.navigator.clipboard.writeText(sentence);
      return true;
    } catch {
      return false;
    }
  }

  // One tap: copy the task sentence, then hand over to Claude. Setup appears only when not connected.
  async function run(button, sentence) {
    button.disabled = true;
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
      if (state === 'active' || (!state && (native || shell))) {
        const copied = await copySentence(sentence);
        if (sentence) {
          launchStatus.textContent = copied
            ? `「${sentence}」를 복사했어요. Claude 입력창을 길게 눌러 붙여넣으세요.`
            : `Claude에서 「${sentence}」라고 말해 주세요.`;
        }
        if (shell) openFromShell();
        else if (native) await openCodiApp(platform, plugins?.AppLauncher);
        else win.location.assign(sentence ? `https://claude.ai/new?q=${encodeURIComponent(sentence)}` : 'https://claude.ai/new');
        return;
      }
      title.textContent = state === 'disconnected' ? '연결이 끊겼어요' : '처음 한 번 연결하기';
      intro.textContent = state === 'disconnected'
        ? 'F2R 코디 연결이 끊겼어요. 30일 동안 쓰지 않았거나 비밀번호를 바꾸면 끊깁니다. 아래 순서로 다시 연결해 주세요.'
        : '코디는 원장님의 Claude에서 일합니다. 처음 한 번만 연결하면 다음부터는 버튼만 누르면 됩니다. 연결은 PC의 claude.ai에서 하는 것이 가장 쉽습니다.';
      if (guide.showModal) guide.showModal();
      else {
        guide.setAttribute('open', '');
        doc.getElementById('codiGuideClose').focus();
      }
    } catch {
      launchStatus.textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
    } finally {
      button.disabled = false;
    }
  }

  start.addEventListener('click', () => run(start, ''));
  const firstTime = doc.getElementById('codiFirstTime');
  const setup = doc.getElementById('codiSetup');
  if (setup) setup.addEventListener('click', () => {
    title.textContent = '처음 한 번 연결하기';
    if (guide.showModal) guide.showModal(); else guide.setAttribute('open', '');
  });
  // Connected directors do not need the first-time card.
  if (firstTime) win.fetch('/api/mcp/connections?view=status', { headers: { Accept: 'application/json' }, cache: 'no-store' })
    .then(r => (r.ok ? r.json() : null))
    .then(rows => { if (rows && connectionHistory(rows, Date.now()) === 'active') firstTime.hidden = true; })
    .catch(() => {});
  for (const task of doc.querySelectorAll?.('[data-say]') ?? []) {
    task.addEventListener('click', () => run(task, task.dataset.say));
  }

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
