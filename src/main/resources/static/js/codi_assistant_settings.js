// ☰ 메뉴 「비서 추가」: 휴대폰에 설치된 AI 비서만 코디 시트(지난 대화 모양)로 보여 주고, 누르면 바로 등록한다.
// 예전 앱(assistantChoices 없음)은 기기 고르기 창을 쓴다. 어떤 결과든 버튼 이름은 쉬운 말로 돌아온다(원문 오류는 보이지 않음).
(() => {
  const LABEL = '비서 추가';
  const FAILED = '등록하지 못했어요. 다시 해 볼까요?';
  // 기기 결과 → 버튼 이름. settled=true 면 바로 원래 이름, 아니면 잠시 보여 준 뒤 원래 이름으로.
  const outcome = (result, error) => {
    if (error || result?.failed) return {label: FAILED, settled: false};
    if (result?.full) return {label: '비서는 5개까지 등록할 수 있어요', settled: false};
    if (result?.slot) return {label: (result.name || '비서 ' + result.slot) + ' 등록됨', settled: false};
    return {label: LABEL, settled: true};
  };
  // 시트 줄: 패키지·이름이 있는 것만. 아이콘은 기기가 만든 PNG(data URL)만 쓴다.
  const rows = result => (Array.isArray(result?.list) ? result.list : [])
    .filter(r => r && typeof r.pkg === 'string' && r.pkg && typeof r.name === 'string' && r.name)
    .map(r => ({pkg: r.pkg, name: r.name, role: typeof r.role === 'string' ? r.role : '',
      icon: typeof r.icon === 'string' && r.icon.startsWith('data:image/png;base64,') ? r.icon : null}));
  const hasSheet = cap => !!cap?.PluginHeaders?.find?.(p => p?.name === 'CodiShare')?.methods?.some(m => m?.name === 'assistantChoices');

  if (typeof module !== 'undefined' && module.exports) module.exports = {outcome, rows, hasSheet};
  if (typeof document === 'undefined') return;

  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin?.registerAssistant) return;
  button.hidden = false;
  let timer = null;

  function show(result, error) {
    const o = outcome(result, error);
    clearTimeout(timer);
    button.textContent = o.label;
    if (!o.settled) timer = setTimeout(() => { button.textContent = LABEL; }, 4000);
  }

  async function register(args) {
    button.disabled = true;
    try { show(await plugin.registerAssistant(args)); } catch (error) { show(null, error); } finally { button.disabled = false; }
  }

  function sheet() {
    let dialog = document.getElementById('codiAssistantPick');
    if (dialog) return dialog;
    dialog = document.createElement('dialog');
    dialog.id = 'codiAssistantPick';
    dialog.setAttribute('aria-labelledby', 'codiAssistantPickTitle');
    dialog.innerHTML = '<div class="codi-drawer-head"><strong id="codiAssistantPickTitle">AI 비서 고르기</strong>'
      + '<button type="button" class="codi-round" data-close aria-label="비서 고르기 닫기">'
      + '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m6 6 12 12M18 6 6 18"/></svg></button></div>'
      + '<p class="codi-history-note">이 휴대폰에 설치된 AI 비서예요.</p>'
      + '<ul class="codi-history-list codi-assistant-list" aria-label="설치된 AI 비서"></ul>';
    dialog.querySelector('[data-close]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
    document.body.append(dialog);
    return dialog;
  }

  async function pick() {
    let list = [];
    try { list = rows(await plugin.assistantChoices()); } catch (_) { list = []; }
    // 설치된 비서가 없으면 기기 창(설치하기 링크가 있는 목록)을 연다.
    if (!list.length) { await register(); return; }
    const dialog = sheet(), ul = dialog.querySelector('ul');
    ul.replaceChildren(...list.map(row => {
      const li = document.createElement('li');
      const choose = document.createElement('button');
      choose.type = 'button';
      choose.className = 'codi-assistant-row';
      if (row.icon) { const img = document.createElement('img'); img.src = row.icon; img.alt = ''; img.width = 40; img.height = 40; choose.append(img); }
      const text = document.createElement('span');
      const name = document.createElement('b'); name.textContent = row.name;
      const role = document.createElement('small'); role.textContent = row.role;
      text.append(name, role);
      choose.append(text);
      choose.addEventListener('click', () => { dialog.close(); register({pkg: row.pkg}); });
      li.append(choose);
      return li;
    }));
    document.getElementById('codiDrawer')?.open && document.getElementById('codiDrawer').close();
    dialog.showModal();
  }

  button.onclick = () => (hasSheet(window.Capacitor) ? pick() : register());
})();
