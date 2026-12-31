(function () {
  'use strict';

  const poses = {
    idle: '학원 업무', input: '듣는 중', read: '메시지 확인 중', work: '답변을 생각하는 중',
    write: '답변 작성 중', result: '답변 완료', error: '연결 확인'
  };
  function authDestination(response) {
    if (response.status === 401) return '/?login=required&returnUrl=%2Fcodi';
    if (response.status === 403 && response.headers.get('X-Password-Change-Required') === 'true') {
      return '/account/password-change';
    }
    return null;
  }

  /**
   * 화면 보임이 바뀔 때 할 일. 코디 통화 중(앱의 「코디 통화 중」 알림)에는 다른 앱으로 가거나 돌아와도 세션을 내리거나
   * 다시 그리지 않는다(대화 루프가 다른 앱 위에서도 듣고 보내고 답한다). 통화가 끝나면 예전처럼 숨김 → 멈춤, 보임 → 다시 확인.
   */
  // 파일 고르기(동영상·사진 고르기 창)로 잠깐 나갔다 올 때도 그대로 둔다(원장 실사용 2026-12-15: 돌아오며 대화를 다시 그려 고른 영상 카드가 지워졌다).
  function visibilityAction({ hidden, calling, picking }) {
    if (calling || picking) return 'keep';
    return hidden ? 'suspend' : 'refresh';
  }

  /** 코디를 여는 계정인가: 원장·관리자, 또는 서버가 회원으로 연 화면(data-member)의 일반 회원. */
  function codiAccount(role, member) {
    return ['ADMIN', 'TUTOR'].includes(role) || (member && role === 'STUDENT');
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { authDestination, visibilityAction, codiAccount };
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id);
  const app = $('codiChat'), avatar = $('codiAvatar');
  const poseImages = app.querySelectorAll('.codi-pose-image');
  const status = $('codiWorkStatus');
  const loginPath = '/?login=required&returnUrl=%2Fcodi';
  let authCheck = 0;
  function session(principal) {
    window.dispatchEvent(new CustomEvent('codi-session', { detail: principal ? { principal } : null }));
  }
  function setPose(pose) {
    if (avatar.dataset.pose === pose) return;
    avatar.dataset.look = 'codi';
    avatar.dataset.pose = pose;
    avatar.setAttribute('aria-label', '새싹 코디, ' + poses[pose]);
    $('codiPoseText').textContent = poses[pose];
    const base = '/img/agents/codi/' + pose;
    for (const picture of poseImages) {
      picture.querySelector('source').srcset = base + '-loop.webp';
      picture.querySelector('img').src = base + '.webp?v=codi-3d-1';
    }
  }

  // Let persistent actions (login, retry) and a live recording keep their feedback.
  for (const note of [status, $('codiWorkVoiceStatus')]) {
    let timer;
    new MutationObserver(() => {
      clearTimeout(timer);
      note.hidden = false;
      if (!note.textContent || note.querySelector('a,button')) return;
      timer = setTimeout(() => {
        if (note === $('codiWorkVoiceStatus') && app.matches('.voice-active, .talk-active')) return;
        note.hidden = true;
      }, 3000);
    }).observe(note, {childList: true, characterData: true, subtree: true});
  }

  function viewport() {
    const vv = window.visualViewport;
    const height = Math.round(vv ? vv.height : window.innerHeight);
    app.style.setProperty('--codi-height', height + 'px');
    app.style.setProperty('--codi-top', Math.max(0, vv?.offsetTop || 0) + 'px');
    app.classList.toggle('compact', height < 520 || (document.activeElement === $('codiWorkCommand') && window.innerHeight - height > 100));
  }

  async function leaveSession(path) {
    session(null);
    authCheck++;
    if (path === loginPath) {
      try { sessionStorage.removeItem('currentUser'); } catch (_) {}
    }
    await window.codiLocalAttachments?.activate(null).catch(() => {});
    window.location.replace(path);
  }

  function showAccountRequired() {
    void window.codiLocalAttachments?.activate(null).catch(() => {});
    status.textContent = '학원 계정으로 로그인해 주세요. ';
    const link = document.createElement('a');
    link.href = loginPath;
    link.textContent = '로그인';
    status.append(link);
  }

  async function refreshSession() {
    const current = ++authCheck;
    session(null);
    app.classList.add('checking');
    try {
      const response = await fetch('/api/auth/me', { credentials: 'same-origin', cache: 'no-store' });
      if (current !== authCheck) return;
      const destination = authDestination(response);
      if (destination) { leaveSession(destination); return; }
      if (response.status === 403) { showAccountRequired(); return; }
      if (!response.ok) throw new Error();
      const user = await response.json();
      if (current !== authCheck) return;
      if (user.passwordChangeRequired) { leaveSession('/account/password-change'); return; }
      const id = user.userId ?? user.id;
      if (!codiAccount(user.role, app.dataset.member === 'true') || id == null) { showAccountRequired(); return; }
      const next = user.role + '/' + id;
      session(next);
      if (status.querySelector('[data-auth-retry]')) status.replaceChildren();
      app.classList.remove('checking');
    } catch (_) {
      if (current !== authCheck) return;
      status.textContent = '로그인 상태를 확인할 수 없습니다. ';
      const retry = document.createElement('button');
      retry.type = 'button';
      retry.dataset.authRetry = '';
      retry.textContent = '다시 확인';
      retry.addEventListener('click', refreshSession);
      status.append(retry);
    }
  }


  function suspend() {
    authCheck++;
    app.classList.add('checking');
    session(null);
  }
  // 파일 고르기 창이 열려 있는 동안(+돌아온 뒤 잠깐)은 세션을 내리거나 다시 그리지 않는다.
  let pickUntil = 0;
  const picking = () => {
    if (Date.now() >= pickUntil) return false;
    if (!document.hidden) pickUntil = Math.min(pickUntil, Date.now() + 3000);
    return true;
  };
  document.addEventListener('click', event => {
    if (event.target instanceof HTMLInputElement && event.target.type === 'file') pickUntil = Date.now() + 30 * 60 * 1000;
  }, true);
  for (const name of ['change', 'cancel']) document.addEventListener(name, event => {
    if (event.target instanceof HTMLInputElement && event.target.type === 'file') pickUntil = Math.min(pickUntil, Date.now() + 3000);
  }, true);
  window.Capacitor?.Plugins?.App?.addListener?.('appStateChange', event => {
    if (picking()) return;
    if (event.isActive) void refreshSession(); else suspend();
  });
  navigator.serviceWorker?.addEventListener('message', event => {
    if (event.data === 'codi-local-logout') suspend();
  });
  const calling = () => Boolean(window.codiCallActive?.());
  document.addEventListener('resume', () => {
    if (visibilityAction({ hidden: document.hidden, calling: calling(), picking: picking() }) === 'refresh') void refreshSession();
  });
  window.addEventListener('pagehide', () => { if (!picking()) suspend(); });
  window.addEventListener('pageshow', event => { if (event.persisted) void refreshSession(); });
  document.addEventListener('visibilitychange', () => {
    const action = visibilityAction({ hidden: document.hidden, calling: calling(), picking: picking() });
    if (action === 'suspend') suspend();
    else if (action === 'refresh') void refreshSession();
  });
  for (const event of ['codi-voice-pose', 'codi-work-pose']) {
    window.addEventListener(event, e => { if (Object.hasOwn(poses, e.detail)) setPose(e.detail); });
  }
  window.visualViewport?.addEventListener('resize', viewport);
  window.visualViewport?.addEventListener('scroll', viewport);
  window.addEventListener('resize', viewport);
  viewport();
  // Other deferred scripts subscribe to codi-session before the first auth response.
  document.addEventListener('DOMContentLoaded', refreshSession, { once: true });
})();
