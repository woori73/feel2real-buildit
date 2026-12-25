// 카페 감사회원의 코디 손: 처음에는 꺼져 있고, 회원이 앱을 고르고 「허용」을 눌러야 켜진다(원장 승인 2026-12-22).
// 켜는 단추 이름 「허용」은 바꾸지 않는다. AI 비서가 대신 누를 수 없는 이름이다.
(() => {
  /** 화면에 보일 상태. view = GET /api/codi/phone/member 응답, inApp = 코디 앱 안에서 열었는가. */
  function memberState(view, inApp) {
    return {
      text: view.enabled ? '켜져 있어요' : '꺼져 있어요',
      install: !inApp && !view.phoneReady,
      connect: inApp && !view.phoneReady,
      canAllow: view.apps.length > 0,
      off: !!view.enabled,
    };
  }
  if (typeof module !== 'undefined') { module.exports = { memberState }; return; }

  const $ = (id) => document.getElementById(id);
  const URL_ = '/api/codi/phone/member';
  const inApp = () => !!window.Capacitor?.isPluginAvailable?.('CodiHelper');
  let ready = null;
  let choosing = false;

  async function call(method, body) {
    const res = await fetch(URL_, { method, credentials: 'same-origin', cache: 'no-store',
      headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined });
    if (!res.ok) throw new Error((await res.json().catch(() => ({}))).message || '잠시 뒤 다시 해 주세요.');
    return res.status === 204 ? null : res.json();
  }

  async function load() {
    const view = await call('GET');
    if (!view.open) return false;
    ready = view.phoneReady;
    choosing = false;
    const now = memberState(view, inApp());
    $('memberPhone').hidden = false;
    $('askFact').hidden = true; // 회원 길은 승인 카드가 아니라 휴대폰에서 직접 누른다(위 안내)
    $('memberState').textContent = now.text;
    $('memberInstall').hidden = !now.install;
    // 코디 손이 없는 앱·브라우저에서는 연결 순서를 보여 주지 않는다(받기만).
    document.body.dataset.handsMissing = now.install ? 'true' : '';
    if (now.install) $('consentBox').hidden = true;
    $('memberConnect').hidden = !now.connect;
    $('memberApps').hidden = !now.canAllow;
    $('memberAllow').disabled = !now.canAllow;
    $('memberOff').hidden = !now.off;
    $('memberApps').querySelectorAll('label').forEach((row) => row.remove());
    for (const app of view.apps) {
      const row = document.createElement('label');
      const box = document.createElement('input');
      box.type = 'checkbox'; box.value = app.packageName; box.checked = app.picked;
      row.append(box, app.label);
      $('memberApps').append(row);
    }
    return true;
  }

  const run = (work, done) => async () => {
    try { await work(); await load(); $('memberMessage').textContent = done; }
    catch (e) { $('memberMessage').textContent = e.message; }
  };
  const picked = () => [...$('memberApps').querySelectorAll('input:checked')].map((box) => box.value);
  $('memberAllow').addEventListener('click', run(() => call('PUT', { packages: picked() }), '켰어요. 고른 앱에서만 움직여요.'));
  $('memberApps').addEventListener('change', () => { choosing = true; });
  $('memberOff').addEventListener('click', run(() => call('DELETE'), '껐어요. AI 비서가 휴대폰을 쓸 수 없어요.'));
  load().then((open) => {
    // 휴대폰을 막 연결했으면 앱 목록을 다시 받는다. 고르는 중에는 바꾸지 않는다.
    if (open) setInterval(() => { if (!ready && !choosing && !document.hidden) load().catch(() => {}); }, 6000);
  }).catch(() => {});
})();
