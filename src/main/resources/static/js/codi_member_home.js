// 카페 회원 앱의 첫 화면: 물어볼 글을 코디 대화로 넘기고, 비서 설치 링크와 의견 보내기를 맡는다.
(function () {
  'use strict';
  const KEY = 'codiMemberAsk';
  /** 재원생 앱과 같은 비서 목록(student_codi.js ASSISTANTS, 원장 지시 2026-12-23). 두 목록이 같은지 시험으로 지킨다. */
  const STORES = [
    { id: 'muse', name: '뮤즈', android: 'com.facebook.aura', ios: '6760173601' },
    { id: 'gemini', name: '제미나이', android: 'com.google.android.apps.bard', ios: '6477489729' },
    { id: 'chatgpt', name: '챗GPT', android: 'com.openai.chatgpt', ios: '6448311069' },
    { id: 'modu', name: '모두의 AI', android: 'net.daum.moai', ios: '6824723650' },
    { id: 'pickle', name: '피클', android: 'com.pickle.client', ios: '6795790129' },
    { id: 'grok', name: '그록', android: 'ai.x.grok', ios: '6670324846' },
    { id: 'claude', name: '클로드', android: 'com.anthropic.claude', ios: '6473753684' },
    { id: 'bud', name: '네이버 버드', android: 'com.naver.nep', ios: '6838129845' }
  ];

  /** 설치 화면 주소: 아이폰·아이패드는 앱스토어, 나머지는 구글 플레이. */
  function storeUrl(app, apple) {
    return apple ? 'https://apps.apple.com/kr/app/id' + app.ios : 'https://play.google.com/store/apps/details?id=' + app.android;
  }

  /** 의견을 보내고 화면에 보일 글을 돌려준다. 못 보내면 쓴 글을 지우지 않게 ok=false. */
  async function sendFeedback(text, requestId, request) {
    try {
      const res = await request('/api/dashboard/codi-agent/member-feedback', { method: 'POST', credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ text, requestId }) });
      if (res.ok) return { ok: true, note: '보냈습니다. 고맙습니다. 읽고 고치겠습니다.' };
      if (res.status === 401) return { ok: false, note: '로그인이 풀렸습니다. 다시 로그인한 뒤 보내 주세요.' };
    } catch (_) { /* 아래 안내로 */ }
    return { ok: false, note: '지금은 보내지 못했습니다. 잠시 뒤 다시 눌러 주세요.' };
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { STORES, storeUrl, sendFeedback };
  if (typeof document === 'undefined') return;
  const el = (id) => document.getElementById(id);
  const apple = /iPhone|iPad|iPod/.test(navigator.userAgent) || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);

  /** 물어볼 글을 이 탭에만 잠깐 두고 대화로 간다(주소에 남기지 않는다). 대화 화면의 codi_member.js가 꺼내 보낸다. */
  function ask(text) {
    if (!text.trim()) { el('cmhQuestion').focus(); return; }
    try { sessionStorage.setItem(KEY, text.trim()); } catch (_) { /* 저장소가 막히면 대화 화면에서 직접 쓴다 */ }
    location.href = '/codi';
  }

  el('cmhForm').addEventListener('submit', (event) => { event.preventDefault(); ask(el('cmhQuestion').value); });
  document.querySelectorAll('.cmh-ask').forEach((b) => b.addEventListener('click', () => ask(b.dataset.ask)));
  document.querySelectorAll('.cmh-copy').forEach((b) => b.addEventListener('click', async () => {
    let note = '복사했어요. 뮤즈를 열어 붙여 넣으세요.';
    try { await navigator.clipboard.writeText(b.dataset.ask); } catch (_) { note = '복사하지 못했어요. 뮤즈에게 「지피지기에서 찾아 줘」라고 말해 보세요.'; }
    el('codiMcpCopied').textContent = note;
  }));
  document.querySelectorAll('[data-store]').forEach((a) => { a.href = storeUrl(STORES.find((s) => s.id === a.dataset.store), apple); });
  STORES.filter((s) => s.id !== 'muse').forEach((s) => {
    const a = document.createElement('a');
    a.href = storeUrl(s, apple); a.target = '_blank'; a.rel = 'noopener'; a.textContent = s.name;
    el('cmhStores').append(a);
  });
  let requestId = crypto.randomUUID();
  el('cmhFeedback').addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = event.target.querySelector('button');
    button.disabled = true;
    const sent = await sendFeedback(el('cmhFeedbackText').value, requestId, fetch);
    button.disabled = false;
    el('cmhFeedbackNote').textContent = sent.note;
    if (sent.ok) { el('cmhFeedbackText').value = ''; requestId = crypto.randomUUID(); }
  });
})();
