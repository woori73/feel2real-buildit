// 「내 폰 연결」: 동의 → 열쇠 한 번 발급 → 설치·접근성·배터리 → 연결(코디 앱이면 자동, 아니면 복사) → 상태 확인.
// 코디 앱(설치 지원 빌드)이면 「코디 도우미 설치하고 연결」 버튼 하나로 설치 → 연결 → 접근성 화면까지 이어 간다(codi_phone_setup.js).
(() => {
  const $ = (id) => document.getElementById(id);
  const TOKEN_KEY = 'codiPhoneToken';
  const RESUME_KEY = 'codiPhoneResume';
  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  const params = new URLSearchParams(location.search);
  let token = '';
  let state = null;
  // 한 번에 하나만 돈다. 다른 화면(설치 창·접근성)에 갔다 돌아오면 이어 간다.
  const auto = {available: false, active: false, running: false, paired: false, askedAccess: false, manual: false,
    mayIssue: false, fromChat: params.get('auto') === '1', sourceAsked: false};

  const say = (text) => { $('message').textContent = text || ''; };
  const send = (method, url, body) => fetch(url, {
    method, credentials: 'same-origin', headers: body ? {'Content-Type': 'application/json'} : {},
    body: body ? JSON.stringify(body) : undefined,
  }).then(async (r) => {
    if (!r.ok) throw new Error((await r.json().catch(() => ({}))).message || '잠시 뒤 다시 해 주세요.');
    return r.status === 204 ? null : r.json();
  });

  const takeSessionToken = () => {
    try {
      const saved = sessionStorage.getItem(TOKEN_KEY) || '';
      sessionStorage.removeItem(TOKEN_KEY);
      return saved;
    } catch (_) { return ''; }
  };

  function when(seen) {
    if (!seen) return '';
    const t = new Date(seen);
    return `마지막 확인 ${t.toLocaleString('ko-KR', {month: 'numeric', day: 'numeric', hour: 'numeric', minute: '2-digit'})}`;
  }

  function render() {
    if (!state) return;
    $('phoneOff').hidden = state.available;
    $('stateBox').hidden = !state.connected;
    $('consentBox').hidden = state.connected || !state.available;
    $('steps').hidden = auto.available && !auto.manual ? true : (!state.connected || (state.online && !token));
    $('autoBox').hidden = !auto.available || !state.available || (state.online && !auto.active)
      || (!state.connected && !auto.active);
    $('stateDot').className = 'dot ' + (state.online ? 'on' : 'off');
    $('stateText').textContent = state.online ? '연결됨' : (state.enabled ? '휴대폰 연결을 기다리는 중' : '꺼 둠');
    $('stateNote').textContent = state.online ? '코디에게 말하면 내 휴대폰에서 바로 해요.' : when(state.lastSeen);
    $('enabledSwitch').checked = !!state.enabled;
    $('urlValue').textContent = state.url || '';
    $('tokenValue').textContent = token;
    $('tokenRow').hidden = !token;
    $('tokenGone').hidden = !!token;
    const link = $('installLink');
    link.href = state.installUrl || document.body.dataset.installUrl;
    $('sideloadNote').hidden = document.body.dataset.fromPlay === 'true';
  }

  async function refresh() {
    try {
      state = await send('GET', '/api/codi/phone');
      render();
      if (auto.active && state.online) await runAuto();
      if (state.online && token) { token = ''; render(); }
    } catch (e) { say(e.message); }
  }

  async function issue() {
    const body = await send('POST', '/api/codi/phone/token', {consent: true});
    token = body.token || '';
    state = body;
    render();
  }

  async function prepareNative() {
    const h = helper();
    document.querySelectorAll('.native-only').forEach((el) => { el.hidden = !h; });
    if (!h) return;
    try {
      const info = await h.status();
      auto.info = info;
      auto.available = !!(info.canInstall || info.canConnect);
      $('autoStart').textContent = info.forkInstalled ? '코디 도우미 연결' : '코디 도우미 설치하고 연결';
      if (auto.available) $('start').textContent = info.forkInstalled ? '동의하고 연결' : '동의하고 설치·연결';
      render();
      $('autoConnect').hidden = !info.canConnect;
      $('copyConnect').hidden = !!info.canConnect && !!token;
      $('copyWhy').hidden = !!info.canConnect;
      if (info.installed) $('stepInstall').classList.add('done');
    } catch (_) { /* 복사로 연결 */ }
  }

  $('agree').addEventListener('change', (e) => { $('start').disabled = !e.target.checked; });
  $('start').addEventListener('click', async () => {
    try {
      await issue(); await prepareNative(); say('');
      if (auto.available) startAuto();
    } catch (e) { say(e.message); }
  });
  $('reconnect').addEventListener('click', async () => {
    if (!confirm('새 열쇠를 받으면 지금 연결은 끊기고 휴대폰에서 다시 연결해야 해요. 계속할까요?')) return;
    try {
      await issue(); await prepareNative();
      if (auto.available) startAuto(); else $('steps').hidden = false;
    } catch (e) { say(e.message); }
  });
  $('disconnect').addEventListener('click', async () => {
    if (!confirm('휴대폰 연결을 끊을까요? 코디가 더는 휴대폰을 쓰지 않아요.')) return;
    try { await send('DELETE', '/api/codi/phone'); token = ''; await refresh(); say('연결을 끊었어요.'); } catch (e) { say(e.message); }
  });
  $('enabledSwitch').addEventListener('change', async (e) => {
    try { await send('PUT', '/api/codi/phone/enabled', {enabled: e.target.checked}); await refresh(); } catch (err) { say(err.message); }
  });
  document.querySelectorAll('[data-copy]').forEach((button) => button.addEventListener('click', async () => {
    try { await navigator.clipboard.writeText($(button.dataset.copy).textContent); button.textContent = '복사됨'; }
    catch (_) { say('길게 눌러 직접 복사해 주세요.'); }
  }));
  $('installLink').addEventListener('click', (e) => {
    const h = helper();
    if (!h) return;
    e.preventDefault();
    h.openInstall({url: $('installLink').href}).catch(() => window.open($('installLink').href, '_blank', 'noopener'));
  });
  $('openAccess').addEventListener('click', () => helper()?.openAccessibility());
  $('openAppInfo').addEventListener('click', () => helper()?.openAppInfo());
  $('openBattery').addEventListener('click', () => helper()?.openBattery());
  $('connectNative').addEventListener('click', async () => {
    const h = helper();
    if (!h || !token) { say('「다시 연결하기」로 새 열쇠를 받은 뒤 눌러 주세요.'); return; }
    try {
      const done = await h.connect({url: state.url, token});
      if (done.connected) { say('연결했어요. 잠시 뒤 「연결됨」이 떠요.'); setTimeout(refresh, 3000); }
      else { $('copyConnect').hidden = false; $('copyWhy').hidden = false; say('자동 연결이 안 돼 복사로 연결해 주세요.'); }
    } catch (_) {
      $('copyConnect').hidden = false; $('copyWhy').hidden = false;
      say('자동 연결이 안 돼 복사로 연결해 주세요.');
    }
  });

  // ---- 「코디 도우미 설치하고 연결」: 다음 한 단계씩 ----
  const Setup = window.CodiPhoneSetup;
  function showAuto(step) {
    $('autoText').textContent = Setup.SAY[step] || '';
    $('restrictedBox').hidden = step !== 'restricted';
    $('autoStart').hidden = step === 'done';
  }
  function finishAuto() {
    auto.active = false;
    showAuto('done');
    let resume = '';
    try { resume = sessionStorage.getItem(RESUME_KEY) || ''; } catch (_) { /* 없음 */ }
    const back = Setup.returnUrl(resume, auto.fromChat);
    say(back ? '연결됐어요. 하던 일로 돌아갈게요.' : '연결됐어요. 이제 코디에게 말만 하면 돼요.');
    render();
    if (back) setTimeout(() => { location.href = back; }, 1200);
  }
  async function runAuto() {
    const h = helper();
    if (!h || !Setup || auto.running || !auto.active) return;
    auto.running = true;
    try {
      for (let guard = 0; guard < 6 && auto.active; guard++) {
        const info = await h.status();
        const step = Setup.nextStep(info, {online: !!state?.online, paired: auto.paired, hasToken: !!token,
          mayIssue: auto.mayIssue, askedAccess: auto.askedAccess});
        showAuto(step);
        if (step === 'done') { finishAuto(); return; }
        if (step === 'allowSource') {
          if (auto.sourceAsked) { say('「이 출처 허용」을 켜야 설치할 수 있어요. 버튼을 다시 눌러 주세요.'); auto.active = false; return; }
          auto.sourceAsked = true;
          await h.openUnknownSources();
          continue;
        }
        if (step === 'install') {
          const done = await h.install({url: state.installUrl || document.body.dataset.installUrl});
          if (!done.installed) { say('설치를 마치지 못했어요. 버튼을 다시 눌러 주세요.'); auto.active = false; return; }
          continue;
        }
        if (step === 'issue') { await issue(); continue; }
        if (step === 'connect') {
          const done = await h.connect({url: state.url, token});
          if (!done.connected) { useManual('자동 연결이 안 돼 아래 순서로 연결해 주세요.'); return; }
          auto.paired = true;
          continue;
        }
        if (step === 'accessibility') { auto.askedAccess = true; await h.openAccessibility(); return; }
        if (step === 'manual') {
          if (!info.forkInstalled) h.openInstall({url: $('installLink').href}).catch(() => {});
          useManual('');
          return;
        }
        return; // restricted · waitOnline: 돌아오거나 5초 확인 때 다시 본다
      }
    } catch (e) {
      say(e.message === 'needs_source_permission' ? Setup.SAY.allowSource : (e.message || '잠시 뒤 다시 해 주세요.'));
      auto.active = false;
    } finally { auto.running = false; }
  }
  function useManual(message) {
    auto.active = false; auto.manual = true;
    $('copyConnect').hidden = false; $('copyWhy').hidden = false;
    say(message); render();
  }
  function startAuto() {
    auto.active = true; auto.mayIssue = true; auto.manual = false; auto.sourceAsked = false;
    render();
    void runAuto();
  }
  $('autoStart').addEventListener('click', startAuto);
  $('showManual').addEventListener('click', () => useManual(''));
  $('restrictedInfo').addEventListener('click', () => helper()?.openAppInfo());
  $('restrictedAccess').addEventListener('click', () => { auto.active = true; void helper()?.openAccessibility(); });
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden && auto.active) setTimeout(() => refresh().then(runAuto), 600);
  });

  token = takeSessionToken();
  refresh().then(prepareNative).then(() => {
    // 대화의 카드에서 눌러 왔으면(?auto=1) 바로 이어 간다(카드를 누른 것이 시작이다).
    if (!auto.fromChat || !state?.available || !(state.connected || token)) return;
    if (auto.available) startAuto();
    else if (auto.info && !auto.info.installed) helper()?.openInstall({url: $('installLink').href}).catch(() => {});
  });
  setInterval(() => { if (!document.hidden) refresh(); }, 5000);
})();
