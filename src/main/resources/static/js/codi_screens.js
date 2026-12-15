// 코디 화면 열기: 메뉴에 기능을 나열하지 않고, 코디에게 말하면(「비서방 열어줘」) 답 아래 「열기」 카드 하나로 연다.
// 서버 CodiScreens와 같은 키 목록만 연다(모르는 키는 무시). 앱 안 창은 그 자리에서 열고, 다른 화면은 그 주소로 이동한다.
// 설정 시트(#codiSettings)와 답변 AI 고르기(자동·Claude·ChatGPT)도 여기서 다룬다.
(function (root) {
  'use strict';
  // open: 누를 단추 id(앱 안 창) · href: 이동할 화면 · academy: 학원 업무 공간에서만
  const SCREENS = Object.freeze({
    room: { label: '비서방 열기', open: 'codiRoomOpen' },
    gather: { label: '준비하기', open: 'codiGatherOpen' },
    history: { label: '지난 대화 보기', open: 'codiHistoryOpen' },
    assistants: { label: '비서 설정 열기', open: 'codiRegisterAssistant', fallback: 'settings' },
    settings: { label: '설정 열기', sheet: true },
    voice: { label: '목소리 바꾸기', sheet: true },
    morning: { label: '아침 알림 설정', open: 'codiMorningOpen', fallback: 'settings' },
    memories: { label: '코디 기억 보기', href: '/codi/memories' },
    newChat: { label: '새 대화 시작', open: 'codiNewChat' },
    vault: { label: '코디 금고 열기', href: '/codi/settings', academy: true },
    contacts: { label: '연락처 열기', href: '/codi/contacts', academy: true },
    inbox: { label: '다른 AI가 보낸 자료 보기', href: '/codi/inbox', academy: true },
    connect: { label: '내 AI 연결하기', href: '/codi/inbox/connect', academy: true },
    setup: { label: '학원 설정 열기', href: '/codi/setup', academy: true },
    explore: { label: '맡길 수 있는 일 보기', open: 'codiExploreOpen', academy: true },
    meeting: { label: '회의 기록 시작', open: 'meetingOpen', academy: true }
  });
  const BRAINS = Object.freeze(['auto', 'claude', 'chatgpt']);

  /** 키로 열 화면. 모르는 키·개인 비서에서 학원 전용 화면이면 null. */
  function target(key, personal) {
    if (typeof key !== 'string' || !Object.prototype.hasOwnProperty.call(SCREENS, key)) return null;
    const screen = SCREENS[key];
    return screen.academy && personal ? null : { key, ...screen };
  }

  /** 서버 화면 카드(type=SCREEN)의 키. 카드 모양이 다르면 null. */
  function cardKey(card) {
    if (!card || card.type !== 'SCREEN' || !Array.isArray(card.choices)) return null;
    const id = card.choices[0]?.id;
    return typeof id === 'string' ? id : null;
  }

  /** 답변 AI 저장값 → 버튼 하나만 눌린 상태. 모르는 값은 자동. */
  function brainChoice(value) {
    return BRAINS.includes(value) ? value : 'auto';
  }

  function tappedOutside(rect, x, y) {
    return !!rect && (x < rect.left || x > rect.right || y < rect.top || y > rect.bottom);
  }
  /** 다른 계정으로 로그인: 묻고 → 로그아웃 → 코디 주소로 가면 서버가 로그인 화면으로 보내고, 로그인 뒤 코디로 돌아온다. */
  async function switchAccount(ask, logout, go) {
    if (!ask('로그아웃하고 다른 계정으로 로그인할까요? 대화 기록은 계정에 그대로 남아요.')) return false;
    try { await logout(); } catch (_) { /* 쿠키를 못 지워도 로그인 화면에서 다시 고를 수 있다 */ }
    go('/codi');
    return true;
  }
  const api = { SCREENS, target, cardKey, brainChoice, tappedOutside, switchAccount };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || typeof document === 'undefined') return;

  const $ = id => document.getElementById(id);
  const personal = () => $('codiChat')?.dataset.personal === 'true';
  const settings = $('codiSettings'), drawer = $('codiDrawer');

  function syncBrain() {
    const select = $('codiBrain');
    const value = brainChoice(select?.value);
    for (const button of document.querySelectorAll('.codi-segment [data-brain]')) {
      button.setAttribute('aria-checked', String(button.dataset.brain === value));
      button.disabled = Boolean(select?.disabled);
    }
  }
  function openSettings() {
    if (drawer?.open) drawer.close();
    if (!settings) return;
    syncBrain();
    if (!settings.open) settings.showModal();
  }
  // 답변 AI: 숨긴 선택 상자(#codiBrain, codi_work_agent.js가 읽고 저장)를 같이 바꾼다.
  for (const button of document.querySelectorAll('.codi-segment [data-brain]')) {
    button.addEventListener('click', () => {
      const select = $('codiBrain');
      if (!select || select.disabled) return;
      select.value = button.dataset.brain;
      select.dispatchEvent(new Event('change', { bubbles: true }));
      syncBrain();
    });
  }
  $('codiSettingsOpen')?.addEventListener('click', openSettings);
  $('codiSettingsClose')?.addEventListener('click', () => settings?.close());
  $('codiPhoneConnect')?.addEventListener('click', () => { location.href = '/codi/phone'; });
  $('codiSwitchAccount')?.addEventListener('click', () => switchAccount(
    message => root.confirm(message),
    () => fetch('/api/auth/logout', { method: 'POST', credentials: 'same-origin' }),
    href => { location.href = href; }));
  settings?.addEventListener('click', event => { if (event.target === settings) settings.close(); });
  // 바깥(어두운 곳)을 누르면 코디 화면으로 돌아간다(원장 2026-12-14). 회의 기록 창은 실수로 닫히지 않게 뺀다.
  for (const id of ['codiHistory', 'codiExplore', 'codiMorning', 'codiReceive', 'codiLgConnect']) {
    const sheet = $(id);
    sheet?.addEventListener('click', event => {
      if (event.target === sheet && tappedOutside(sheet.getBoundingClientRect(), event.clientX, event.clientY)) sheet.close();
    });
  }
  // 설정 안의 줄이 다른 창을 열면 설정은 닫는다(창이 겹치지 않게).
  settings?.addEventListener('click', event => {
    if (event.target.closest('#codiMorningOpen, #codiPhoneSetup, #codiPhoneStart, #codiPhoneDiagnose')) settings.close();
  });
  root.addEventListener('codi-session', () => { if (settings?.open) settings.close(); setTimeout(syncBrain); });

  /** 화면 열기. 열었으면 true. */
  function openScreen(key) {
    const screen = target(key, personal());
    if (!screen) return false;
    if (screen.href) { root.location.assign(screen.href); return true; }
    const opener = screen.open && $(screen.open);
    if (opener && !(opener.hidden && screen.fallback)) { opener.click(); return true; }
    openSettings();
    return true;
  }

  /** 화면 카드 단추 하나(주소 글 없음). 모르는 키면 null. */
  function cardButton(card) {
    const key = cardKey(card), screen = target(key, personal());
    if (!screen) return null;
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'codi-screen-open codi-primary';
    button.textContent = screen.label;
    button.addEventListener('click', () => openScreen(key));
    return button;
  }

  root.codiScreens = { ...api, openScreen, cardButton, openSettings };
})(typeof window !== 'undefined' ? window : null);
