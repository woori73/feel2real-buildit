// 휴대폰 점검(/codi/phone-checkup). 점검은 코디 앱의 CodiDeviceCheck 플러그인이 휴대폰 안에서 한다.
// 이 화면은 요약 글을 그대로 보여 주고, 사용자가 「보내기」를 눌렀을 때만 기존 코디 대화 API로 그 글을 보낸다.
// 지우기·앱 제거는 휴대폰의 시스템 확인 창에서 사용자가 직접 승인한다.
(() => {
  const CONVERSATION_API = '/api/dashboard/codi-agent/conversation';
  const OPEN = /\[열기:(앱:)?([^\]\n]{1,40})\]/g;

  /**
   * 코디 답 한 줄 → 조각 목록. 글은 {text}, [열기:키] 는 {target}, [열기:앱:이름] 은 점검한 앱 목록에 있을 때만 {pkg}.
   * 목록에 없는 앱 이름의 버튼 표시는 지운다.
   */
  function parts(line, apps) {
    const out = [];
    let last = 0;
    for (const match of String(line).matchAll(OPEN)) {
      if (match.index > last) out.push({ text: line.slice(last, match.index) });
      const name = match[2].trim();
      if (!match[1]) out.push({ target: name });
      else if (apps.has(name)) out.push({ pkg: apps.get(name) });
      last = match.index + match[0].length;
    }
    if (last < line.length) out.push({ text: line.slice(last) });
    return out;
  }

  /** 바이트 → 「1.5GB」「300MB」. */
  function size(bytes) {
    if (!(bytes >= 0)) return '확인 필요';
    const gb = bytes / 1024 ** 3;
    return gb >= 1 ? gb.toFixed(1) + 'GB' : Math.round(bytes / 1024 ** 2) + 'MB';
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { parts, size };
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id);
  const plugin = window.Capacitor?.Plugins?.CodiDeviceCheck;
  const ready = !!plugin && window.Capacitor?.isNativePlatform?.() && window.Capacitor?.isPluginAvailable?.('CodiDeviceCheck');
  const status = text => { $('pcStatus').textContent = text || ''; };
  let scan = null, waitingUsage = false, sending = false;
  const selected = new Set();

  if (!ready) {
    $('pcIntro').hidden = true;
    $('pcUnsupported').hidden = false;
    return;
  }

  const day = millis => (millis > 0 ? new Date(millis).toLocaleDateString('ko-KR') : '날짜 모름');
  const REASON = { BIG_VIDEO: '큰 동영상', BIG_IMAGE: '큰 사진', OLD_SCREENSHOT: '오래된 스크린샷' };

  function fact(list, term, value) {
    const dt = document.createElement('dt'); dt.textContent = term;
    const dd = document.createElement('dd'); dd.textContent = value;
    list.append(dt, dd);
  }

  async function run(askMedia) {
    status('휴대폰을 점검하고 있어요…');
    $('pcStart').disabled = true;
    try {
      scan = await plugin.scan({ media: askMedia });
    } catch (error) {
      status(error?.message || '휴대폰을 점검하지 못했어요.');
      $('pcStart').disabled = false;
      return;
    }
    $('pcStart').disabled = false;
    status(scan.mediaAccess || !askMedia ? '' : '사진·동영상 권한이 없어 그 항목은 건너뛰었어요.');
    showResult();
    showSend();
    showClean();
  }

  function showResult() {
    const facts = $('pcFacts'); facts.replaceChildren();
    const d = scan.device || {};
    fact(facts, '기기', `${d.manufacturer || ''} ${d.model || ''} · Android ${d.release || ''}${d.oneUi ? ' · One UI ' + d.oneUi : ''}`);
    if (scan.storage?.total > 0)
      fact(facts, '저장공간', `남은 공간 ${size(scan.storage.free)} / 전체 ${size(scan.storage.total)}`);
    if (scan.battery?.percent >= 0)
      fact(facts, '배터리', `${scan.battery.percent}%${scan.battery.charging ? ' · 충전 중' : ''}`);
    fact(facts, '홈 화면 앱', `${(scan.apps || []).length}개`);
    if (scan.mediaAccess) fact(facts, '정리 후보 사진·동영상', `${(scan.candidates || []).length}개`);
    if (scan.usageAccess) fact(facts, '30일 이상 안 쓴 앱', `${(scan.stale || []).length}개`);
    $('pcUsage').hidden = !!scan.usageAccess;
    $('pcUsageHelp').hidden = !!scan.usageAccess;
    $('pcResult').hidden = false;
  }

  function showSend() {
    $('pcSummary').textContent = scan.summary;
    $('pcSend').hidden = false;
    $('pcApprove').disabled = false;
  }

  function button(label, onClick, className = 'pc-small') {
    const b = document.createElement('button');
    b.type = 'button'; b.className = className; b.textContent = label;
    b.addEventListener('click', onClick);
    return b;
  }

  async function open(options) {
    try { await plugin.open(options); } catch (error) { status(error?.message || '그 화면을 열지 못했어요.'); }
  }

  function showClean() {
    selected.clear();
    const list = $('pcCandidates'); list.replaceChildren();
    for (const item of scan.candidates || []) {
      const li = document.createElement('li');
      const label = document.createElement('label');
      const box = document.createElement('input'); box.type = 'checkbox';
      box.addEventListener('change', () => { box.checked ? selected.add(item.id) : selected.delete(item.id); count(); });
      const text = document.createElement('span');
      text.textContent = `${REASON[item.reason] || '정리 후보'} · ${size(item.bytes)} · ${day(item.takenAt)}`;
      label.append(box, text);
      li.append(label, button('보기', () => plugin.preview({ id: item.id }).catch(e => status(e?.message))));
      list.append(li);
    }
    $('pcMediaBox').hidden = !(scan.candidates || []).length;
    const stale = $('pcStale'); stale.replaceChildren();
    for (const app of scan.stale || []) {
      const li = document.createElement('li');
      const name = document.createElement('span'); name.textContent = app.label;
      li.append(name, button('열기', () => open({ pkg: app.pkg })),
        button('제거', () => plugin.uninstall({ pkg: app.pkg }).catch(e => status(e?.message))));
      stale.append(li);
    }
    $('pcStaleBox').hidden = !(scan.stale || []).length;
    $('pcClean').hidden = false;
    count();
  }

  function count() {
    $('pcDelete').textContent = `선택한 ${selected.size}개 지우기`;
    $('pcDelete').disabled = selected.size === 0;
  }

  // 모델 답: 글은 글자로만 넣고(HTML로 바꾸지 않음), [열기:키]·[열기:앱:이름]만 버튼으로 바꾼다.
  function render(text) {
    const box = $('pcAnswerText'); box.replaceChildren();
    const apps = new Map((scan?.apps || []).map(app => [app.label, app.pkg]));
    for (const raw of String(text || '').split('\n')) {
      const heading = /^#{1,4}\s+/.test(raw);
      const line = raw.replace(/^#{1,4}\s+/, '').replace(/\*\*/g, '');
      const p = document.createElement(heading ? 'h3' : 'p');
      for (const part of parts(line, apps)) {
        if (part.text !== undefined) p.append(part.text);
        else if (part.pkg) p.append(button('열기', () => open({ pkg: part.pkg })));
        else p.append(button('열기', () => open({ target: part.target })));
      }
      if (p.textContent.trim() || p.querySelector('button')) box.append(p);
    }
    $('pcAnswer').hidden = false;
  }

  async function send() {
    if (sending || !scan) return;
    sending = true;
    $('pcApprove').disabled = true;
    status('코디가 분석하고 있어요. 1분쯤 걸릴 수 있어요…');
    try {
      const response = await fetch(CONVERSATION_API, {
        method: 'POST', credentials: 'same-origin', cache: 'no-store',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ requestId: crypto.randomUUID(), message: scan.summary })
      });
      if (response.status === 401) { location.replace('/?login=required&returnUrl=%2Fcodi%2Fphone-checkup'); return; }
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || (response.status === 409 ? '앞의 답변을 마친 뒤 다시 보내 주세요.' : '코디 답변을 받지 못했어요.'));
      status('');
      $('pcSend').hidden = true;
      render(body.message);
    } catch (error) {
      status(error?.message || '코디 답변을 받지 못했어요.');
      $('pcApprove').disabled = false;
    } finally {
      sending = false;
    }
  }

  $('pcStart').addEventListener('click', () => void run($('pcMedia').checked));
  $('pcApprove').addEventListener('click', () => void send());
  $('pcDecline').addEventListener('click', () => {
    $('pcSend').hidden = true;
    status('보내지 않았어요. 아래 정리 후보는 그대로 쓸 수 있어요.');
  });
  $('pcUsage').addEventListener('click', async () => {
    try { await plugin.openUsageAccess(); waitingUsage = true; } catch (error) { status(error?.message); }
  });
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState !== 'visible' || !waitingUsage) return;
    waitingUsage = false;
    void run(!!scan?.mediaAccess);
  });
  $('pcStorage').addEventListener('click', () => void open({ target: 'STORAGE' }));
  $('pcDelete').addEventListener('click', async () => {
    if (!selected.size) return;
    try {
      const result = await plugin.deleteMedia({ ids: [...selected] });
      if (result?.deleted) { status('지웠어요. 다시 점검합니다.'); await run(true); }
      else status('지우지 않았어요.');
    } catch (error) {
      status(error?.message || '지우지 못했어요.');
    }
  });

  // 대화에서 「내 휴대폰 점검해 줘」로 들어오면 바로 점검을 시작한다(사진·동영상 권한은 그때 묻는다).
  if (new URLSearchParams(location.search).get('start') === '1') void run(true);
})();
