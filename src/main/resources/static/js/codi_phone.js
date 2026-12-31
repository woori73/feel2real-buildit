// 「내 폰 연결」: 동의 → 열쇠 한 번 발급 → 설치·접근성·배터리 → 연결(코디 앱이면 자동, 아니면 복사) → 상태 확인.
// 코디 앱(설치 지원 빌드)이면 「코디 도우미 설치하고 연결」 버튼 하나로 설치 → 연결 → 접근성 화면까지 이어 간다(codi_phone_setup.js).
(() => {
  const $ = (id) => document.getElementById(id);
  const TOKEN_KEY = 'codiPhoneToken';
  const RESUME_KEY = 'codiPhoneResume';
  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  const Setup = window.CodiPhoneSetup;
  const params = new URLSearchParams(location.search);
  let token = '';
  let state = null;
  // 한 번에 하나만 돈다. 다른 화면(설치 창·접근성)에 갔다 돌아오면 이어 간다.
  const auto = {available: false, active: false, running: false, paired: false, askedAccess: false, manual: false,
    mayIssue: false, fromChat: params.get('auto') === '1', sourceAsked: false, handoffFailed: false, waitSince: 0};

  // 안내는 맨 아래 한 줄과 함께, 누른 버튼 바로 밑에도 보인다(아래쪽 버튼을 눌렀는데 「아무 일도 없는」 것처럼 보이지 않게).
  const say = (text, near) => {
    $('message').textContent = text || '';
    if (!near || !near.insertAdjacentElement) return;
    let note = near.nextElementSibling;
    if (!note || !note.classList.contains('near-message')) {
      note = document.createElement('p');
      note.className = 'note near-message';
      note.setAttribute('role', 'status');
      near.insertAdjacentElement('afterend', note);
    }
    note.textContent = text || '';
  };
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
    $('consentBox').hidden = state.connected || !state.available || document.body.dataset.handsMissing === 'true';
    $('steps').hidden = auto.available && !auto.manual ? true : (!state.connected || (state.online && !token));
    $('autoBox').hidden = !auto.available || !state.available || (state.online && !auto.active)
      || (!state.connected && !auto.active);
    // 연결(🟢)과 화면 조작 권한(접근성)은 따로다: 연결돼 있어도 권한이 꺼지면 휴대폰 일은 모두 막힌다.
    const a11yBlocked = !!state.online && (state.accessibility === 'off' || state.accessibility === 'not_running');
    $('a11yLine').hidden = !a11yBlocked;
    $('a11yText').textContent = state.accessibility === 'not_running' ? '화면 조작 권한이 멈춰 있음' : '화면 조작 권한 꺼짐';
    const appName = auto.info?.builtin ? '코디' : '코디 도우미';
    $('a11yHow').textContent = state.accessibility === 'not_running'
      ? `접근성 화면이 열리면 「설치된 앱 → ${appName}」를 한 번 껐다가 다시 「사용 중」으로 켜고 돌아와 주세요.`
      : `접근성 화면이 열리면 「설치된 앱 → ${appName}」를 「사용 중」으로 켜고 돌아와 주세요.`;
    $('stateDot').className = 'dot ' + (a11yBlocked ? 'warn' : state.online ? 'on' : 'off');
    $('stateText').textContent = state.online ? '연결됨'
      : (!state.enabled ? '꺼 둠' : (state.reconnecting || auto.waitSince ? '다시 연결 중' : '휴대폰 연결을 기다리는 중'));
    $('stateNote').textContent = state.online ? Setup.onlineNote(state.accessibility) : when(state.lastSeen);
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
      if (state.online) auto.waitSince = 0;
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
      $('autoStart').textContent = info.builtin ? '내 폰 연결하기' : info.forkInstalled ? '코디 도우미 연결' : '코디 도우미 설치하고 연결';
      if (auto.available) $('start').textContent = info.builtin || info.forkInstalled ? '동의하고 연결' : '동의하고 설치·연결';
      render();
      $('autoConnect').hidden = !info.canConnect;
      $('copyConnect').hidden = Setup.copyHidden(info.canConnect, !!token, auto.handoffFailed);
      $('copyWhy').hidden = !!info.canConnect;
      if (info.installed) $('stepInstall').classList.add('done');
    } catch (_) { /* 복사로 연결 */ }
  }

  $('agree').addEventListener('change', (e) => { $('start').disabled = !e.target.checked; });
  $('start').addEventListener('click', async () => {
    try {
      await issue(); await prepareNative(); say('', $('start'));
      if (auto.available) startAuto();
    } catch (e) { say(e.message, $('start')); }
  });
  $('reconnect').addEventListener('click', async () => {
    if (!confirm('새 열쇠를 받으면 지금 연결은 끊기고 휴대폰에서 다시 연결해야 해요. 계속할까요?')) return;
    try {
      auto.handoffFailed = false;
      await issue(); await prepareNative();
      if (auto.available) startAuto(); else $('steps').hidden = false;
    } catch (e) { say(e.message, $('reconnect').parentElement); }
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
  const nativeButton = (id, method) => $(id).addEventListener('click', () => {
    const h = helper();
    if (!h) return;
    h[method]().then(() => say('', $(id).parentElement)).catch((e) => say(e.message, $(id).parentElement));
  });
  nativeButton('openAccess', 'openAccessibility');
  $('a11yOn').addEventListener('click', () => {
    const h = helper();
    if (!h) { say('휴대폰 설정 → 접근성 → 설치된 앱 → 코디 도우미를 「사용 중」으로 켜 주세요.', $('a11yOn')); return; }
    h.openAccessibility().then(() => say('', $('a11yOn'))).catch((e) => say(e.message, $('a11yOn')));
  });
  // 접근성 화면에서 돌아오면 바로 다시 본다(5초 확인을 기다리지 않게).
  document.addEventListener('visibilitychange', () => { if (!document.hidden && !auto.active) setTimeout(refresh, 600); });
  nativeButton('openAppInfo', 'openAppInfo');
  nativeButton('openBattery', 'openBattery');
  nativeButton('openNotice', 'openNoticeAccess');

  // 넘기지 못했으면 이유와 함께 주소·열쇠 복사 줄을 앱 안에서도 보인다.
  function showCopy() {
    auto.handoffFailed = true;
    $('copyConnect').hidden = false; $('copyWhy').hidden = false;
  }
  function showHandoff(result, error, near) {
    const out = Setup.handoffOutcome(result, error);
    if (out.showCopy) showCopy();
    say(out.message, near);
    if (out.connected) {
      setTimeout(refresh, 3000);
      // 넘겼는데도 접속이 없으면(도우미에 원본 주소가 그대로) 복사로 넣게 한다.
      setTimeout(() => { if (!state?.online) { showCopy(); say(Setup.NOT_ARRIVED, near); } }, 20000);
    }
    return out;
  }
  // 「코디 도우미와 연결」: 열쇠가 없으면 거절하지 않고 새로 받아 한 번에 넘긴다(다시 연결하기와 같은 발급).
  $('connectNative').addEventListener('click', async () => {
    const button = $('connectNative');
    const h = helper();
    if (!h) { say('코디 앱에서 눌러 주세요.', button); return; }
    if (!token && state?.online && !confirm('새 열쇠를 받으면 지금 연결은 끊기고 다시 연결해요. 계속할까요?')) return;
    button.disabled = true;
    let result = null;
    let error = null;
    try {
      for (const step of Setup.connectSteps(!!token)) {
        if (step === 'issue') { say(Setup.SAY.issue, button); await issue(); }
        else result = await h.connect({url: state.url, token});
      }
    } catch (e) { error = e; } finally { button.disabled = false; }
    showHandoff(result, error, button);
  });

  // ---- 「코디 도우미 설치하고 연결」: 다음 한 단계씩 ----
  function showAuto(step) {
    $('autoText').textContent = Setup.say(step, !!auto.info?.builtin);
    // 길잡이(새 코디 앱): 잠금 풀기 또는 다시 켜기를 단추 하나로. 코디가 화면을 열고 누를 곳을 띄운다.
    const guide = !!auto.info?.guide;
    const showBox = step === 'restricted' || (guide && step === 'accessibility' && auto.askedAccess);
    $('restrictedBox').hidden = !showBox;
    if (guide && showBox) {
      $('restrictedInfo').textContent = Setup.GUIDE_BUTTON[step];
      $('restrictedInfo').dataset.step = step;
      $('restrictedAccess').hidden = true;
    }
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
        auto.info = info;
        const step = Setup.nextStep(info, {online: !!state?.online, paired: auto.paired, hasToken: !!token,
          mayIssue: auto.mayIssue, askedAccess: auto.askedAccess, issued: !!state?.connected, graceOver: graceOver()});
        showAuto(step);
        if (step === 'done') { finishAuto(); return; }
        if (step === 'reconnecting') { waitForReconnect(); return; }
        if (step === 'allowSource') {
          if (auto.sourceAsked) { say('「이 출처 허용」을 켜야 설치할 수 있어요. 버튼을 다시 눌러 주세요.', $('autoStart')); auto.active = false; return; }
          auto.sourceAsked = true;
          await h.openUnknownSources();
          continue;
        }
        if (step === 'install') {
          const done = await h.install({url: state.installUrl || document.body.dataset.installUrl});
          if (!done.installed) { say(done.reason || '설치를 마치지 못했어요. 버튼을 다시 눌러 주세요.', $('autoStart')); auto.active = false; return; }
          continue;
        }
        if (step === 'issue') { await issue(); continue; }
        if (step === 'connect') {
          const done = await h.connect({url: state.url, token});
          if (!done.connected) { useManual(Setup.handoffOutcome(done).message); return; }
          auto.paired = true;
          continue;
        }
        if (step === 'accessibility') {
          if (auto.askedAccess && info.guide) return; // 돌아왔는데 아직 꺼짐: 단추로 다시 안내(같은 화면을 저절로 거듭 열지 않음)
          auto.askedAccess = true;
          if (info.guide) await h.guide({step: 'accessibility'}); else await h.openAccessibility();
          return;
        }
        if (step === 'manual') {
          if (!info.forkInstalled) h.openInstall({url: $('installLink').href}).catch(() => {});
          useManual('');
          return;
        }
        return; // restricted · waitOnline: 돌아오거나 5초 확인 때 다시 본다
      }
    } catch (e) {
      say(e.message === 'needs_source_permission' ? Setup.SAY.allowSource : (e.message || '잠시 뒤 다시 해 주세요.'), $('autoStart'));
      auto.active = false;
    } finally { auto.running = false; }
  }
  // 열쇠가 이미 있으면(다른 앱에 갔다 돌아옴·배포 직후) 새 열쇠를 바로 만들지 않는다: 도우미가 쥔 열쇠로 스스로 다시 붙기를 먼저 기다린다.
  // 그사이 붙으면 5초 확인(refresh)이 끝내고, 끝내 안 붙으면 그때만 새 열쇠로 다시 잇는다.
  function graceOver() {
    return auto.waitSince > 0 && Date.now() - auto.waitSince >= Setup.RECONNECT_GRACE_MS;
  }
  function waitForReconnect() {
    if (auto.waitSince) return;
    auto.waitSince = Date.now();
    render();
    setTimeout(() => refresh().then(runAuto), Setup.RECONNECT_GRACE_MS + 500);
  }
  function useManual(message) {
    auto.active = false; auto.manual = true;
    showCopy();
    say(message, message ? $('copyWhy') : null); render();
  }
  function startAuto() {
    auto.active = true; auto.mayIssue = true; auto.manual = false; auto.sourceAsked = false;
    render();
    void runAuto();
  }
  $('autoStart').addEventListener('click', startAuto);
  $('showManual').addEventListener('click', () => useManual(''));
  $('restrictedInfo').addEventListener('click', () => {
    const h = helper();
    const step = $('restrictedInfo').dataset.step;
    auto.active = true;
    if (h?.guide && step) { auto.askedAccess = true; void h.guide({step}).catch((e) => say(e.message, $('restrictedInfo'))); }
    else void h?.openAppInfo();
  });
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
