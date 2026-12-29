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

  // 처음 해 볼 일(원장 2026-12-18): 코디만 깔고 [해 줘] 한 번으로 끝까지 해내는 일. 보내기·결제는 하지 않고, 지우기는 휴대폰 화면에서 물어본 뒤에만 한다.
  const STARTERS = [
    { id: 'home', title: '바탕화면 정리', line: '흩어진 앱을 주제별로 나눠 한 화면에 모아요.',
      goal: '홈 화면의 「주제별 앱」 위젯을 눌러 코디 「주제별 앱」 화면을 열고, 앱이 AI 비서·업무·금융·소통 같은 주제에 맞게 나뉘었는지 봐 줘. 잘못 들어간 앱은 길게 눌러 맞는 주제를 골라 옮겨 줘. AI 비서에 있는 앱은 AI 기능 때문에 넣어 둔 것이니 빼지 마. 홈 화면 아이콘은 끌어 옮기지 말고, 앱을 지우거나 끄지 마.' },
    { id: 'brief', title: '오늘 브리핑', line: '오늘 일정과 날씨를 세 줄로 알려 줘요.',
      goal: '휴대폰의 캘린더 앱과 날씨 앱을 열어 오늘 일정과 날씨를 읽고, 오늘 챙길 일을 세 줄로 정리해 알려 줘. 아무것도 바꾸거나 보내지 마.' },
    // 원장 2026-12-26 「휴지통만 비우기」: 인터넷 캐시·설치 파일은 넣지 않는다.
    { id: 'tidy', title: '휴대폰 정리', line: '휴지통을 비워요. 비우기 전에 물어봐요.',
      goal: '「내 파일」 앱 첫 화면 맨 아래 「휴지통」을 열어 몇 개·몇 GB인지 읽고, 휴지통만 비워 줘. '
        + '다른 파일·사진·앱은 지우지 마. 코디·원장 앱·F2R 지피지기·F2R 채무조정 같은 F2R 앱은 휴대폰이 삭제하라고 해도 절대 누르지 마. '
        + '휴지통이 비어 있으면 그렇다고 알려 주고, 끝나면 얼마나 비웠는지 한 줄로 알려 줘.' },
  ];

  /** 카드 보이기: 지금 하는 일이 없을 때만. 손이 준비 안 됐으면 카드는 보이되 누를 수 없고 연결 안내를 띄운다. */
  function startersView(tone, mode) {
    const idle = mode === 'idle' || mode === 'done';
    return { show: idle, enabled: idle && tone === 'on', needSetup: idle && tone !== 'on' };
  }

  /** 손 화면을 먼저 보일지: 코디 앱 안이고, 원장이 대화창을 고르지 않았을 때. 카페 회원은 비서가 손을 부리는 길이 없어 늘 대화창. */
  function handsMode(userAgent, saved, member) {
    return !member && String(userAgent || '').includes('CodiApp/') && saved !== 'chat';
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

  /** /api/dashboard/codi-agent/pending-cards 응답 → 승인 카드 버튼 글(없으면 null, 버튼을 숨긴다). */
  function cardsLabel(reply) {
    const count = reply && Number.isInteger(reply.count) ? reply.count : 0;
    return count > 0 ? '승인 기다리는 카드 ' + count + '건 보기' : null;
  }

  /** /api/admin/points/charges 응답 → 운영자 「회원 충전」 단추 글. */
  function chargeLabel(reply) {
    const count = reply && Array.isArray(reply.charges) ? reply.charges.length : 0;
    const back = reply && Array.isArray(reply.cards) ? reply.cards.filter((c) => c.contact || c.canceling).length : 0;
    return '회원 충전' + (count > 0 ? ' · 새 신청 ' + count + '건' : '') + (back > 0 ? ' · 환불 요청 ' + back + '건' : '');
  }

  if (typeof window !== 'undefined') window.CodiHands = { STARTERS, handState, nowView };   // 원장 앱의 「휴대폰 정리」가 같은 일을 쓴다
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { chargeLabel, handsMode, handState, nowView, startersView, cardsLabel, STARTERS, SAY, VIEW_KEY };
    return;
  }

  const saved = () => { try { return localStorage.getItem(VIEW_KEY); } catch (e) { return null; } };
  const save = (value) => { try { value ? localStorage.setItem(VIEW_KEY, value) : localStorage.removeItem(VIEW_KEY); } catch (e) { /* 저장 못 해도 화면은 된다 */ } };
  const get = (url) => fetch(url, { credentials: 'same-origin', cache: 'no-store' }).then((r) => (r.ok ? r.json() : null)).catch(() => null);
  const post = (url, body) => fetch(url, { method: 'POST', credentials: 'same-origin', body }).then((r) => (r.ok ? r.json() : null)).catch(() => null);

  function start() {
    const main = document.getElementById('codiChat');
    const box = document.getElementById('codiHands');
    const back = document.getElementById('codiHandsOpen');
    if (!main || !box) return;
    const inApp = String(navigator.userAgent || '').includes('CodiApp/');
    const backShown = (on) => { if (back) back.hidden = !inApp || on; };
    const el = (id) => document.getElementById(id);
    let nowTimer = null, stateTimer = null, view = null, tone = 'off';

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

    // 숨은 대화창에 온 승인 카드(다른 비서 글을 읽은 AI의 기록 요청 등)를 손 화면에서도 알린다(2026-12-19).
    async function refreshCards() {
      const button = el('codiHandsCards');
      if (!button) return;
      const label = cardsLabel(await get('/api/dashboard/codi-agent/pending-cards'));
      button.hidden = !label;
      if (label) button.textContent = label;
    }

    // 운영자에게만 있는 단추다. 새 충전 신청 수를 함께 보인다.
    async function refreshCharges() {
      const label = document.querySelector('[data-charge-label]');
      if (label) label.textContent = chargeLabel(await get('/api/admin/points/charges'));
    }

    const openChat = () => { save('chat'); show(false); window.dispatchEvent(new Event('codi-reload-conversation')); };

    async function refreshState() {
      refreshCards();
      refreshCharges();
      const state = handState(await get('/api/codi/phone'));
      el('codiHandsDot').dataset.tone = state.tone;
      el('codiHandsState').textContent = state.text;
      el('codiHandsSetup').hidden = state.tone === 'on';
      tone = state.tone;
      paintStarters();
    }

    const list = el('codiHandsStarterList');
    STARTERS.forEach((card) => {
      const li = document.createElement('li');
      const text = document.createElement('div');
      const title = document.createElement('strong');
      const line = document.createElement('span');
      const go = document.createElement('button');
      title.textContent = card.title;
      line.textContent = card.line;
      text.append(title, line);
      go.type = 'button';
      go.className = 'codi-hands-primary';
      go.textContent = '해 줘';
      go.dataset.starter = card.id;
      go.addEventListener('click', async () => {
        go.disabled = true;
        const res = await post('/api/codi/phone/now/start', new URLSearchParams({ text: card.goal }));   // 긴 일도 잘리지 않게 본문으로
        el('codiHandsLine').textContent = (res && res.line) || '지금은 휴대폰을 움직일 수 없어요.';
        refreshNow();
      });
      li.append(text, go);
      list.append(li);
    });

    function paintStarters() {
      const v = startersView(tone, view ? view.mode : 'idle');
      el('codiHandsStarters').hidden = !v.show;
      el('codiHandsStarterNote').hidden = !v.needSetup;
      list.querySelectorAll('button').forEach((b) => { b.disabled = !v.enabled; });
    }

    async function refreshNow() {
      view = nowView(await get('/api/codi/phone/now'));
      el('codiHandsGoal').textContent = view.goal;
      el('codiHandsGoal').hidden = !view.goal;
      el('codiHandsLine').textContent = view.line;
      el('codiHandsStop').hidden = !view.canStop;
      el('codiHandsAsk').hidden = view.mode !== 'ask';
      el('codiHandsReply').hidden = view.mode !== 'reply';
      paintStarters();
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
    el('codiHandsChat').addEventListener('click', openChat);
    el('codiHandsCards')?.addEventListener('click', openChat);
    if (back) back.addEventListener('click', () => {
      save(null);
      show(true);
    });

    show(handsMode(navigator.userAgent, saved(), el('codiChat')?.dataset.member === 'true'));
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
