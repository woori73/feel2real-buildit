/* F2R 학원 전용 코디(학생용, 2026-12-26 파일럿). 질문을 몰라도 버튼·사진으로 바로 쓰이게. */
(function () {
  const API = '/api/naesintest/app/codi';
  const MAX_TURNS = 6;

  const SC = {
    /** 휴대폰 사용 도와주기 단계(공식 설정 화면·링크로만 연결). */
    PHONE_STEPS: [
      { id: 'PHONE_HOME', title: '코디를 홈 화면에 추가', text: '안드로이드 크롬: ⋮ → 홈 화면에 추가. 아이폰 사파리: 공유(□↑) → 홈 화면에 추가.' },
      { id: 'PHONE_NOTIFY', title: '알림 켜기', text: '코디가 시험·숙제를 먼저 알려 줄 수 있게 알림을 허용해 줘.' },
      { id: 'PHONE_ASSISTANT', title: '비서 앱 설치·연결', text: '휴대폰 비서 앱과 함께 쓰면 일정·알람도 맡길 수 있어. 설치는 직접 눌러서 해.' },
      { id: 'PHONE_FOCUS', title: '공부할 때 방해 알림 줄이기', text: '안드로이드: 설정 → 알림 → 방해 금지. 아이폰: 설정 → 집중 모드 → 학습.' },
      { id: 'PHONE_CALENDAR', title: '캘린더에 시험 일정 넣기', text: '시험 날짜를 저장하면 캘린더 파일로 바로 넣을 수 있어.' }
    ],

    esc(s) {
      return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    },

    /** 시험까지 며칠? — AI 없이 바로 답한다. */
    examDaysText(callName, daysLeft, examTitle) {
      if (daysLeft == null) return null;
      const exam = examTitle || '시험';
      if (daysLeft === 0) return callName + ', 오늘이 ' + exam + '이야. 마지막으로 헷갈리는 것만 보자!';
      return callName + ', ' + exam + '까지 ' + daysLeft + '일 남았어(D-' + daysLeft + ').';
    },

    /** 캘린더에 넣을 하루 일정 파일(.ics). */
    ics(examTitle, isoDate, now) {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(isoDate || '')) return null;
      const day = isoDate.replace(/-/g, '');
      const next = new Date(isoDate + 'T00:00:00Z');
      next.setUTCDate(next.getUTCDate() + 1);
      const end = next.toISOString().slice(0, 10).replace(/-/g, '');
      const stamp = (now || new Date()).toISOString().replace(/[-:]/g, '').replace(/\.\d+Z$/, 'Z');
      const title = String(examTitle || '시험').replace(/[\r\n,;\\]/g, ' ');
      return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//F2R//student-codi//KO', 'BEGIN:VEVENT',
        'UID:exam-' + day + '@f2r-student-codi', 'DTSTAMP:' + stamp, 'DTSTART;VALUE=DATE:' + day,
        'DTEND;VALUE=DATE:' + end, 'SUMMARY:' + title, 'BEGIN:VALARM', 'TRIGGER:-P1D', 'ACTION:DISPLAY',
        'DESCRIPTION:' + title + ' 하루 전', 'END:VALARM', 'END:VEVENT', 'END:VCALENDAR'].join('\r\n');
    },

    /** 시각이 있는 일정 파일(.ics, 기기 시간 그대로). when: yyyy-MM-ddTHH:mm, minutes: 길이(분). */
    eventIcs(title, when, minutes, now) {
      const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(when || '');
      if (!m) return null;
      const start = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]));
      const end = new Date(start.getTime() + (Number(minutes) > 0 ? Number(minutes) : 60) * 60000);
      const local = d => d.toISOString().slice(0, 16).replace(/[-:]/g, '') + '00';
      const stamp = (now || new Date()).toISOString().replace(/[-:]/g, '').replace(/\.\d+Z$/, 'Z');
      const name = String(title || '일정').replace(/[\r\n,;\\]/g, ' ');
      return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//F2R//student-codi//KO', 'BEGIN:VEVENT',
        'UID:event-' + local(start) + '@f2r-student-codi', 'DTSTAMP:' + stamp, 'DTSTART:' + local(start),
        'DTEND:' + local(end), 'SUMMARY:' + name, 'END:VEVENT', 'END:VCALENDAR'].join('\r\n');
    },

    /** 카드 링크는 같은 사이트 주소(/…) 또는 https만 연다. */
    safeUrl(url) {
      return typeof url === 'string' && (/^\/(?![/\\])/.test(url) || /^https:\/\/[^\s/@]+(\/|$)/.test(url));
    },

    /**
     * 학생 도구 카드(STUDENT_LINKS·PHONE_ACTION) → 버튼. 원장 코디 카드와 같은 규칙: 서버는 실행하지 않고, 학생이 버튼을 눌러야 열리거나 보내진다.
     * kind: link(주소 열기) · intent(코디 앱이 기본 앱을 엶) · ics(일정 파일) · share(공유로 보내기 — 누르는 것이 승인) · none(안내만).
     */
    cardButtons(card, intents) {
      if (!card) return [];
      if (card.type === 'STUDENT_LINKS') {
        return (card.links || []).filter(l => SC.safeUrl(l.url)).map(l => ({ kind: 'link', label: l.label, url: l.url }));
      }
      if (card.type !== 'PHONE_ACTION' || !card.phone || !card.phone.app) return [];
      const p = card.phone;
      if (p.app === 'LINK' || p.app === 'OPEN_APP') {
        return SC.safeUrl(p.url) ? [{ kind: 'link', label: p.app === 'LINK' ? '링크 열기' : '열기', url: p.url }] : [];
      }
      if (p.app === 'MAP') return [{ kind: 'link', label: '지도에서 찾기', url: 'https://map.naver.com/p/search/' + encodeURIComponent(p.target || '') }];
      if (p.app === 'YOUTUBE') return [{ kind: 'link', label: '유튜브에서 찾기', url: 'https://m.youtube.com/results?search_query=' + encodeURIComponent(p.target || '') }];
      if (['ALARM', 'TIMER', 'CALENDAR', 'NAVIGATE', 'PHONE', 'SMS', 'EMAIL'].includes(p.app)) {
        if (intents) return [{ kind: 'intent', label: '휴대폰에서 직접 실행' }];
        if (p.app === 'CALENDAR') return [{ kind: 'ics', label: '캘린더에 넣기' }];
        if (p.app === 'SMS' || p.app === 'EMAIL') return [{ kind: 'share', label: '공유로 보내기', text: p.message || '' }];
        return [{ kind: 'none', label: p.app === 'ALARM' || p.app === 'TIMER' ? '시계 앱에서 직접 맞춰 줘' : '휴대폰에서 직접 열어 줘' }];
      }
      return [{ kind: 'share', label: p.action === 'DELEGATE' ? '비서 앱에 맡기기(공유)' : '공유로 보내기', text: p.message || p.target || '' }];
    },

    /** 최근 대화만 남긴다(서버는 대화를 저장하지 않음). */
    trimHistory(history) {
      return history.slice(Math.max(0, history.length - MAX_TURNS));
    },

    /** 오류 응답 → 학생에게 보일 짧은 안내. */
    failureText(status) {
      if (status === 429) return '오늘은 여기까지! 내일 아침에 다시 채워져.';
      if (status === 401) return '초대 링크로 다시 들어와 줘.';
      if (status === 503) return '코디가 아직 준비 중이야. 원장님께 알려 줘.';
      if (status === 0) return '인터넷 연결이 잠깐 끊겼어.';
      return '잠깐 문제가 생겼어.';
    }
  };

  if (typeof module !== 'undefined' && module.exports) { module.exports = SC; return; }

  const $ = id => document.getElementById(id);
  let home = null;
  let history = [];
  let lastAction = null;
  let deferredInstall = null;
  let pendingRating = null;

  async function call(path, options) {
    let res;
    try {
      res = await fetch(API + path, Object.assign({ credentials: 'same-origin' }, options || {}));
    } catch (e) {
      const err = new Error(SC.failureText(0)); err.status = 0; throw err;
    }
    if (!res.ok) {
      let msg = SC.failureText(res.status);
      try {
        const raw = await res.text();
        let body = null;
        try { body = JSON.parse(raw); } catch (e) { body = null; }
        if (body && body.message) msg = body.message;
        else if (!body && raw && raw.length < 120 && !raw.includes('<')) msg = raw;
      } catch (e) { /* 안내는 기본 문구로 */ }
      const err = new Error(msg); err.status = res.status; throw err;
    }
    return res.status === 204 ? null : res.json();
  }

  function json(method, body) {
    return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
  }

  function status(text, retry) {
    $('scStatus').hidden = !text;
    $('scStatusText').textContent = text || '';
    $('scRetry').hidden = !retry;
    lastAction = retry || null;
  }

  function report(feature, outcome, latencyMs) {
    // 사용 기록은 실패해도 화면을 막지 않는다.
    call('/events', json('POST', { feature, outcome, latencyMs: latencyMs || 0 })).catch(() => {});
  }

  function addLog(who, text) {
    const li = document.createElement('li');
    li.className = 'sc-msg is-' + who;
    li.textContent = text;
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
    return li;
  }

  async function ask(feature, text, photo) {
    const started = Date.now();
    const label = { CHIP_TODAY: '오늘 할 공부', CHIP_PERFORMANCE: '수행평가 도와줘', CHIP_WEAK: '약점 3문제', PHOTO_SOLVE: '📷 사진 풀이' }[feature];
    addLog('me', label || text);
    const wait = addLog('codi', '생각하는 중…');
    const form = new FormData();
    form.append('feature', feature);
    if (text) form.append('text', text);
    SC.trimHistory(history).forEach(t => { form.append('q', t.q); form.append('a', t.a); });
    if (photo) form.append('photo', photo);
    status('');
    try {
      const answer = await call('/ask', { method: 'POST', body: form });
      wait.textContent = answer.text;
      (answer.cards || []).forEach(addToolCard);
      history.push({ q: label || text, a: answer.text });
      showLimit(answer.usedToday, answer.dailyLimit);
    } catch (e) {
      wait.remove();
      if (e.status === 0) report(feature, 'FAIL', Date.now() - started);
      status(e.message, e.status === 429 ? null : () => ask(feature, text, photo));
    }
  }

  // 학생 도구 카드(내 모의고사·학습 자료 링크, 휴대폰 카드). 저장하지 않고 방금 받은 답에만 붙는다.
  function intentsReady() {
    const native = window.Capacitor;
    return !!(native && native.isNativePlatform && native.isNativePlatform() && native.isPluginAvailable
      && native.isPluginAvailable('CodiIntents'));
  }

  function addToolCard(card) {
    const buttons = SC.cardButtons(card, intentsReady());
    if (!buttons.length && card.type !== 'PHONE_ACTION') return;
    const li = document.createElement('li');
    li.className = 'sc-msg is-codi sc-tool';
    const summary = document.createElement('p');
    summary.textContent = card.summary || '';
    li.appendChild(summary);
    const row = document.createElement('div');
    row.className = 'sc-row sc-tool-actions';
    buttons.forEach(b => {
      if (b.kind === 'none') {
        const hint = document.createElement('span');
        hint.className = 'na-meta';
        hint.textContent = b.label;
        row.appendChild(hint);
        return;
      }
      if (b.kind === 'link') {
        const a = document.createElement('a');
        a.className = 'na-btn is-line sc-small';
        a.href = b.url;
        if (/^https:/.test(b.url)) { a.target = '_blank'; a.rel = 'noopener noreferrer'; }
        a.textContent = b.label;
        a.addEventListener('click', () => report('PHONE_ACTION_RUN', 'OK'));
        row.appendChild(a);
        return;
      }
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'na-btn sc-small';
      btn.textContent = b.label;
      btn.addEventListener('click', () => runToolButton(card, b));
      row.appendChild(btn);
    });
    li.appendChild(row);
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
  }

  async function runToolButton(card, b) {
    const p = card.phone || {};
    try {
      if (b.kind === 'intent') {
        const r = await window.Capacitor.Plugins.CodiIntents.open({ app: p.app, action: p.action, target: p.target || '',
          message: p.message || '', when: p.when || '', minutes: p.minutes || '', subject: p.subject || '' });
        if (r && r.opened === false) status(r.message || '');
      } else if (b.kind === 'ics') {
        const file = SC.eventIcs(p.target, p.when, p.minutes);
        if (!file) { status('일정 날짜를 확인하지 못했어.'); return; }
        const a = document.createElement('a');
        a.href = URL.createObjectURL(new Blob([file], { type: 'text/calendar' }));
        a.download = 'codi-event.ics';
        a.click();
      } else if (b.kind === 'share') {
        if (!navigator.share) { status('이 브라우저에서는 공유창을 열 수 없어. 문장을 길게 눌러 복사해 줘.'); return; }
        await navigator.share({ text: b.text });
      }
      report('PHONE_ACTION_RUN', 'OK');
    } catch (e) {
      if (e && e.name !== 'AbortError') status('휴대폰에서 열지 못했어. 다시 눌러 줘.');
    }
  }

  function showLimit(used, max) {
    if (max) $('scLimit').textContent = '오늘 ' + used + ' / ' + max + '번 썼어 (재원생 무료)';
  }

  function renderCards(cards) {
    const ul = $('scCards');
    ul.innerHTML = '';
    let hidden = [];
    try { hidden = JSON.parse(sessionStorage.getItem('scHidden') || '[]'); } catch (e) { hidden = []; }
    (cards || []).filter(c => !hidden.includes(c.kind)).forEach(c => {
      const li = document.createElement('li');
      li.className = 'na-card sc-card';
      li.innerHTML = '<div class="sc-row"><b>' + SC.esc(c.title) + '</b>'
        + '<button type="button" class="sc-x" aria-label="이 카드 숨기기">×</button></div>'
        + '<p>' + SC.esc(c.body) + '</p>'
        + (c.action ? '<button type="button" class="na-btn sc-small">' + SC.esc(c.action.label) + '</button>' : '');
      li.querySelector('.sc-x').addEventListener('click', () => {
        hidden.push(c.kind);
        try { sessionStorage.setItem('scHidden', JSON.stringify(hidden)); } catch (e) { /* 저장 못 해도 숨김 */ }
        li.remove();
        report('BRIEF_HIDE', 'OK');
      });
      const go = li.querySelector('.na-btn');
      if (go) go.addEventListener('click', () => { report('BRIEF_OPEN', 'OK'); runFeature(c.action.feature); });
      ul.appendChild(li);
    });
  }

  function runFeature(feature) {
    if (feature === 'PHOTO_SOLVE') { $('scPhoto').click(); return; }
    if (feature === 'CHIP_EXAM_DAYS') { examDays(); return; }
    ask(feature);
  }

  function examDays() {
    const text = SC.examDaysText(home.callName, home.daysLeft, home.examTitle);
    if (text) {
      addLog('me', '시험까지 며칠?');
      addLog('codi', text);
      report('CHIP_EXAM_DAYS', 'OK');
    } else {
      $('scExamForm').hidden = false;
      $('scExamDate').focus();
    }
  }

  function renderSteps() {
    const ol = $('scSteps');
    ol.innerHTML = '';
    let done = [];
    try { done = JSON.parse(localStorage.getItem('scPhoneDone') || '[]'); } catch (e) { done = []; }
    SC.PHONE_STEPS.forEach(step => {
      const li = document.createElement('li');
      li.className = done.includes(step.id) ? 'is-done' : '';
      li.innerHTML = '<b>' + SC.esc(step.title) + '</b><p>' + SC.esc(step.text) + '</p>'
        + '<div class="sc-row"><button type="button" class="na-btn sc-small">열기</button>'
        + '<button type="button" class="na-link">다 했어</button></div>';
      li.querySelector('.na-btn').addEventListener('click', () => openStep(step.id));
      li.querySelector('.na-link').addEventListener('click', () => {
        if (!done.includes(step.id)) done.push(step.id);
        try { localStorage.setItem('scPhoneDone', JSON.stringify(done)); } catch (e) { /* 표시만 */ }
        li.className = 'is-done';
        report(step.id, 'OK');
      });
      ol.appendChild(li);
    });
  }

  async function openStep(id) {
    if (id === 'PHONE_HOME' && deferredInstall) { deferredInstall.prompt(); deferredInstall = null; return; }
    if (id === 'PHONE_NOTIFY' && 'Notification' in window) { await Notification.requestPermission(); return; }
    if (id === 'PHONE_FOCUS' && /Android/i.test(navigator.userAgent)) {
      location.href = 'intent:#Intent;action=android.settings.ZEN_MODE_SETTINGS;end';
      return;
    }
    if (id === 'PHONE_CALENDAR') {
      const file = SC.ics(home.examTitle, home.examDate);
      if (!file) { $('scExamForm').hidden = false; status('시험 날짜를 먼저 저장해 줘.'); return; }
      const a = document.createElement('a');
      a.href = URL.createObjectURL(new Blob([file], { type: 'text/calendar' }));
      a.download = 'exam.ics';
      a.click();
      return;
    }
    if (id === 'PHONE_ASSISTANT') {
      // TODO(#1640): CodiAssistantCatalog가 main에 들어오면 home.assistants의 「설치하기」 링크를 여기서 연다.
      status((home.assistants || []).length ? '' : '비서 앱 목록은 곧 열려요. 원장님 안내를 기다려 줘.');
      return;
    }
    status('위 안내대로 휴대폰 설정에서 해 줘.');
  }

  function renderMake() {
    $('scIdeaNotice').textContent = home.ideaNotice || '';
    $('scNick').value = home.nickname || '';
    $('scCredit').checked = !!home.creditOk;
    $('scBeta').checked = !!home.betaOk;
    $('scPromo').checked = !!home.promoOk;
    const votes = $('scVotes');
    votes.innerHTML = '';
    (home.candidates || []).forEach(c => {
      const li = document.createElement('li');
      li.innerHTML = '<span>' + c.priority + '. ' + SC.esc(c.title) + '</span><button type="button" class="na-btn is-line sc-small">한 표</button>';
      li.querySelector('button').addEventListener('click', async e => {
        try { await call('/votes', json('POST', { candidateKey: c.key })); e.target.textContent = '투표함'; e.target.disabled = true; }
        catch (err) { status(err.message); }
      });
      votes.appendChild(li);
    });
    if (!votes.children.length) votes.innerHTML = '<li class="sc-empty">이번 주 후보는 쓰는 기록이 쌓이면 생겨.</li>';
  }

  async function loadMine() {
    try {
      const list = await call('/contributions');
      $('scMine').innerHTML = list.length ? list.map(m => '<li>' + SC.esc(m.summary) + ' · '
        + (m.status === 'REFLECTED' ? '반영됨 ' + SC.esc(m.reflectedOn || '') + (m.releaseRef ? ' (' + SC.esc(m.releaseRef) + ')' : '')
          : m.adopted ? '채택됨' : m.status === 'DECLINED' ? '보류' : '검토 중') + '</li>').join('')
        : '<li class="sc-empty">아직 없어. 첫 제안을 보내 줘!</li>';
    } catch (e) { /* 목록만 못 보임 */ }
  }

  function render() {
    $('scHello').textContent = home.callName + '의 공부 비서';
    $('scUsageNotice').textContent = home.usageNotice || '';
    $('scFootNotice').textContent = home.usageNotice || '';
    $('scConsent').hidden = home.consented;
    $('scHome').hidden = !home.consented;
    if (!home.consented) return;
    renderCards(home.cards);
    showLimit(home.usedToday, home.dailyLimit);
    $('scExamTitle').value = home.examTitle || '';
    $('scExamDate').value = home.examDate || '';
    renderSteps();
    renderMake();
    Object.entries(home.credits || {}).forEach(([feature, text]) => {
      const chip = document.querySelector('[data-feature="' + feature + '"]');
      if (chip && !chip.querySelector('.sc-credit')) chip.insertAdjacentHTML('beforeend', '<small class="sc-credit">' + SC.esc(text) + '</small>');
    });
  }

  async function load() {
    try {
      home = await call('/home');
      render();
      if (home.consented) report('HOME', 'OK');
    } catch (e) {
      status(e.status === 401 ? '원장님이 보낸 초대 링크로 다시 들어와 줘.' : e.message, e.status === 401 ? null : load);
    }
  }

  function wire() {
    window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); deferredInstall = e; });
    $('scRetry').addEventListener('click', () => { const again = lastAction; status(''); if (again) again(); });
    document.querySelectorAll('input[name="scAge"]').forEach(r => r.addEventListener('change', () => {
      $('scGuardianRow').hidden = r.value !== 'under14' || !r.checked;
    }));
    $('scConsentBtn').addEventListener('click', async () => {
      const age = document.querySelector('input[name="scAge"]:checked');
      if (!age) { status('나이를 골라 줘.'); return; }
      try {
        home = await call('/consent', json('POST', { age14Plus: age.value === '14plus', guardianConfirmed: $('scGuardian').checked }));
        status('');
        render();
      } catch (e) { status(e.message); }
    });
    document.querySelectorAll('[data-feature]').forEach(b => b.addEventListener('click', () => runFeature(b.dataset.feature)));
    let photoOpened = 0;
    document.querySelector('label[for="scPhoto"]').addEventListener('click', () => { photoOpened = Date.now(); });
    $('scPhoto').addEventListener('change', e => {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (file) ask('PHOTO_SOLVE', null, file);
    });
    $('scPhoto').addEventListener('cancel', () => report('PHOTO_SOLVE', 'ABANDON', Date.now() - photoOpened));
    $('scAskForm').addEventListener('submit', e => {
      e.preventDefault();
      const text = $('scText').value.trim();
      if (!text) return;
      $('scText').value = '';
      ask($('scText').dataset.voice ? 'ASK_VOICE' : 'ASK_TYPED', text);
      delete $('scText').dataset.voice;
    });
    const Speech = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (Speech) {
      $('scMic').hidden = false;
      $('scMic').addEventListener('click', () => {
        const rec = new Speech();
        rec.lang = 'ko-KR';
        rec.onresult = ev => { $('scText').value = ev.results[0][0].transcript; $('scText').dataset.voice = '1'; $('scAskForm').requestSubmit(); };
        rec.onerror = () => status('말을 잘 못 들었어. 다시 눌러 줘.');
        rec.start();
      });
    }
    $('scExamForm').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        home = await call('/profile', json('PUT', profileBody({ examTitle: $('scExamTitle').value, examDate: $('scExamDate').value })));
        $('scExamForm').hidden = true;
        render();
        examDays();
      } catch (err) { status(err.message); }
    });
    $('scHandoff').addEventListener('click', async () => {
      try {
        const brief = await call('/handoff');
        $('scHandoffText').textContent = brief.text;
        $('scHandoffBox').hidden = false;
      } catch (e) { status(e.message, () => $('scHandoff').click()); }
    });
    $('scHandoffNo').addEventListener('click', () => { $('scHandoffBox').hidden = true; report('HANDOFF', 'ABANDON'); });
    $('scHandoffOk').addEventListener('click', async () => {
      const text = $('scHandoffText').textContent;
      try {
        if (navigator.share) await navigator.share({ text });
        else await navigator.clipboard.writeText(text);
        $('scHandoffBox').hidden = true;
        report('HANDOFF', 'OK');
        status(navigator.share ? '' : '복사했어. 비서 앱에 붙여 넣어 줘.');
      } catch (e) { report('HANDOFF', 'ABANDON'); }
    });
    document.querySelectorAll('[data-rating]').forEach(b => b.addEventListener('click', () => {
      pendingRating = Number(b.dataset.rating);
      document.querySelectorAll('[data-rating]').forEach(x => x.setAttribute('aria-pressed', String(x === b)));
    }));
    $('scIdeaForm').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        await call('/ideas', json('POST', { kind: $('scIdeaKind').value, text: $('scIdeaText').value, rating: pendingRating }));
        $('scIdeaText').value = '';
        pendingRating = null;
        status('고마워! 원장님이 보고 반영하면 「내가 한 기여」에 떠.');
        loadMine();
      } catch (err) { status(err.message); }
    });
    $('scMake').addEventListener('toggle', () => { if ($('scMake').open) loadMine(); });
    $('scSaveSettings').addEventListener('click', async () => {
      try { home = await call('/profile', json('PUT', profileBody({}))); render(); status('저장했어.'); }
      catch (e) { status(e.message); }
    });
    $('scDelete').addEventListener('click', async () => {
      if (!confirm('내 사용 기록과 제안을 지울까? 학원 통계 숫자는 남아.')) return;
      try { await call('/records', { method: 'DELETE' }); status('지웠어.'); loadMine(); } catch (e) { status(e.message); }
    });
    document.querySelector('[data-feature-link]').addEventListener('click', () => report('EXAM_APP', 'OK'));
  }

  function profileBody(over) {
    return Object.assign({
      nickname: $('scNick').value, creditOk: $('scCredit').checked, betaOk: $('scBeta').checked, promoOk: $('scPromo').checked,
      examTitle: home.examTitle, examDate: home.examDate
    }, over);
  }

  document.addEventListener('DOMContentLoaded', () => { wire(); load(); });
})();
