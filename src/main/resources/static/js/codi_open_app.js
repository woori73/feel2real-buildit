// 말로 앱 찾아 켜기. 「배달앱 켜 줘」「카카오맵 열어 줘」처럼 말하면(또는 [앱 열기]에 이름을 적으면) 코디 앱(CodiIntents 플러그인)이
// 이 휴대폰의 실행 앱 이름과 기기 안에서 맞춰 연다. 설치된 앱 목록은 서버로 보내지 않는다: 서버·모델에는 말한 이름만 가고,
// 이 페이지에는 후보 몇 개의 이름과 기기 안 열쇠만 돌아온다(어디에도 보내지 않음).
(() => {
  const UNSUPPORTED = '앱 열기는 휴대폰 코디 앱(새 버전)에서 쓸 수 있어요.';

  // 기기 결과 → 화면에 보일 한 줄과 후보 버튼. 열었으면 「○○ 열었습니다.」.
  function describe(result, name) {
    if (!result || result.unsupported) return { text: UNSUPPORTED, candidates: [] };
    if (result.store === true) return { text: 'Play 스토어를 열었어요. 설치는 스토어에서 직접 눌러 주세요.', candidates: [] };
    if (result.store === false) return { text: result.message || 'Play 스토어를 열지 못했어요.', candidates: [] };
    if (result.opened) return { text: (result.label || name || '앱') + ' 열었습니다.', candidates: [] };
    const candidates = Array.isArray(result.candidates)
      ? result.candidates.filter(c => c && typeof c.label === 'string' && typeof c.key === 'string').slice(0, 6) : [];
    if (candidates.length) return { text: '어느 앱을 열까요?', candidates };
    // 없는 앱: 자동으로 설치하지 않고 [설치하기] 버튼만 보인다(누르면 Play 스토어).
    return { text: result.message || '「' + (name || '') + '」 앱을 이 휴대폰에서 찾지 못했어요.', candidates: [],
      ...(result.install === true ? { install: true } : {}) };
  }

  // 이 기기의 코디 앱이 앱 열기를 아는가. 예전 APK 는 CodiIntents 는 있어도 openApp 이 없다.
  function supported(capacitor) {
    if (!capacitor?.isNativePlatform?.() || !capacitor.isPluginAvailable?.('CodiIntents')) return false;
    const headers = capacitor.PluginHeaders;
    if (Array.isArray(headers)) {
      const plugin = headers.find(h => h?.name === 'CodiIntents');
      return !!plugin?.methods?.some(m => m?.name === 'openApp');
    }
    return typeof capacitor.Plugins?.CodiIntents?.openApp === 'function';
  }

  async function call(method, args) {
    const capacitor = globalThis.Capacitor;
    if (!supported(capacitor)) return { unsupported: true };
    try {
      return await capacitor.Plugins.CodiIntents[method](args);
    } catch (error) {
      if (error?.code === 'UNIMPLEMENTED' || /not implemented/i.test(error?.message || '')) return { unsupported: true };
      return { opened: false, message: error?.message || '앱을 열지 못했어요.' };
    }
  }
  const openApp = name => call('openApp', { name: String(name || '').trim().slice(0, 40) });
  const launchApp = key => call('launchApp', { key });
  const installApp = name => call('installApp', { name: String(name || '').trim().slice(0, 40) });

  if (typeof module !== 'undefined' && module.exports) module.exports = { describe, supported, UNSUPPORTED };
  if (typeof document === 'undefined') return;

  // 결과 한 줄과 후보 버튼을 그린다. 후보를 누르면 그 앱을 연다.
  function show(container, result, name) {
    container.querySelector('.codi-open-app-result')?.remove();
    const box = document.createElement('div');
    box.className = 'codi-open-app-result';
    const view = describe(result, name);
    const line = document.createElement('p');
    line.setAttribute('role', 'status');
    line.textContent = view.text;
    box.append(line);
    if (view.candidates.length) {
      const list = document.createElement('div');
      list.className = 'codi-open-app-choices';
      list.setAttribute('aria-label', '열 앱 고르기');
      for (const candidate of view.candidates) {
        const button = document.createElement('button');
        button.type = 'button';
        button.textContent = candidate.label;
        button.addEventListener('click', async () => {
          button.disabled = true;
          show(container, await launchApp(candidate.key), candidate.label);
        });
        list.append(button);
      }
      box.append(list);
    }
    if (view.install) {
      const install = document.createElement('button');
      install.type = 'button';
      install.className = 'codi-open-app-install';
      install.textContent = '설치하기';
      install.addEventListener('click', async () => {
        install.disabled = true;
        show(container, await installApp(name), name);
      });
      box.append(install);
    }
    container.append(box);
    return view;
  }

  // 대화 카드(PHONE_ACTION, app=APP): 방금 받은 답이면 바로 연다(되돌릴 수 있는 일이라 승인 없음).
  window.codiOpenAppCard = (box, name, fresh) => {
    if (fresh) {
      const waiting = document.createElement('p');
      waiting.className = 'codi-open-app-result';
      waiting.textContent = '휴대폰에서 앱을 찾는 중…';
      box.append(waiting);
      void openApp(name).then(result => show(box, result, name));
      return;
    }
    const again = document.createElement('button');
    again.type = 'button';
    again.className = 'codi-phone-run';
    again.textContent = '다시 열기';
    again.addEventListener('click', async () => { again.disabled = true; show(box, await openApp(name), name); });
    box.append(again);
  };

  // 화면의 [앱 열기]: 이름을 적거나(키보드 마이크도 됨) 대화창에서 「○○ 켜 줘」라고 말한다. 서버를 거치지 않고 기기에서 바로 찾는다.
  function wire() {
    const dialog = document.getElementById('codiOpenAppDialog');
    const form = document.getElementById('codiOpenAppForm');
    const field = document.getElementById('codiOpenAppName');
    const area = document.getElementById('codiOpenAppArea');
    if (!dialog || !form || !field || !area) return;
    const open = () => {
      document.getElementById('codiDrawer')?.close?.();
      area.replaceChildren();
      if (!supported(globalThis.Capacitor)) show(area, { unsupported: true });
      dialog.showModal?.();
      field.focus();
    };
    for (const id of ['codiOpenAppButton', 'codiMenuOpenApp']) document.getElementById(id)?.addEventListener('click', open);
    document.getElementById('codiOpenAppClose')?.addEventListener('click', () => dialog.close());
    form.addEventListener('submit', async event => {
      event.preventDefault();
      const name = field.value.trim();
      if (!name) { field.focus(); return; }
      const submit = form.querySelector('button[type="submit"]');
      if (submit) submit.disabled = true;
      try {
        const result = await openApp(name);
        show(area, result, name);
        if (result?.opened) field.value = '';
      } finally { if (submit) submit.disabled = false; }
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', wire);
  else wire();
})();
