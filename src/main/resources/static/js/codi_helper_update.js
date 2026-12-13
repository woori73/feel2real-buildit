// 「도우미 업데이트」(원장 2026-12-13): 휴대폰의 코디 도우미가 서버가 아는 최신 판보다 낮으면 카드 하나를 띄운다.
// [업데이트] 한 번 → 코디 앱이 고정된 도우미 릴리스에서 APK를 받아 시스템 설치 창을 연다. 사람은 「업데이트」만 누른다.
// 같은 서명이라 연결 열쇠는 그대로이고 도우미가 스스로 다시 붙는다. 설치가 끝나면 판을 다시 보고 카드를 거둔다.
// 대화 화면에서는 하루 한 번만 보이고(「나중에」도 하루), 「내 폰 연결」 화면에서는 낮은 동안 늘 보인다.
(function () {
  'use strict';
  const DAY_MS = 24 * 60 * 60 * 1000;
  const SEEN_KEY = 'codiHelperUpdateSeen';
  const SAY = {
    working: '새 도우미를 받는 중이에요. 설치 창이 뜨면 「업데이트」를 눌러 주세요.',
    allowSource: '「이 출처 허용」을 켜고 뒤로 돌아오세요. 처음 한 번만 하면 돼요.',
    sourceOff: '「이 출처 허용」을 켜야 업데이트할 수 있어요. 버튼을 다시 눌러 주세요.',
    failed: '업데이트를 마치지 못했어요. 버튼을 다시 눌러 주세요.',
    done: '도우미를 새 버전으로 바꿨어요. 연결은 그대로예요.',
  };

  /** '0.8.10' 같은 판 이름 → 숫자 배열. 판 꼴이 아니면 null. */
  function parseVersion(name) {
    const text = String(name == null ? '' : name).trim();
    if (!/^\d+(\.\d+){0,3}$/.test(text)) return null;
    return text.split('.').map(Number);
  }

  /** 판 이름 비교: a<b → -1, 같음 0, a>b → 1. 하나라도 판 꼴이 아니면 null. 0.8.9 < 0.8.10(글자 비교 아님). */
  function compareVersions(a, b) {
    const x = parseVersion(a), y = parseVersion(b);
    if (!x || !y) return null;
    for (let i = 0; i < Math.max(x.length, y.length); i++) {
      const d = (x[i] || 0) - (y[i] || 0);
      if (d) return d < 0 ? -1 : 1;
    }
    return 0;
  }

  /**
   * 설치된 도우미가 최신보다 낮은가. versionCode가 둘 다 있으면 그것으로(안드로이드가 업데이트를 판단하는 값), 없으면 이름으로 본다.
   * 도우미 포크가 없거나(설치 카드가 맡음) 코디 앱이 판을 알려 주지 않으면(예전 앱) false.
   * @param info CodiHelper.status() {forkInstalled, canInstall, helperVersionName, helperVersionCode}
   * @param latest 서버 /api/codi/phone 의 helperLatest {versionCode, versionName} 또는 null
   */
  function outdated(info, latest) {
    if (!info || !info.forkInstalled || !info.canInstall || !latest) return false;
    const have = Number(info.helperVersionCode), want = Number(latest.versionCode);
    if (have > 0 && want > 0) return have < want;
    return compareVersions(info.helperVersionName, latest.versionName) === -1;
  }

  /** 대화 화면 카드를 지금 띄울까: 이 최신 판으로 하루 안에 보였거나 「나중에」를 눌렀으면 띄우지 않는다. */
  function chatCardDue(seen, latest, now) {
    if (!seen || !latest) return true;
    if (Number(seen.code) !== Number(latest.versionCode)) return true;
    return !(now - Number(seen.at) < DAY_MS);
  }

  /** 카드 첫 줄. 설치된 판 이름을 모르면 화살표 없이. */
  function cardText(info, latest) {
    const have = info && info.helperVersionName;
    const want = latest && latest.versionName;
    return have && want ? `도우미 새 버전이 있어요 (현재 ${have} → ${want})` : '도우미 새 버전이 있어요';
  }

  /**
   * [업데이트] 한 번: 받기 → (출처 허용이 꺼져 있으면 그 화면을 열고 돌아오면 한 번 더) → 시스템 설치 창.
   * @returns {installed:boolean, message:string}
   */
  async function runUpdate(helper, onSay) {
    const say = onSay || (() => {});
    say(SAY.working);
    let done;
    try {
      done = await helper.updateHelper();
    } catch (e) {
      if (!e || e.message !== 'needs_source_permission') return { installed: false, message: (e && e.message) || SAY.failed };
      say(SAY.allowSource);
      const source = await helper.openUnknownSources().catch(() => null);
      if (!source || !source.allowed) return { installed: false, message: SAY.sourceOff };
      say(SAY.working);
      try { done = await helper.updateHelper(); } catch (again) { return { installed: false, message: (again && again.message) || SAY.failed }; }
    }
    if (!done || !done.installed) return { installed: false, message: (done && done.reason) || SAY.failed };
    return { installed: true, message: SAY.done };
  }

  const api = { parseVersion, compareVersions, outdated, chatCardDue, cardText, runUpdate, SAY, DAY_MS, SEEN_KEY };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof window === 'undefined' || typeof document === 'undefined') return;
  window.CodiHelperUpdate = api;

  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  const readSeen = () => { try { return JSON.parse(localStorage.getItem(SEEN_KEY) || 'null'); } catch (_) { return null; } };
  const markSeen = (latest) => {
    try { localStorage.setItem(SEEN_KEY, JSON.stringify({ code: latest.versionCode, at: Date.now() })); } catch (_) { /* 저장 못 해도 동작 */ }
  };
  let card = null, busy = false, checked = 0;
  const CHECK_EVERY_MS = 10 * 60 * 1000;

  async function versions() {
    const h = helper();
    if (!h || typeof h.updateHelper !== 'function') return null;
    const res = await fetch('/api/codi/phone', { credentials: 'same-origin', cache: 'no-store' });
    if (!res.ok) return null;
    const latest = (await res.json()).helperLatest || null;
    return { h, info: await h.status(), latest };
  }

  function build(info, latest, onPhonePage) {
    const box = document.createElement('section');
    box.className = onPhonePage ? 'phone-card helper-update' : 'codi-vault-offer helper-update';
    box.setAttribute('aria-label', '도우미 업데이트');
    const q = document.createElement('p');
    q.className = onPhonePage ? '' : 'codi-vault-offer-q';
    q.textContent = cardText(info, latest);
    const note = document.createElement('p');
    note.className = onPhonePage ? 'note' : 'codi-vault-offer-note';
    note.textContent = '누르면 코디가 받아서 설치 창을 열어요. 「업데이트」만 눌러 주세요. 연결은 그대로 이어져요.';
    const row = document.createElement('div');
    row.className = onPhonePage ? 'actions' : 'codi-vault-offer-actions';
    const status = document.createElement('p');
    status.className = onPhonePage ? 'note' : 'codi-vault-offer-status';
    status.setAttribute('role', 'status');
    const go = document.createElement('button');
    go.type = 'button';
    go.className = 'primary';
    go.textContent = '업데이트';
    row.append(go);
    if (!onPhonePage) {
      const later = document.createElement('button');
      later.type = 'button';
      later.textContent = '나중에';
      later.addEventListener('click', () => { markSeen(latest); box.remove(); card = null; });
      row.append(later);
    }
    go.addEventListener('click', async () => {
      const h = helper();
      if (!h) return;
      go.disabled = true;
      const out = await runUpdate(h, (text) => { status.textContent = text; });
      status.textContent = out.message;
      go.disabled = false;
      if (out.installed) setTimeout(() => { checked = 0; void check(); }, 1500);
    });
    box.append(q, note, row, status);
    return box;
  }

  async function check() {
    if (busy || document.visibilityState !== 'visible' || Date.now() - checked < (card ? 5000 : CHECK_EVERY_MS)) return;
    busy = true; checked = Date.now();
    try {
      const now = await versions();
      if (!now) return;
      const slot = document.getElementById('helperUpdateSlot');
      if (!outdated(now.info, now.latest)) {
        // 업데이트가 끝났으면(또는 필요 없으면) 카드를 거둔다.
        if (card) { card.remove(); card = null; }
        return;
      }
      if (card) return;
      if (slot) {
        card = build(now.info, now.latest, true);
        slot.append(card);
        return;
      }
      if (!chatCardDue(readSeen(), now.latest, Date.now())) return;
      const host = document.getElementById('codiWorkArea') || document.getElementById('codiChat') || document.body;
      card = build(now.info, now.latest, false);
      host.prepend(card);
      markSeen(now.latest);
    } catch (_) {
      // 확인을 못 해도 화면은 그대로 쓴다.
    } finally { busy = false; }
  }

  // 설치 창에서 돌아오면 판을 다시 본다(「업데이트」를 눌렀으면 카드가 사라진다).
  document.addEventListener('visibilitychange', () => { if (!document.hidden) setTimeout(() => { if (card) checked = 0; void check(); }, 800); });
  void check();
})();
