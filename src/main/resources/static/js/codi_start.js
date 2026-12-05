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
        : 'Claude가 열리면 아래 순서로 F2R 커넥터를 한 번만 연결하세요. 다음부터는 코디만 누르면 됩니다.';
      if (guide.showModal) guide.showModal();
      else {
        guide.setAttribute('open', '');
        doc.getElementById('codiGuideClose').focus();
      }
      // Not connected yet: open Claude right away (Play Store installs it when absent); the guide waits here for the connector step.
      if (shell) openFromShell();
      else if (native) await openCodiApp(platform, plugins?.AppLauncher);
    } catch {
      launchStatus.textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
    } finally {
      button.disabled = false;
    }
  }

  start.addEventListener('click', () => run(start, ''));
  // Feature cards: watch the homepage short first, then hand the task to Claude in one tap.
  const player = doc.getElementById('codiPlayer');
  let picked = null;
  if (player) {
    const video = player.querySelector('video');
    const stop = () => { video.pause(); if (player.close) player.close(); else player.removeAttribute('open'); };
    player.querySelector('[data-player-close]').addEventListener('click', stop);
    player.querySelector('[data-player-go]').addEventListener('click', async event => {
      const card = picked;
      stop();
      if (card) await run(event.currentTarget, card.dataset.say);
    });
  }
  for (const task of doc.querySelectorAll?.('[data-say]') ?? []) {
    task.addEventListener('click', () => {
      if (!player || !task.dataset.video) return run(task, task.dataset.say);
      picked = task;
      const video = player.querySelector('video');
      video.poster = task.dataset.video + '.jpg';
      video.src = task.dataset.video + '.mp4';
      player.querySelector('.codi-player-title').textContent = task.querySelector('b')?.textContent || '';
      if (player.showModal) player.showModal(); else player.setAttribute('open', '');
      video.play?.()?.catch?.(() => {});
    });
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

/** Short orbit label: card name without the trailing 「코디」 (정부지원 → 지원, 모의고사 → 모의 to fit a 46px circle). */
function orbitLabel(name) {
  const short = String(name || '').replace(/코디$/, '');
  return { 정부지원: '지원', 모의고사: '모의' }[short] || short;
}

/** Grow the player out of the tapped circle: remember where the circle sits relative to the screen centre. */
function focusFrom(doc, node) {
  const player = doc.getElementById('codiPlayer');
  const win = doc.defaultView;
  if (!player || !node.getBoundingClientRect || !win) return;
  const box = node.getBoundingClientRect();
  player.classList.add('is-focus');
  player.style.setProperty('--from-x', `${Math.round(box.left + box.width / 2 - win.innerWidth / 2)}px`);
  player.style.setProperty('--from-y', `${Math.round(box.top + box.height / 2 - win.innerHeight / 2)}px`);
  const video = player.querySelector('video');
  if (video) {
    video.controls = false;
    video.onclick = () => (video.paused ? video.play?.() : video.pause());
  }
}

/** Homepage-style orbit: Codi in the middle, every feature card as a circle on one ring. Tapping a circle taps its card. */
function buildCodiOrbit(doc) {
  const host = doc.getElementById('codiOrbit');
  const cards = [...(doc.querySelectorAll?.('.codi-cards [data-say]') ?? [])];
  if (!host || cards.length === 0) return 0;
  const spin = doc.createElement('div');
  spin.className = 'codi-orbit-spin';
  cards.forEach((card, k) => {
    const node = doc.createElement('button');
    node.type = 'button';
    node.className = 'codi-orbit-node';
    node.style.setProperty('--a', `${(k * 360) / cards.length}deg`);
    const name = card.querySelector('b')?.textContent || '';
    node.setAttribute('aria-label', name);
    const poster = card.querySelector('img')?.getAttribute('src');
    if (poster) node.style.setProperty('--poster', `url("${poster}")`);
    node.innerHTML = `<i><span>${orbitLabel(name)}</span></i>`;
    node.addEventListener('click', () => {
      focusFrom(doc, node);
      card.click();
    });
    spin.appendChild(node);
  });
  const codi = doc.createElement('img');
  codi.className = 'codi-orbit-codi';
  codi.src = host.dataset.codiPose;
  codi.alt = 'F2R 코디';
  host.append(spin, codi);
  doc.documentElement.classList.add('has-codi-orbit');
  return cards.length;
}

if (typeof module !== 'undefined' && module.exports) module.exports = { bindCodiStart, openCodiApp, connectionHistory, inAndroidAppShell, buildCodiOrbit, orbitLabel, focusFrom };
if (typeof document !== 'undefined') { bindCodiStart(window, document); buildCodiOrbit(document); }
