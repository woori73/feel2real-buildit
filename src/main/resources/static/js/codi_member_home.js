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

  /** 이 화면에서 연 다른 화면이 홈페이지가 아니라 앱으로 돌아오게 한다(newstart-back.js). */
  try { sessionStorage.setItem('f2rMemberApp', '1'); } catch (_) { /* 저장소가 막히면 직전 주소로 안다 */ }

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

  const VIEWS = ['connect', 'talk', 'debt', 'help', 'me', 'call', 'fss', 'fund', 'rate', 'support', 'tax', 'calc'];
  /** 주소의 #이름 → 보일 칸. 모르는 이름이면 첫 화면. */
  function viewOf(hash) {
    const name = (hash || '').replace(/^#/, '');
    return VIEWS.includes(name) ? name : 'home';
  }

  /** 회원이 직접 쓴 질문에 붙이는 표시. 서버(JipijigiFirst)가 이 표시를 보면 낱말과 상관없이 지피지기를 먼저 찾는다. */
  const toJipijigi = (text) => '지피지기: ' + text.trim();

  /** 사진에서 읽은 채무 목록을 메모에 넣을 글로 바꾼다. */
  function debtText(debts) {
    return (debts || []).map((d) => {
      const parts = [d.creditor, d.debtType, d.balance && '잔액 ' + d.balance, d.overdueInfo, d.creditorChange && '채권자 변동 ' + d.creditorChange].filter(Boolean);
      return parts.length ? '- ' + parts.join(' · ') + (d.needsVerification || d.confidence === 'low' ? ' (확인 필요)' : '') : '';
    }).filter(Boolean).join('\n');
  }

  /** 저장할 값. 이 화면에 없는 확인 칸(신용정보 6가지)은 전에 저장한 그대로 보낸다. */
  function debtPayload(saved, stage, memo) {
    return Object.assign({}, saved, { stage, debtSummary: memo });
  }

  /**
   * 추심 전화에 답할 기본 멘트(원장 지시 2026-12-25, 지피지기 사례로 다듬음). 회원이 바꾼 글은 이 기기에만 둔다.
   * 날짜·금액은 약속하지 않는다: 「오늘까지 입금하겠다」고 한 뒤 압박이 커진 사례가 있다.
   */
  const CALL_TEXTS = {
    before: '새출발기금 부실차주 신청을 준비하고 있습니다. 접수번호가 나오면 바로 알려 드리겠습니다. 상환은 새출발기금 절차에 따라 하겠습니다. 앞으로 연락은 문자로 부탁드립니다.',
    after: '새출발기금 부실차주로 신청해 심사를 받고 있습니다. 이 채무가 신청에 들어 있는지 확인 부탁드립니다. 접수번호가 필요하시면 알려 드리겠습니다. 앞으로 연락은 문자로 부탁드립니다.',
    partial: '새출발기금으로 채무조정을 진행하려고 해서, 지금은 입금 날짜나 금액을 약속드리기 어렵습니다. 상환은 새출발기금 절차에 따라 하겠습니다. 안내하실 내용은 문자로 보내 주세요.'
  };
  const CALL_KEY = 'codiMemberCallText:';
  /** 문자 앱을 글이 채워진 채로 여는 주소. 받는 번호와 보내기는 회원이 한다. */
  const smsUrl = (text, isApple, when = 'before') => 'sms:' + (isApple ? '&' : '?') + 'body=' + encodeURIComponent(text.trim() || CALL_TEXTS[when]);

  /**
   * 새출발기금 신청이 닫힌 때면 언제 열리는지, 열려 있으면 빈 글(원장 지시 2026-12-27).
   * 2027년 1월 10일까지는 평일 오전 9시~오후 6시에만 받는다. 한국은 여름 시간이 없어 9시간을 더해 셈한다.
   */
  function fundClosed(now) {
    const DAY = 86400000;
    const kst = new Date(now.getTime() + 9 * 3600000);
    const date = (d) => d.toISOString().slice(0, 10);
    const working = (d) => date(d) > '2027-01-10' || (![0, 6].includes(d.getUTCDay()) && date(d) !== '2027-01-01');
    if (date(kst) > '2027-01-10' || (working(kst) && kst.getUTCHours() >= 9 && kst.getUTCHours() < 18)) return '';
    let next = kst.getUTCHours() < 9 ? kst : new Date(kst.getTime() + DAY);
    while (!working(next)) next = new Date(next.getTime() + DAY);
    return '지금은 새출발기금 신청이 닫혀 있어요. ' + (next.getUTCMonth() + 1) + '월 ' + next.getUTCDate() + '일('
      + '일월화수목금토'[next.getUTCDay()] + ') 오전 9시에 다시 열려요.';
  }

  /** 앱 안 브라우저가 「지금 할 일」 줄까지 갖췄으면 'ready', 옛 앱이면 'old', 앱이 아니면 'none'. */
  function browserKind(capacitor) {
    if (!capacitor?.isPluginAvailable?.('CodiBrowser')) return 'none';
    const plugin = (capacitor.PluginHeaders || []).find((h) => h.name === 'CodiBrowser');
    return plugin?.methods?.some((m) => m.name === 'guide') ? 'ready' : 'old';
  }

  /** 새출발기금 기준은 신청한 날로 갈린다(한국 시각 2027년 1월 1일부터 새 기준). */
  function fundNew(now) { return new Date(now.getTime() + 9 * 3600000).getUTCFullYear() >= 2027; }
  function fundQuestion(now) {
    return fundNew(now) ? '2020년 4월~2026년 6월 사이에 사업을 했고, 지금까지 영업한 날을 더하면 6개월이 넘나요?' : '2020년 4월~2025년 6월 사이에 사업을 했나요?';
  }

  /** 새출발기금 두 질문의 답. 정해 둔 글이라 AI를 부르지 않는다. 두 답만으로 신청할 수 있다고 하지 않는다. */
  function fundAnswer(late, business, now) {
    if (business === 'no') return fundNew(now)
      ? '2020년 4월~2026년 6월에 사업을 했고, 신청하는 날까지 6개월 이상 영업했어야 새출발기금 대상이에요. 코로나19 직접 피해자는 예외가 있으니 새출발기금(1660-1378)에 물어보세요. 그 밖에는 신용회복위원회(1600-5500)에 물어보세요.'
      : '12월 31일까지는 2020년 4월~2025년 6월에 사업을 한 분이 대상이에요. 그 뒤에 시작했다면 2027년 1월 1일부터 대상이 될 수 있어요. 새출발기금(1660-1378)에 물어보세요.';
    if (!late || !business) return '';
    const more = ' 최근 6개월에 받은 대출, 빚 금액, 업종도 심사해요. 확실하지 않으면 신청 전에 새출발기금(1660-1378)에 물어보세요.';
    if (late === '90') return '부실차주에 해당할 수 있어요.' + more;
    return (late === 'some' ? '부실차주가 되려면 90일 이상 밀려야 해요. 지금은 ' : '밀린 것이 없으면 ') + '부실우려차주에 해당하는지 신용회복위원회(1600-5500)에 물어보세요.';
  }

  /** 고른 가게에 맞는 세금 날짜인가. 아직 고르지 않았으면 모두 보인다. */
  function taxShown(who, type, staff) {
    if (who === 'staff') return staff || !type;
    return who === 'all' || !type || who === type;
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { browserKind, fundAnswer, fundQuestion, CALL_TEXTS, smsUrl, STORES, storeUrl, sendFeedback, viewOf, fundClosed, toJipijigi, debtText, debtPayload, taxShown };
  if (typeof document === 'undefined') return;
  const el = (id) => document.getElementById(id);
  const apple = /iPhone|iPad|iPod/.test(navigator.userAgent) || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);

  /** 물어볼 글을 이 탭에만 잠깐 두고 대화로 간다(주소에 남기지 않는다). 대화 화면의 codi_member.js가 꺼내 보낸다. */
  function ask(text) {
    if (el('cmhClosed')) { el('cmhClosed').showModal(); return; }
    try { sessionStorage.setItem(KEY, text.trim()); } catch (_) { /* 저장소가 막히면 대화 화면에서 직접 쓴다 */ }
    location.href = '/codi';
  }

  el('cmhForm').addEventListener('submit', (event) => { event.preventDefault(); const text = el('cmhQuestion').value; if (window.codiMemberPay?.wants(text)) codiMemberPay.open(text); else if (text.trim() || el('cmhClosed')) ask(toJipijigi(text)); else el('cmhQuestion').focus(); });
  document.querySelectorAll('.cmh-copy').forEach((b) => b.addEventListener('click', async () => {
    let note = '복사했어요. 뮤즈를 열어 붙여 넣으세요.';
    try { await navigator.clipboard.writeText(b.dataset.ask); } catch (_) { note = '복사하지 못했어요. 뮤즈에게 「지피지기에서 찾아 줘」라고 말해 보세요.'; }
    el('codiMcpCopied').textContent = note;
  }));
  document.querySelectorAll('[data-store]').forEach((a) => { a.href = storeUrl(STORES.find((s) => s.id === a.dataset.store), apple); });
  STORES.filter((s) => s.id !== 'muse').forEach((s) => {
    const a = document.createElement('a');
    a.href = storeUrl(s, apple); a.target = '_blank'; a.rel = 'noopener'; a.textContent = s.name;
    el('cmhStores')?.append(a); // 연결 칸은 감사회원 화면에만 있다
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

  /* ── 칸 열고 닫기 ── */
  let talking = false;
  function show() {
    const asked = viewOf(location.hash);
    const view = document.querySelector(`[data-view="${asked}"]`) ? asked : 'home';
    document.querySelectorAll('[data-view]').forEach((v) => { v.hidden = v.dataset.view !== view; });
    el('cmhBack').hidden = !['connect', 'call', 'fss', 'fund', 'rate', 'support', 'tax', 'calc'].includes(view);
    el('cmhBack').href = view === 'connect' ? '#me' : '#';
    const tab = { connect: 'me', call: 'help', fss: 'help', fund: 'help', rate: 'home', support: 'home', tax: 'home', calc: 'home' }[view] || view;
    document.querySelectorAll('[data-tab]').forEach((a) => { if (a.dataset.tab === tab) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current'); });
    window.scrollTo(0, 0);
    if (view === 'talk' && !talking) { talking = true; openTalk(); }
  }
  /** 회원 채팅은 이 칸을 처음 열 때만 잇는다. 대화 코드는 /newstart/chat과 같은 파일이다. */
  function openTalk() {
    window.refreshAccountArea = () => fetch('/api/auth/me', { credentials: 'same-origin' }).then((r) => (r.ok ? r.json() : null));
    const script = document.createElement('script');
    script.src = '/js/newstart-chat.js?v=2';
    document.body.append(script);
  }
  // 칸을 옮겨 다녀도 뒤로 가기 한 번이면 첫 화면이다.
  document.querySelectorAll('[data-tab]').forEach((a) => a.addEventListener('click', (event) => {
    if (viewOf(location.hash) === 'home' || a.dataset.tab === 'home') return;
    event.preventDefault();
    location.replace('#' + a.dataset.tab);
  }));
  window.addEventListener('hashchange', show);
  show();

  /* ── 나의 채무조정 정리 ── */
  let saved = null;
  const note = (text) => { el('cmhDebtNote').textContent = text; };
  function paintDebt(data) {
    saved = data;
    el('cmhStage').value = data.stage || '';
    el('cmhMemo').value = data.debtSummary || '';
  }
  const loaded = fetch('/api/newstart/debt-status/me', { credentials: 'same-origin' })
    .then((r) => { if (!r.ok) throw new Error(); return r.json(); }).then(paintDebt)
    .catch(() => note('저장한 내용을 불러오지 못했어요. 앱을 다시 열어 주세요.'));
  el('cmhDebtPick').addEventListener('click', () => el('cmhDebtFile').click());
  el('cmhDebtFile').addEventListener('change', async () => {
    const file = el('cmhDebtFile').files[0];
    if (!file) return;
    el('cmhDebtPick').disabled = true;
    note('읽고 있어요. 잠시만 기다려 주세요.');
    await loaded;
    try {
      const form = new FormData();
      form.append('file', file);
      const res = await fetch('/api/newstart/debt-image/analyze', { method: 'POST', credentials: 'same-origin', body: form });
      const data = await res.json().catch(() => ({}));
      const text = debtText(data.debts);
      if (text) el('cmhMemo').value = [el('cmhMemo').value.trim(), text].filter(Boolean).join('\n');
      note(text ? '정리했어요. 맞는지 보고 저장을 눌러 주세요.' : data.errorMessage || '채무 내용을 찾지 못했어요. 글자가 잘 보이는 사진으로 다시 올려 주세요.');
    } catch (_) { note('지금은 읽지 못했어요. 잠시 뒤 다시 올려 주세요.'); }
    el('cmhDebtFile').value = '';
    el('cmhDebtPick').disabled = false;
  });
  async function saveDebt() {
    await loaded;
    if (!saved) return false;
    try {
      const res = await fetch('/api/newstart/debt-status', { method: 'PUT', credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(debtPayload(saved, el('cmhStage').value, el('cmhMemo').value)) });
      const data = await res.json().catch(() => ({}));
      if (res.ok) { paintDebt(data); note('저장했어요.'); return true; }
      note(res.status === 401 ? '로그인이 풀렸어요. 앱을 다시 열어 주세요.' : data.errorMessage || '저장하지 못했어요. 잠시 뒤 다시 눌러 주세요.');
    } catch (_) { note('저장하지 못했어요. 잠시 뒤 다시 눌러 주세요.'); }
    return false;
  }
  el('cmhDebt').addEventListener('submit', (event) => { event.preventDefault(); saveDebt(); });
  el('cmhDebtAsk').addEventListener('click', () => {
    const memo = el('cmhMemo').value.trim();
    if (!memo) { note('먼저 사진을 올리거나 내 채무를 적어 주세요.'); el('cmhMemo').focus(); return; }
    ask('내 채무조정 상황입니다. 지피지기 자료를 찾아 다음에 할 일을 순서대로 알려 주세요.\n지금 단계: ' + (el('cmhStage').value || '아직 모름') + '\n' + memo.slice(0, 1700));
  });

  /* ── 추심 전화 멘트 ── */
  const call = el('cmhCall');
  const when = el('cmhCallWhen');
  el('cmhCallSms').addEventListener('click', () => window.codiMemberStep?.('SMS_OPEN'));
  function linkCall() { el('cmhCallSms').href = smsUrl(call.value, apple, when.value); }
  function paintCall() {
    let mine = null;
    try { mine = localStorage.getItem(CALL_KEY + when.value); } catch (_) { /* 막힌 저장소면 기본 멘트 */ }
    call.value = mine || CALL_TEXTS[when.value];
    linkCall();
  }
  paintCall();
  when.addEventListener('change', paintCall);
  call.addEventListener('input', () => {
    linkCall();
    try { localStorage.setItem(CALL_KEY + when.value, call.value); } catch (_) { /* 이번에만 쓴다 */ }
  });
  el('cmhCallReset').addEventListener('click', () => {
    try { localStorage.removeItem(CALL_KEY + when.value); } catch (_) { /* 지울 것이 없다 */ }
    paintCall();
  });
  el('cmhCallAsk').addEventListener('click', () => ask('추심 전화에 답할 멘트를 지피지기 추심 사례에 맞게 다듬어 주세요. 문자로 바로 보낼 글만 짧게 써 주고, 사실이 아닌 말이나 날짜·금액 약속은 넣지 마세요.\n지금 상황: '
    + when.selectedOptions[0].textContent + '\n지금 멘트: ' + (call.value.trim() || CALL_TEXTS[when.value])));

  /* ── 금감원 민원·새출발기금: AI를 부르지 않는다. 적은 내용은 이 휴대폰에만 둔다. ── */
  const FILING_KEY = 'codiMemberFiling';
  const kind = browserKind(window.Capacitor);
  const form = el('fssForm');
  const texts = { title: el('fssTitle'), gist: el('fssGist'), body: el('fssBody') };
  const keep = (value) => { try { localStorage.setItem(FILING_KEY, JSON.stringify(value)); } catch (_) { /* 이번에만 쓴다 */ } };
  const facts = () => ({ ...Object.fromEntries(new FormData(form)), how: new FormData(form).getAll('how') });
  try {
    const kept = JSON.parse(localStorage.getItem(FILING_KEY) || '{}');
    [...form.elements].forEach((e) => { if (!e.name) return; if (e.type === 'checkbox') e.checked = (kept.how || []).includes(e.value); else if (kept[e.name]) e.value = kept[e.name]; });
  } catch (_) { /* 처음이거나 막힌 저장소 */ }
  form.addEventListener('input', () => { keep(facts()); el('fssElsewhere').hidden = !codiFiling.elsewhere(el('fssCompany').value); });
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    const made = codiFiling.complaint(facts());
    Object.entries(texts).forEach(([name, box]) => { box.value = made[name]; });
    el('fssReady').hidden = false;
    el('fssReady').scrollIntoView({ block: 'start', behavior: 'smooth' });
  });
  if (kind !== 'ready') {
    el('fssOpen').textContent = '금감원 화면 열기';
    el('fssNeedApp').firstElementChild.textContent = kind === 'old' ? '앱을 새 버전으로 바꾸면 제가 대신 넣어 드려요. 지금은 복사해서 붙여 넣으세요.' : '안드로이드 앱에서는 제가 대신 넣어 드려요. 여기서는 복사해서 붙여 넣으세요.';
    if (kind === 'none') el('fssNeedApp').lastElementChild.textContent = '안드로이드 앱 받기';
    el('fssNeedApp').hidden = el('fssCopies').hidden = false;
  }
  document.querySelectorAll('[data-copy]').forEach((b) => b.addEventListener('click', async () => {
    const box = el(b.dataset.copy);
    try { await navigator.clipboard.writeText(box.value); el('fssNote').textContent = '복사했어요.'; } catch (_) { box.select(); el('fssNote').textContent = '글을 길게 눌러 복사하세요.'; }
  }));
  const SAID = { done: '접수까지 마쳤어요. 접수번호와 비밀번호를 적어 두세요.', closed: '화면을 닫았어요. 다시 누르면 처음부터 이어서 도와드려요.', failed: '화면을 열지 못했어요. 인터넷을 확인하고 다시 눌러 주세요.' };
  /** 신청 화면을 함께 채운다. 앱이 아니거나 옛 앱이면 화면만 연다. */
  async function file(button, note, site, data) {
    if (kind === 'none') { window.open(site.url, '_blank', 'noopener'); return; }
    const browser = window.Capacitor.Plugins.CodiBrowser;
    button.disabled = true;
    note.textContent = '';
    try {
      if (kind === 'old') await browser.open({ url: site.url });
      else note.textContent = SAID[await codiFiling.run(browser, data, site, { step: window.codiMemberStep, help: (text) => ask(toJipijigi(text)) })] || '';
    } catch (_) { note.textContent = SAID.failed; }
    button.disabled = false;
  }
  el('fssOpen').addEventListener('click', () => file(el('fssOpen'), el('fssNote'), codiFiling.FSS,
    { ...facts(), title: texts.title.value, gist: texts.gist.value, body: texts.body.value }));
  el('fssAsk').addEventListener('click', () => { const d = facts(); ask(toJipijigi('금감원 추심 민원 글을 쓰다가 막혔어요. 추심하는 곳은 ' + (d.company || '아직 안 적음') + ', 새출발기금은 ' + (d.stage === 'after' ? '심사 중' : '신청 준비 중') + '이에요. 무엇을 도울지 되묻지 말고, 이 상황에서 민원에 꼭 넣을 내용을 지피지기 자료로 짧게 알려 주세요.')); });
  const answerFund = () => { el('fundSaid').textContent = fundAnswer(el('fundLate').value, el('fundBiz').value, new Date()); };
  document.querySelector('label[for="fundBiz"]').textContent = fundQuestion(new Date());
  el('fundLate').addEventListener('change', answerFund);
  el('fundBiz').addEventListener('change', answerFund);
  const paintFund = () => { const closed = fundClosed(new Date()); el('fundClosed').textContent = closed; el('fundClosed').hidden = !closed; el('fundOpen').disabled = !!closed; };
  paintFund();
  window.addEventListener('hashchange', paintFund);
  el('fundOpen').addEventListener('click', () => file(el('fundOpen'), el('fundNote'), codiFiling.FUND, {}));
  el('fundAsk').addEventListener('click', () => ask(toJipijigi('새출발기금 신청을 준비하다가 막혔어요. 가장 오래 밀린 대출은 ' + (el('fundLate').value ? el('fundLate').selectedOptions[0].textContent : '아직 확인 전') + '이에요. 무엇을 도울지 되묻지 말고, 지금 할 일을 지피지기 자료로 순서대로 짧게 알려 주세요.')));

  /* ── 대출·지원사업, 세금 날짜 ── */
  document.querySelectorAll('[data-support-ask]').forEach((b) => b.addEventListener('click', () => ask(toJipijigi('2027년 「' + b.dataset.name
    + '」을 제가 받을 수 있을까요? 받을 수 있는지 알려면 필요한 것만 하나씩 물어보고, 맞으면 준비할 서류와 신청 순서를 알려 주세요.'))));
  const TAX_KEY = 'codiMemberTax';
  const taxForm = el('taxForm');
  function paintTax() {
    const type = taxForm.elements.type.value;
    const staff = taxForm.elements.staff.checked;
    const shown = [...el('taxList').children].filter((li) => { li.hidden = !taxShown(li.dataset.who, type, staff); return !li.hidden; });
    el('taxList').classList.toggle('is-mine', !!type);
    const next = shown.find((li) => type || li.dataset.who !== 'staff');
    if (next) el('taxNext').textContent = next.querySelector('.cmh-date').textContent + '까지 ' + next.querySelector('span > b').textContent;
  }
  try { const kept = JSON.parse(localStorage.getItem(TAX_KEY) || '{}'); taxForm.elements.type.value = kept.type || ''; taxForm.elements.staff.checked = !!kept.staff; } catch (_) { /* 처음이거나 막힌 저장소 */ }
  taxForm.addEventListener('change', () => {
    try { localStorage.setItem(TAX_KEY, JSON.stringify({ type: taxForm.elements.type.value, staff: taxForm.elements.staff.checked })); } catch (_) { /* 이번에만 쓴다 */ }
    paintTax();
  });
  paintTax();
})();
