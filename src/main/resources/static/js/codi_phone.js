// 「내 폰 연결」: 동의 → 열쇠 한 번 발급 → 설치·접근성·배터리 → 연결(코디 앱이면 자동, 아니면 복사) → 상태 확인.
(() => {
  const $ = (id) => document.getElementById(id);
  const TOKEN_KEY = 'codiPhoneToken';
  const helper = () => (window.Capacitor?.isPluginAvailable?.('CodiHelper') ? window.Capacitor.Plugins.CodiHelper : null);
  let token = '';
  let state = null;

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
    $('steps').hidden = !state.connected || (state.online && !token);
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
      $('autoConnect').hidden = !info.canConnect;
      $('copyConnect').hidden = !!info.canConnect && !!token;
      $('copyWhy').hidden = !!info.canConnect;
      if (info.installed) $('stepInstall').classList.add('done');
    } catch (_) { /* 복사로 연결 */ }
  }

  $('agree').addEventListener('change', (e) => { $('start').disabled = !e.target.checked; });
  $('start').addEventListener('click', async () => {
    try { await issue(); await prepareNative(); say(''); } catch (e) { say(e.message); }
  });
  $('reconnect').addEventListener('click', async () => {
    if (!confirm('새 열쇠를 받으면 지금 연결은 끊기고 휴대폰에서 다시 연결해야 해요. 계속할까요?')) return;
    try { await issue(); await prepareNative(); $('steps').hidden = false; } catch (e) { say(e.message); }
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

  token = takeSessionToken();
  refresh().then(prepareNative);
  setInterval(() => { if (!document.hidden) refresh(); }, 5000);
})();
