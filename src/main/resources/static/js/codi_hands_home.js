// 「코디 손」 첫 화면(원장 확정 2026-12-16 「클로드 앱을 두뇌로, 코디 손을 코디로」).
// 코디 앱(CodiApp)에서 /codi를 열면 대화창 대신 손 화면이 먼저 보인다: 손 연결 상태, 지금 하는 휴대폰 일(멈추기·예/아니요·답),
// 마지막 결과, 그리고 「일은 Claude 앱에 말하기」. 대화창은 지우지 않고 숨긴다 — 「대화창 열기」로 언제든 돌아간다.
// 웹(브라우저)의 /codi는 지금처럼 대화창 그대로다.
(function () {
  'use strict';
  const VIEW_KEY = 'codiHomeView';
  const NOW_MS = 3000;
  const STATE_MS = 30000;
  const SAY = {
    idle: '쉬는 중이에요. Claude 앱에서 「휴대폰에서 ○○ 해 줘」라고 말하면 코디 손이 해요.',
    lastPrefix: '마지막 일: ',
  };

  /** 손 화면을 먼저 보일지: 코디 앱 안이고, 원장이 대화창을 고르지 않았을 때. */
  function handsMode(userAgent, saved) {
    return String(userAgent || '').includes('CodiApp/') && saved !== 'chat';
  }

  /** /api/codi/phone 응답 → 손 상태 한 줄. tone: on(준비) · warn(잠깐 문제) · off(아직 안 됨). */
  function handState(status) {
    if (!status) return { tone: 'off', text: '확인 중…' };
    if (status.available === false) return { tone: 'off', text: '휴대폰 조작이 지금 꺼져 있어요.' };
    if (!status.connected) return { tone: 'off', text: '코디 손이 아직 연결되지 않았어요.' };
    if (!status.enabled) return { tone: 'off', text: '코디 손이 꺼져 있어요.' };
    if (!status.online) return { tone: 'warn', text: status.reconnecting ? '휴대폰과 다시 연결하는 중이에요.' : '휴대폰과 연결이 잠시 끊겼어요.' };
    if (status.accessibility === 'off' || status.accessibility === 'not_running') return { tone: 'warn', text: '화면 조작 권한이 꺼져 있어요.' };
    return { tone: 'on', text: '코디 손 준비됨' };
  }

  /** /api/codi/phone/now 응답 → 지금 일 카드. mode: run(하는 중) · ask(예/아니요) · reply(답 쓰기) · done(마지막 결과) · idle. */
  function nowView(now) {
    if (now && now.running) {
      const mode = now.ask ? (now.askFree ? 'reply' : 'ask') : 'run';
      return { mode, goal: now.goal || '', line: now.ask || now.line || '', canStop: true };
    }
    if (now && now.result) return { mode: 'done', goal: '', line: SAY.lastPrefix + now.result, canStop: false };
    return { mode: 'idle', goal: '', line: SAY.idle, canStop: false };
  }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { handsMode, handState, nowView, SAY, VIEW_KEY };
    return;
  }

  const saved = () => { try { return localStorage.getItem(VIEW_KEY); } catch (e) { return null; } };
  const save = (value) => { try { value ? localStorage.setItem(VIEW_KEY, value) : localStorage.removeItem(VIEW_KEY); } catch (e) { /* 저장 못 해도 화면은 된다 */ } };
  const get = (url) => fetch(url, { credentials: 'same-origin', cache: 'no-store' }).then((r) => (r.ok ? r.json() : null)).catch(() => null);
  const post = (url) => fetch(url, { method: 'POST', credentials: 'same-origin' }).then((r) => (r.ok ? r.json() : null)).catch(() => null);

  function start() {
    const main = document.getElementById('codiChat');
    const box = document.getElementById('codiHands');
    const back = document.getElementById('codiHandsOpen');
    if (!main || !box) return;
    const inApp = String(navigator.userAgent || '').includes('CodiApp/');
    const backShown = (on) => { if (back) back.hidden = !inApp || on; };
    const el = (id) => document.getElementById(id);
    let nowTimer = null, stateTimer = null, view = null;

    const show = (on) => {
      main.classList.toggle('hands-mode', on);
      box.hidden = !on;
      backShown(on);
      clearInterval(nowTimer); clearInterval(stateTimer);
      if (!on) return;
      refreshState(); refreshNow();
      nowTimer = setInterval(() => { if (!document.hidden) refreshNow(); }, NOW_MS);
      stateTimer = setInterval(() => { if (!document.hidden) refreshState(); }, STATE_MS);
    };

    async function refreshState() {
      const state = handState(await get('/api/codi/phone'));
      el('codiHandsDot').dataset.tone = state.tone;
      el('codiHandsState').textContent = state.text;
      el('codiHandsSetup').hidden = state.tone === 'on';
    }

    async function refreshNow() {
      view = nowView(await get('/api/codi/phone/now'));
      el('codiHandsGoal').textContent = view.goal;
      el('codiHandsGoal').hidden = !view.goal;
      el('codiHandsLine').textContent = view.line;
      el('codiHandsStop').hidden = !view.canStop;
      el('codiHandsAsk').hidden = view.mode !== 'ask';
      el('codiHandsReply').hidden = view.mode !== 'reply';
    }

    el('codiHandsStop').addEventListener('click', async () => { await post('/api/codi/phone/now/stop'); refreshNow(); });
    el('codiHandsYes').addEventListener('click', async () => { await post('/api/codi/phone/now/answer?yes=true'); refreshNow(); });
    el('codiHandsNo').addEventListener('click', async () => { await post('/api/codi/phone/now/answer?yes=false'); refreshNow(); });
    el('codiHandsReply').addEventListener('submit', async (event) => {
      event.preventDefault();
      const input = el('codiHandsReplyText');
      const text = input.value.trim();
      if (!text) return;
      await post('/api/codi/phone/now/reply?text=' + encodeURIComponent(text));
      input.value = '';
      refreshNow();
    });
    el('codiHandsChat').addEventListener('click', () => { save('chat'); show(false); });
    if (back) back.addEventListener('click', () => {
      save(null);
      show(true);
    });

    show(handsMode(navigator.userAgent, saved()));
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
