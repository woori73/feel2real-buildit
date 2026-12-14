// 코디 「비서 모으기」(원장 지시 2026-12-12): 내 비서방에 부를 바깥 AI 비서. 보통은 코디가 일에 필요할 때 「준비하기」 카드로 연다.
// 목록은 서버(assistant-catalog.json)에서만 받는다. [설치] 스토어 열기 · [방에 초대] 그 앱 공유 화면에 한 줄 지시문을 채워 열기(보내기는 사용자)
// · [로그인 돕기] 앱 첫 화면 열기. 가입·로그인은 사용자가 그 앱에서 Google·카카오·네이버 계정으로 한다. 비밀번호는 묻지도 받지도 않는다.
(function (root) {
  'use strict';
  const API = '/api/dashboard/codi-agent/assistant-catalog';

  /** 사용자 기기: android · ios · other. */
  function platformOf(userAgent) {
    const ua = String(userAgent || '');
    if (/android/i.test(ua)) return 'android';
    if (/iphone|ipad|ipod/i.test(ua)) return 'ios';
    return 'other';
  }

  /** [설치]가 열 스토어 주소. 기기에 맞는 것이 없으면 다른 쪽, 둘 다 없으면 ''. */
  function storeUrl(entry, platform) {
    const play = entry?.playUrl || '', ios = entry?.iosUrl || '';
    if (platform === 'ios') return ios || play;
    return play || ios;
  }

  /** 설치 상태: 기기가 알려 준 값이 있으면 installed·missing, 없으면 unknown(아이폰·웹은 사용자에게 맡긴다). */
  function installState(entry, installed) {
    const pkg = entry?.androidPackage;
    if (!pkg || !installed || !Object.prototype.hasOwnProperty.call(installed, pkg)) return 'unknown';
    return installed[pkg] ? 'installed' : 'missing';
  }

  /** 줄마다 보일 단추. 곧 나올 비서는 단추 없이 「곧 나와요」. */
  function actionsFor(entry, state) {
    if (entry?.status !== 'AVAILABLE') return [];
    if (state === 'installed') return ['invite', 'login'];
    if (state === 'missing') return ['install'];
    return ['install', 'invite'];
  }

  /** 상태 칩 글. */
  function badge(entry, state) {
    if (entry?.status !== 'AVAILABLE') return entry?.availableFrom ? '곧 나와요 · ' + monthDay(entry.availableFrom) : '곧 나와요';
    return state === 'installed' ? '설치됨' : state === 'missing' ? '설치 안 됨' : '';
  }

  function monthDay(iso) {
    const m = /^\d{4}-(\d{2})-(\d{2})/.exec(String(iso || ''));
    return m ? Number(m[1]) + '월 ' + Number(m[2]) + '일' : '';
  }

  /** 공유로 넘길 값: 지시문 한 줄과 받을 앱만(계정·열쇠 등 다른 값은 넣지 않는다). */
  function sharePayload(invite) {
    const text = String(invite?.shareText || '').replace(/\s+/g, ' ').trim();
    return { pkg: invite?.androidPackage || '', text };
  }

  /** 초대 뒤 안내. */
  function invitedMessage(invite, route) {
    const how = invite?.helper ? '코디가 그 앱에 지시문을 넣고 보내기까지 눌러요(첫 안내 화면은 닫고 이어 가요).'
      : route === 'SHARE' ? '열린 화면에서 보내기만 누르세요. 첫 화면이 먼저 나오면 닫고 입력칸에 붙여넣기 하면 돼요.'
      : route === 'COPIED' ? '지시문을 복사했어요. 그 앱에 붙여 넣고 보내세요.'
      : '고른 앱에서 보내기만 누르세요.';
    const mcp = invite?.join === 'MCP' ? ' F2R 연결이 아직이면 그 비서가 연결 방법을 알려 줘요.' : '';
    const read = invite?.join === 'READ' ? ' 이 비서는 읽고 답만 해요. 답을 코디로 가져오면 비서방에 옮겨요.' : '';
    return '「' + (invite?.room?.title || '내 비서방') + '」에 부를 준비가 됐어요. ' + how + mcp + read;
  }

  const api = { API, platformOf, storeUrl, installState, actionsFor, badge, sharePayload, invitedMessage };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiAssistantGather = api;

  const doc = root.document;
  const $ = id => doc.getElementById(id);
  const dialog = $('codiGather'), opener = $('codiGatherOpen');
  if (!dialog || !opener) return;
  const list = $('codiGatherList'), status = $('codiGatherStatus');
  const native = () => {
    const cap = root.Capacitor;
    return cap?.isNativePlatform?.() && cap.isPluginAvailable?.('CodiAssistants') ? cap.Plugins.CodiAssistants : null;
  };
  const platform = platformOf(root.navigator?.userAgent);
  let busy = false;
  api.invite = (entry, report) => invite(entry, report);
  api.installedMap = entries => installedMap(entries);
  api.native = () => native();

  function say(text) { status.textContent = text || ''; }

  async function installedMap(entries) {
    const plugin = native();
    if (!plugin) return {};
    try {
      const packages = entries.map(e => e.androidPackage).filter(Boolean);
      return (await plugin.status({ packages }))?.installed || {};
    } catch (_) { return {}; }
  }

  // 사이드 메뉴 「권장 비서」도 이 초대 흐름을 그대로 쓴다(report: 안내 한 줄을 보일 곳).
  async function invite(entry, report = say) {
    if (busy) return;
    busy = true; report('준비하는 중…');
    try {
      const response = await fetch(API + '/' + encodeURIComponent(entry.id) + '/invite',
        { method: 'POST', credentials: 'same-origin', cache: 'no-store' });
      if (!response.ok) throw new Error(response.status === 409 ? entry.name + '는 아직 나오지 않았어요.' : '잠시 후 다시 눌러 주세요.');
      const made = await response.json();
      const payload = sharePayload(made);
      let route = '';
      const plugin = native();
      if (plugin && payload.pkg) {
        try { route = (await plugin.invite(payload))?.route || 'SHARE'; } catch (_) { route = ''; }
      }
      // 그 앱의 첫 화면(구독 권유·처음 안내)이 공유 글을 지워도 붙여넣기로 이어 가게 늘 복사해 둔다(코디 앱은 기기에서 이미 복사).
      if (route !== 'SHARE' && route !== 'PASTE_APP') {
        try { await root.navigator.clipboard?.writeText(payload.text); } catch (_) { /* 복사 못 함 */ }
      }
      // 코디 도우미가 휴대폰에서 보내기까지 맡았으면(웹에서 누름) 이 기기에서 공유 창을 또 열지 않는다.
      if (!route && made.helper) route = 'HELPER';
      if (!route && root.navigator.share) {
        try { await root.navigator.share({ text: payload.text }); route = 'CHOOSER'; } catch (_) { /* 닫음 */ }
      }
      if (!route) route = 'COPIED';
      report(invitedMessage(made, route));
      return made;
    } catch (error) { report(error.message); return null; } finally { busy = false; }
  }

  // 로그인 돕기: 코디 도우미(휴대폰 손)가 있으면 앱을 열고 소셜 로그인 단추까지만 누르게 맡기고(loginPlan.stopBefore 앞에서 멈춤),
  // 없으면 앱 첫 화면만 연다. 계정 고르기·지문·비밀번호는 언제나 사용자가 한다.
  async function login(entry) {
    $('codiGatherLogin').open = true;
    if (typeof root.codiHelperLogin === 'function') {
      try { await root.codiHelperLogin(entry.loginPlan); say('앱을 열었어요. 계정 고르기부터는 직접 눌러 주세요.'); return; } catch (_) { /* 아래로 */ }
    }
    const plugin = native();
    if (plugin && entry.androidPackage) {
      try { await plugin.openApp({ pkg: entry.androidPackage }); say('앱 첫 화면에서 쓰는 계정으로 「계속하기」를 눌러 주세요.'); return; } catch (_) { /* 아래로 */ }
    }
    say('앱을 열고 「Google·카카오·네이버로 계속하기」 중 쓰는 계정을 눌러 주세요.');
  }

  function button(text, onClick) {
    const b = doc.createElement('button');
    b.type = 'button'; b.textContent = text;
    b.addEventListener('click', onClick);
    return b;
  }

  function render(view, installed) {
    $('codiGatherLoginTitle').textContent = view.loginTitle;
    $('codiGatherLoginLines').replaceChildren(...view.loginLines.map(line => {
      const li = doc.createElement('li'); li.textContent = line; return li;
    }));
    list.replaceChildren();
    for (const entry of view.assistants) {
      const state = installState(entry, installed);
      const item = doc.createElement('li');
      item.className = 'codi-gather-item';
      const head = doc.createElement('div');
      head.className = 'codi-gather-head';
      const name = doc.createElement('strong'); name.textContent = entry.name;
      head.append(name);
      const chip = badge(entry, state);
      if (chip) { const c = doc.createElement('span'); c.className = 'codi-gather-chip'; c.textContent = chip; head.append(c); }
      const good = doc.createElement('p'); good.textContent = entry.goodAt;
      // 코디와 연결 방식 한 줄(목록 파일의 connectHow, 원장 2026-12-13).
      if (entry.connectHow) { const how = doc.createElement('small'); how.textContent = entry.connectHow; good.append(doc.createElement('br'), how); }
      const actions = doc.createElement('div');
      actions.className = 'codi-room-actions';
      for (const action of actionsFor(entry, state)) {
        if (action === 'install') {
          const url = storeUrl(entry, platform);
          if (url) actions.append(button('설치', () => root.open(url, '_blank', 'noopener')));
        } else if (action === 'invite') actions.append(button('방에 초대', () => void invite(entry)));
        else if (action === 'login') actions.append(button('로그인 돕기', () => void login(entry)));
      }
      item.append(head, good, actions);
      list.append(item);
    }
  }

  async function show() {
    say('불러오는 중…');
    try {
      const response = await fetch(API, { credentials: 'same-origin', cache: 'no-store' });
      if (!response.ok) throw new Error('잠시 후 다시 열어 주세요.');
      const view = await response.json();
      render(view, await installedMap(view.assistants));
      say('');
    } catch (error) { say(error.message); }
  }

  opener.addEventListener('click', () => {
    $('codiSettings')?.close();
    $('codiDrawer')?.close();
    if (!dialog.open) dialog.showModal();
    void show();
  });
  $('codiGatherClose').addEventListener('click', () => dialog.close());
})(typeof window !== 'undefined' ? window : null);
