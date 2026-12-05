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


const CODI_ADDRESS = 'https://feel2real.co.kr/mcp';
const CONNECTORS_URL = 'https://claude.ai/settings/connectors';
// 2026-12-05 원장 지시: 설명 없이 버튼만 누르면 한 단계씩. 한 화면 = 동그라미 하나 + 짧은 제목 + 버튼 하나.
const SETUP_STEPS = [
  { key: 'claude', dot: 'Claude', title: 'Claude 앱', go: 'Claude 받기', act: 'store' },
  { key: 'connect', dot: '연결', title: '코디 연결', go: '주소 복사 · Claude 열기', act: 'connect' },
  { key: 'academy', dot: '학원', title: '학원 확인', go: 'Claude로 확인', say: '우리 학원 세팅 점검해 줘' },
  { key: 'students', dot: '학생', title: '학생 명단', go: '명단 사진 보내기', say: '출석부 사진으로 학생 명단 등록해 줘' },
  { key: 'ledger', dot: '장부', title: '통장 장부', go: '거래내역 보내기', say: '통장 거래내역 장부에 넣어 줘' }
];

/** First step not finished yet; SETUP_STEPS.length when everything is done. */
function nextSetupStep(done) {
  const k = SETUP_STEPS.findIndex(step => !done.includes(step.key));
  return k < 0 ? SETUP_STEPS.length : k;
}

/**
 * Step-by-step setup dialog (#codiSetup). io: { openStore, openClaude(sentence, url), copy(text), connectionState() }.
 * A step counts as done when the user comes back to the app after its button (connect: only when the server says active).
 */
function bindCodiSetup(win, doc, io) {
  const dialog = doc.getElementById('codiSetup');
  if (!dialog) return null;
  const q = selector => dialog.querySelector(selector);
  const dots = q('[data-setup-dots]'), face = q('[data-setup-face]'), title = q('[data-setup-title]');
  const chips = q('[data-setup-chips]'), go = q('[data-setup-go]'), status = q('[data-setup-status]');
  let done = [];
  try { done = JSON.parse(win.localStorage?.getItem('codi-setup') || '[]'); } catch { done = []; }
  let now = nextSetupStep(done), pending = false;
  const save = () => { try { win.localStorage?.setItem('codi-setup', JSON.stringify(done)); } catch { /* per-device convenience only */ } };
  const mark = key => { if (!done.includes(key)) done.push(key); save(); };

  function render() {
    const step = SETUP_STEPS[now];
    dots.innerHTML = SETUP_STEPS.map((s, k) =>
      `<li class="${done.includes(s.key) ? 'is-done' : ''}${k === now ? ' is-now' : ''}"><i>${done.includes(s.key) ? '✓' : k + 1}</i><span>${s.dot}</span></li>`).join('');
    face.textContent = String(now + 1);
    title.textContent = step.title;
    go.textContent = step.go;
    chips.innerHTML = (step.chips || []).map(c => `<li>${c}</li>`).join('');
    status.textContent = '';
  }
  function finishOrNext() {
    now = nextSetupStep(done);
    if (now >= SETUP_STEPS.length) { close(); io.onReady?.(); return; }
    render();
  }
  function open(at) {
    now = at ?? nextSetupStep(done);
    if (now >= SETUP_STEPS.length) now = 0;
    render();
    if (dialog.showModal) dialog.showModal(); else dialog.setAttribute('open', '');
  }
  function close() { if (dialog.close) dialog.close(); else dialog.removeAttribute('open'); }

  async function act() {
    const step = SETUP_STEPS[now];
    pending = step.key;
    if (step.act === 'store') return io.openStore();
    if (step.act === 'connect') {
      const copied = await io.copy(CODI_ADDRESS);
      status.textContent = copied ? '주소를 복사했어요.' : CODI_ADDRESS;
      return io.openClaude('', CONNECTORS_URL);
    }
    await io.copy(step.say);
    return io.openClaude(step.say);
  }
  async function back() {
    if (!pending) return;
    const key = pending;
    pending = false;
    if (key === 'connect' && (await io.connectionState()) !== 'active') {
      status.textContent = '아직 연결 전이에요. 한 번 더 눌러 주세요.';
      return;
    }
    mark(key);
    finishOrNext();
  }

  go.addEventListener('click', act);
  q('[data-setup-next]').addEventListener('click', () => { mark(SETUP_STEPS[now].key); finishOrNext(); });
  q('[data-setup-close]').addEventListener('click', close);
  doc.addEventListener?.('visibilitychange', () => { if (doc.visibilityState === 'visible') back(); });
  win.addEventListener?.('focus', back);

  return {
    open, back,
    ready: () => nextSetupStep(done) >= SETUP_STEPS.length,
    connected() { mark('claude'); mark('connect'); }
  };
}

/**
 * 2026-12-05 원장 지시: 동그라미를 누르면 Claude만 열리고 뭘 해야 할지 몰랐다.
 * Claude 앱은 말을 미리 채워 열 수 없으므로, 열기 전에 한 화면으로 「복사한 말 → 붙여넣기 → 보내기」를 보여 준다.
 * copied = 클립보드 복사 성공.
 */
function handoffSteps(copied) {
  return [
    'Claude 열기',
    copied ? '입력창이 비어 있으면 길게 눌러 「붙여넣기」' : '입력창이 비어 있으면 위 말을 그대로 쓰기',
    '보내기 ↑'
  ];
}

/**
 * 2026-12-05 원장 확인: 설치 앱에서 「맡기기」를 누르면 Claude가 있어도 Play 스토어 다운로드 화면으로 갔다.
 * 설치 앱(WebView, 네이티브 연결 없음)은 밖으로 나가는 https 주소를 Android에 넘긴다 →
 * claude.ai 주소를 넘기면 Claude 앱(있으면) 또는 브라우저의 Claude가 열리고, 브라우저는 말까지 채워진다.
 */
function claudeWebUrl(sentence) {
  return sentence ? `https://claude.ai/new?q=${encodeURIComponent(sentence)}` : 'https://claude.ai/new';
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

  async function connectionState() {
    const controller = new AbortController();
    const timeout = win.setTimeout(() => controller.abort(), 5000);
    try {
      const response = await win.fetch('/api/mcp/connections?view=status', {
        headers: { Accept: 'application/json' }, cache: 'no-store', signal: controller.signal
      });
      return response.ok ? connectionHistory(await response.json(), Date.now()) : undefined;
    } catch {
      return undefined; // Without status the native launcher remains available.
    } finally {
      win.clearTimeout(timeout);
    }
  }

  async function openClaude(sentence, webUrl) {
    if (native) await openCodiApp(platform, plugins?.AppLauncher);
    else win.location.assign(webUrl || claudeWebUrl(sentence));
  }

  const setup = bindCodiSetup(win, doc, {
    copy: copySentence,
    connectionState,
    openClaude,
    openStore: () => (shell ? openFromShell() : native ? openCodiApp(platform, plugins?.AppLauncher) : win.location.assign('https://claude.ai/download')),
    onReady: () => { start.textContent = '코디에게 직접 말하기'; }
  });
  if (setup && !setup.ready()) start.textContent = '시작하기';

  // Paste guide shown before Claude opens (app only — the web opens claude.ai/new?q= with the sentence filled in).
  const handoff = doc.getElementById('codiHandoff');
  let handoffSay = '';
  function showHandoff(sentence, copied) {
    handoffSay = sentence;
    handoff.querySelector('[data-handoff-say]').textContent = `「${sentence}」`;
    handoff.querySelector('[data-handoff-copied]').textContent = copied ? '복사했어요' : '이렇게 말해 주세요';
    const steps = handoff.querySelector('[data-handoff-steps]');
    steps.textContent = '';
    for (const text of handoffSteps(copied)) {
      const li = doc.createElement('li');
      li.textContent = text;
      steps.appendChild(li);
    }
    handoff.querySelector('[data-handoff-status]').textContent = '';
    if (handoff.showModal) handoff.showModal(); else handoff.setAttribute('open', '');
  }
  if (handoff) {
    const closeHandoff = () => (handoff.close ? handoff.close() : handoff.removeAttribute('open'));
    handoff.querySelector('[data-handoff-close]').addEventListener('click', closeHandoff);
    handoff.querySelector('[data-handoff-go]').addEventListener('click', async () => {
      try {
        await openClaude(handoffSay);
        closeHandoff();
      } catch {
        handoff.querySelector('[data-handoff-status]').textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
      }
    });
  }

  // One tap: copy the task sentence, then hand over to Claude. Setup appears only when not connected.
  async function run(button, sentence) {
    button.disabled = true;
    launchStatus.textContent = '';
    guideStatus.textContent = '';
    try {
      const state = await connectionState();
      if (state === 'active') setup?.connected();
      if (state === 'active' || (!state && (native || shell))) {
        const copied = await copySentence(sentence);
        if (sentence && handoff && (native || shell)) {
          showHandoff(sentence, copied);
          return;
        }
        await openClaude(sentence);
        return;
      }
      if (setup) {
        setup.open(1);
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
      // Not connected yet: open Claude right away (the installed app opens Claude's connector settings); the guide waits here for the connector step.
      if (shell) win.location.assign(CONNECTORS_URL);
      else if (native) await openCodiApp(platform, plugins?.AppLauncher);
    } catch {
      launchStatus.textContent = '앱을 열 수 없습니다. 코디 앱 버전과 스토어를 확인하세요.';
    } finally {
      button.disabled = false;
    }
  }

  start.addEventListener('click', () => (setup && !setup.ready() ? setup.open() : run(start, '')));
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
      win.location.assign(CONNECTORS_URL);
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

/** Short orbit label: card name without the trailing 「코디」 (정부지원 → 지원, 모의고사 → 모의, 사업계획서 → 계획서 to fit a 46px circle). */
function orbitLabel(name) {
  const short = String(name || '').replace(/코디$/, '');
  return { 정부지원: '지원', 모의고사: '모의', 사업계획서: '계획서' }[short] || short;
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

if (typeof module !== 'undefined' && module.exports) module.exports = { bindCodiStart, openCodiApp, connectionHistory, inAndroidAppShell, buildCodiOrbit, orbitLabel, focusFrom, bindCodiSetup, nextSetupStep, SETUP_STEPS, handoffSteps, claudeWebUrl };
if (typeof document !== 'undefined') { bindCodiStart(window, document); buildCodiOrbit(document); }
