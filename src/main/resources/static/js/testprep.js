(function () {
  'use strict';
  const TP = window.TP = { user: null };

  TP.esc = function (v) {
    return String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));
  };

  TP.api = async function (url, opts) {
    opts = opts || {};
    const res = await fetch(url, Object.assign({
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }
    }, opts));
    if (res.status === 401 && TP.isApp()) { location.href = '/student'; throw new Error('학원에서 받은 링크를 다시 눌러 주세요.'); }
    if (res.status === 401 && url !== '/api/auth/me') { TP.openLoginModal(); throw Object.assign(new Error('login required'), { status: 401 }); }
    if (!res.ok) {
      let msg = res.statusText;
      try { const j = await res.json(); msg = j.message || msg; } catch (e) { /* ignore */ }
      const err = new Error(msg);
      err.status = res.status;
      throw err;
    }
    if (res.status === 204) return null;
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  };

  // 푸는 중에 서버를 새로 올려도(1~2분) 답 저장·제출이 이어지게, 서버가 돌아올 때까지 같은 요청을 다시 보낸다(원장 2026-12-29).
  // 저장(PUT)과 제출은 여러 번 가도 결과가 같다. 서버가 분명히 거절한 답(4xx·500)은 바로 알린다. 5분이 지나면 원래 오류를 돌려준다.
  TP.untilServed = async function (send, wait) {
    const pause = wait || (() => new Promise(r => setTimeout(r, 3000)));
    let waiting = false;
    try {
      for (let left = 100; ; left--) {
        try { return await send(); } catch (e) {
          if ((e.status && ![502, 503, 504].includes(e.status)) || left <= 0) throw e;
          if (!waiting) { waiting = true; TP.waitNote(1); }
          await pause();
        }
      }
    } finally { if (waiting) TP.waitNote(-1); }
  };

  // 다시 보내는 동안의 안내 한 줄. 이때 화면을 닫으면 답이 빠질 수 있어 브라우저가 한 번 묻는다.
  let waits = 0;
  const askBeforeLeave = e => { e.preventDefault(); e.returnValue = ''; };
  TP.waitNote = function (change) {
    const before = waits;
    waits += change;
    if (before === 0 && waits === 1) {
      const note = document.createElement('div');
      note.id = 'tp-wait-note';
      note.setAttribute('role', 'status');
      note.style.cssText = 'position:fixed;left:50%;bottom:76px;transform:translateX(-50%);z-index:9999;max-width:92vw;padding:12px 18px;border-radius:10px;background:#0f2a4a;color:#fff;font:600 15px sans-serif;text-align:center;pointer-events:none';
      note.textContent = '계속 푸세요. 서버가 잠깐 쉬는 중이라 답은 곧 저절로 저장됩니다.';
      document.body.appendChild(note);
      window.addEventListener('beforeunload', askBeforeLeave);
    } else if (before === 1 && waits === 0) {
      const note = document.getElementById('tp-wait-note');
      if (note) note.remove();
      window.removeEventListener('beforeunload', askBeforeLeave);
    }
  };

  TP.loadMe = async function () {
    if (TP.isApp()) return null; // 재원생 앱은 회원 로그인 대신 접속 코드를 쓴다
    try {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
      TP.user = res.ok ? await res.json() : null;
    } catch (e) { TP.user = null; }
    TP.renderAuth();
    return TP.user;
  };

  TP.renderAuth = function () {
    const slot = document.getElementById('tp-auth');
    if (!slot) return;
    if (TP.user) {
      slot.innerHTML = '<span class="who">' + TP.esc(TP.user.loginId) + '</span>'
        + '<a class="btn btn-ghost btn-sm" href="/testprep/scores">My Scores</a>'
        + '<button class="btn btn-ghost btn-sm" type="button" data-tp-logout>Logout</button>';
      slot.querySelector('[data-tp-logout]').addEventListener('click', async () => {
        // feel2real과 세션을 공유 — TestPrep 로그아웃은 Feel2Real에서도 로그아웃된다.
        if (!confirm('TestPrep uses your Feel2Real account. Logging out here signs you out of Feel2Real too. Continue?\n\nTestPrep은 Feel2Real 계정을 사용합니다. 여기서 로그아웃하면 Feel2Real에서도 로그아웃됩니다. 계속할까요?')) return;
        await fetch('/api/auth/logout', { method: 'POST', credentials: 'same-origin' });
        location.href = '/';
      });
    } else {
      slot.innerHTML = '<button class="btn btn-ghost btn-sm" type="button" data-tp-login>Login</button>';
      slot.querySelector('[data-tp-login]').addEventListener('click', () => TP.openLoginModal());
    }
  };

  // 비동기 작업을 호출 순서대로 하나씩 실행하고, 호출자는 "앞선 작업까지 모두 끝난 뒤"에 resolve되는 Promise를 받는다.
  // 답안 자동저장(PUT)이 진행 중일 때 제출(POST)이 먼저 서버에 닿아 같은 (응시, 문항) 행을 동시에 INSERT하는 경쟁을 막는다.
  TP.serialize = function (fn) {
    let tail = Promise.resolve();
    return function () {
      const args = arguments;
      tail = tail.then(() => fn.apply(null, args), () => fn.apply(null, args));
      return tail;
    };
  };

  // 일반 회원은 종류(iBT·어휘·SAT·TOEIC)마다 첫 세트만 푼다(서버 TestPrepService가 403으로 막는다).
  // 목록은 올라온 순서(exam_id)대로 오므로 첫 줄이 첫 세트다. full = 전 세트 이용자(재원생·관리자).
  TP.isLockedSet = function (index, full, numberedFirst) {
    return !full && index > 0 && !numberedFirst;
  };

  // 목록의 시작 단추. 잠긴 세트는 누르기 전에 알 수 있게 「재원생 전용」 표시로 바꾼다.
  TP.startButtonHtml = function (exam, index, full) {
    if (TP.isLockedSet(index, full, exam.numberedFirstSet)) {
      return '<span class="btn btn-locked" title="첫 세트는 회원 누구나, 다른 세트는 재원생과 관리자만 풉니다.">Enrolled students only<span class="ko">재원생 전용</span></span>';
    }
    return '<button class="btn btn-primary" data-start="' + TP.esc(exam.examCode) + '">Start</button>';
  };

  // 시험 종류 → 위 메뉴에서 선택해 보일 항목(href). 시험 화면은 한 템플릿을 같이 쓰므로 종류에 맞게 고른다.
  TP.navHref = function (kind) {
    return { TOEIC: '/testprep/toeic', VOCAB: '/testprep/vocab', SAT: '/testprep/sat', AP: '/testprep/sat' }[kind] || '/testprep/practice';
  };

  // 위 메뉴의 선택 표시를 href 항목으로 옮긴다.
  TP.markNav = function (doc, href) {
    const links = doc.querySelectorAll ? doc.querySelectorAll('.tp-menu a') : [];
    links.forEach(a => { if (a.getAttribute('href') === href) a.classList.add('active'); else a.classList.remove('active'); });
    if (href !== '/testprep/sat') return;
    // SAT·AP 화면에서는 iBT·토익 메뉴를 빼고 SAT·AP 모습으로 보인다(원장 2026-12-29: SAT를 iBT와 따로).
    links.forEach(a => { if (!['/', '/testprep/sat', '/testprep/scores', '/testprep/learning'].includes(a.getAttribute('href'))) a.hidden = true; });
    const brand = doc.querySelector && doc.querySelector('.tp-nav .tp-brand');
    if (brand) { brand.setAttribute('href', '/testprep/sat'); brand.innerHTML = '<span class="mark">F2R</span> SAT · AP'; brand.closest('.tp-nav').classList.add('sat-nav'); }
  };

  // 재원생 앱(/naesintest/app/tp-run·sat-run·tp-review)에서 연 화면은 <body data-tp-app>로 표시한다(2026-11-24).
  // 앱 화면은 응시 API를 /api/naesintest/app/attempts로, 돌아갈 곳을 앱 첫 화면(/naesintest/app)으로 쓴다.
  TP.isApp = function () {
    return typeof document !== 'undefined' && !!document.body && !!document.body.hasAttribute && document.body.hasAttribute('data-tp-app');
  };
  TP.attemptsApi = function () {
    return TP.isApp() ? '/api/naesintest/app/attempts' : '/api/testprep/attempts';
  };
  // 앱이 아니면 그 화면의 원래 목록(fallback)으로, 앱이면 앱 첫 화면으로.
  TP.homeUrl = function (fallback) {
    return TP.isApp() ? '/student' : fallback;
  };

  // 응시 화면 주소: SAT은 전용 시험 화면(/testprep/sat/run), 그 밖은 기존 화면(/testprep/run). 앱이면 앱 안의 같은 화면.
  TP.runUrl = function (kind, attemptId) {
    const app = TP.isApp();
    const base = kind === 'SAT' ? (app ? '/naesintest/app/sat-run' : '/testprep/sat/run') : (app ? '/naesintest/app/tp-run' : '/testprep/run');
    return base + '?attempt=' + encodeURIComponent(attemptId);
  };
  // 해설 맨 위 「쓰기·말하기 점수 보기」: 채점받는 문항으로 바로 간다(틀린 문항 이동 막대에는 이 문항들이 없다).
  TP.openJumpHtml = function (items) {
    const open = (items || []).filter(it => it.ai);
    if (!open.length) return '';
    const NAMES = { WRITE_EMAIL: '이메일 쓰기', WRITE_DISCUSSION: '토론 글쓰기', SPEAK_REPEAT: '따라 말하기', SPEAK_INTERVIEW: '인터뷰',
      AP_LANG_SYNTHESIS: '자료 종합', AP_LANG_RHETORICAL: '수사 분석', AP_LANG_ARGUMENT: '논증' };
    const first = TP.isEssay(open[0].taskType) ? '에세이' : TP.isFrq(open[0].taskType) ? '서술형' : '쓰기·말하기';
    return '<div class="open-jump"><strong>' + first + ' 점수 보기</strong>' + open.map(it => '<button type="button" class="btn btn-outline btn-sm" data-open-jump="' + TP.esc(it.questionId) + '">'
      + TP.esc(it.orderNo) + '번 ' + TP.esc(NAMES[it.taskType] || '') + '</button>').join('') + '</div>';
  };

  /** 그 문항으로 바로 간다. 화면이 아직 그려지는 중이면 자리가 밀리므로 잠시 뒤 두 번 더 맞춘다(그 사이 사람이 움직이면 그만둔다). */
  TP.jumpTo = function (card, later) {
    const wait = later || setTimeout;
    let moved = false;
    const stop = () => { moved = true; };
    ['wheel', 'touchmove', 'keydown'].forEach(k => window.addEventListener(k, stop, { once: true, passive: true }));
    const go = () => { if (!moved) card.scrollIntoView({ block: 'start', behavior: 'instant' }); };
    go();
    wait(go, 500);
    wait(go, 1500);
  };

  // 예전 해설 앞머리의 「자동 채점 없음(…)」은 이제 맞지 않아 보여 주지 않는다.
  TP.withoutManualNote = function (text) {
    return String(text || '').replace(/^자동 채점 없음\([^)]*\)\.?\s*/, '');
  };

  // 말하기·쓰기 예상 점수와 첨삭. ai: { status, score, heard, why, good[], fix[{from,to,why}], next }
  /** 값이 드는 회원에게는 누르기 전에 단추에서 값을 보여 준다. */
  TP.rewriteLabel = w => '다시 채점받기' + (w && w.rewrite ? ' (' + w.rewrite + '포인트)' : '');

  // 항목별로 채점하는 AP 과목의 공식 형식: 객관식 수·시간(분), 서술형 수·시간(분). 영어(에세이 세 편)는 여기에 없다.
  const AP_FORMATS = {
    MICRO: { mc: 60, mcMin: 70, frq: 3, frqMin: 60 }, MACRO: { mc: 60, mcMin: 70, frq: 3, frqMin: 60 },
    CALCAB: { mc: 42, mcMin: 100, frq: 6, frqMin: 90 }, CALCBC: { mc: 42, mcMin: 100, frq: 6, frqMin: 90 },
    STAT: { mc: 42, mcMin: 90, frq: 4, frqMin: 90 }, PSYCH: { mc: 75, mcMin: 90, frq: 2, frqMin: 70 },
    CHEM: { mc: 60, mcMin: 90, frq: 7, frqMin: 105 }, PHYS1: { mc: 42, mcMin: 85, frq: 4, frqMin: 95 },
  };
  /** 유형(AP_CALCAB_MC)이나 시험 코드(TP-AP-CALCAB-01)로 형식을 찾는다. */
  TP.apFormat = name => AP_FORMATS[(/^(?:TP-)?AP[-_]([A-Z0-9]+)/.exec(name || '') || [])[1]] || null;
  // AP 미적분: 객관식 30~42번과 서술형 1·2번(43·44)만 계산기를 쓴다.
  TP.isCalc = taskType => /^AP_CALC(AB|BC)_/.test(taskType || '');
  TP.calcNote = q => !TP.isCalc(q.taskType) ? '' : q.orderNo >= 30 && q.orderNo <= 44 ? ' · 계산기 사용' : ' · 계산기 없이';
  /** 심리학 서술형 자료에서 소제목(Source 1, Method 등)만 있는 줄을 굵게 보인다. 이미 안전하게 바꾼 HTML을 받는다. */
  TP.sourceHeads = html => html.replace(/(^|\n|>)(Source \d|Introduction|Participants|Method|Results and Discussion)(?=\n|<|$)/g, '$1<strong class="src-head">$2</strong>');
  TP.isFrq = taskType => /^AP_[A-Z0-9]+_FRQ$/.test(taskType || '');
  TP.isEssay = taskType => /^AP_\w+_(SYNTHESIS|RHETORICAL|ARGUMENT)$/.test(taskType || '');

  TP.aiScoreHtml = function (ai, canRewrite, taskType) {
    if (!ai) return '';
    if (ai.status === 'PENDING') return '<div class="ai-score is-wait" role="status">채점 중입니다. 끝나면 여기에 바로 나타납니다.</div>';
    if (ai.status !== 'DONE') return '<div class="ai-score is-wait">채점하지 못했습니다. 1분 뒤 이 화면을 다시 열면 다시 채점합니다.</div>';
    const e = TP.esc;
    const list = (title, items) => items.length ? '<h4>' + title + '</h4><ul>' + items.join('') + '</ul>' : '';
    return '<div class="ai-score"><p class="ai-head"><b>' + e(ai.score) + '</b> <span>/ ' + (ai.points ? ai.points.length : TP.isEssay(taskType) ? 6 : 5) + ' 예상 점수</span></p>'
      + (ai.points && window.TPFrq ? window.TPFrq.pointsHtml(ai.points) : '')
      + (ai.why ? '<p>' + e(ai.why) + '</p>' : '')
      + (ai.heard ? '<h4>이렇게 들렸습니다</h4><p class="ai-heard" lang="en">' + e(ai.heard) + '</p>' : '')
      + list('잘한 점', (ai.good || []).map(g => '<li>' + e(g) + '</li>'))
      + list('고칠 곳', (ai.fix || []).map(f => '<li>' + (f.from ? '<del lang="en">' + e(f.from) + '</del> ' : '')
        + (f.from && f.to ? '→ ' : '') + (f.to ? '<ins lang="en">' + e(f.to) + '</ins>' : '') + (f.why ? '<span>' + e(f.why) + '</span>' : '') + '</li>'))
      + (ai.next ? '<h4>다음에 할 것</h4><p>' + e(ai.next) + '</p>' : '')
      + (canRewrite ? '<textarea class="answer" hidden aria-label="고쳐 쓴 답"></textarea><button type="button" class="btn btn-outline btn-sm" data-rewrite>고쳐서 다시 채점받기</button><div data-rewrite-result aria-live="polite"></div>' : '')
      + '<p class="ai-note">' + (ai.points ? 'College Board의 채점 방식(항목마다 1점)을 따른' : (TP.isEssay(taskType) ? 'College Board가' : 'ETS가') + ' 공개한 채점표를 참고한') + ' 예상 점수이며 공식 점수가 아닙니다.' + (ai.heard ? ' 발음과 억양은 점수에 넣지 않았습니다.' : '') + '</p></div>';
  };

  // 녹음을 16kHz 한 줄 WAV로 바꾼다(기기마다 다른 녹음 형식을 채점 쪽이 똑같이 읽게). samples: -1~1 소리 값.
  TP.wavBytes = function (samples, rate) {
    const out = new DataView(new ArrayBuffer(44 + samples.length * 2));
    const text = (at, s) => { for (let i = 0; i < s.length; i++) out.setUint8(at + i, s.charCodeAt(i)); };
    text(0, 'RIFF'); out.setUint32(4, 36 + samples.length * 2, true); text(8, 'WAVEfmt ');
    out.setUint32(16, 16, true); out.setUint16(20, 1, true); out.setUint16(22, 1, true);
    out.setUint32(24, rate, true); out.setUint32(28, rate * 2, true); out.setUint16(32, 2, true); out.setUint16(34, 16, true);
    text(36, 'data'); out.setUint32(40, samples.length * 2, true);
    for (let i = 0; i < samples.length; i++) {
      const v = Math.max(-1, Math.min(1, samples[i]));
      out.setInt16(44 + i * 2, v < 0 ? v * 32768 : v * 32767, true);
    }
    return out.buffer;
  };
  // 바꾸지 못하면(오래된 브라우저) 녹음 원본을 그대로 돌려준다.
  TP.speechBlob = async function (blob) {
    const Ctx = window.AudioContext || window.webkitAudioContext;
    const Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
    if (!Ctx || !Offline) return blob;
    const ctx = new Ctx();
    try {
      const sound = await ctx.decodeAudioData(await blob.arrayBuffer());
      const off = new Offline(1, Math.max(1, Math.ceil(Math.min(sound.duration, 90) * 16000)), 16000);
      const src = off.createBufferSource();
      src.buffer = sound; src.connect(off.destination); src.start();
      return new Blob([TP.wavBytes((await off.startRendering()).getChannelData(0), 16000)], { type: 'audio/wav' });
    } catch (e) { return blob; }
    finally { if (ctx.close) ctx.close(); }
  };

  TP.reviewUrl = function (attemptId) {
    return (TP.isApp() ? '/naesintest/app/tp-review' : '/testprep/review') + '?attempt=' + encodeURIComponent(attemptId);
  };

  // TOEIC 문항 종류(TOEIC_P1 ~ TOEIC_P7)에서 Part 번호를 얻는다. TOEIC 문항이 아니면 null.
  TP.toeicPart = function (taskType) {
    const m = /^TOEIC_P([1-7])$/.exec(taskType || '');
    return m ? Number(m[1]) : null;
  };

  TP.TOEIC_PART_NAMES = {
    1: 'Photographs', 2: 'Question-Response', 3: 'Conversations', 4: 'Talks',
    5: 'Incomplete Sentences', 6: 'Text Completion', 7: 'Reading Comprehension'
  };

  // 응시 화면 위쪽 탭의 묶음 이름: TOEIC은 Part별("Part 5"), 그 밖은 영역(section)별.
  TP.groupOf = function (q) {
    const part = TP.toeicPart(q.taskType);
    return part ? 'Part ' + part : q.section;
  };

  // 문항 머리말. TOEIC은 실제 시험 번호(order_no = 1~200)를 쓰고, 그 밖은 화면 순서(1부터)를 쓴다.
  TP.questionLabel = function (q, index, total) {
    const part = TP.toeicPart(q.taskType);
    if (part) return 'Part ' + part + ' · ' + TP.TOEIC_PART_NAMES[part] + ' · No. ' + q.orderNo;
    if (/^AP_/.test(q.taskType || '')) return TP.sectionName(q.section) + ' · Question ' + TP.apNo(q, index) + TP.calcNote(q);
    return q.section + ' · ' + String(q.taskType || '').replace(/_/g, ' ') + ' · Q' + (index + 1) + (total ? '/' + total : '');
  };

  // 응시 화면 글자(2026-12-13, 재원생 실증 리허설 「예비고1 시험 화면이 영어」).
  // 예비고1(PREHIGH)·내신(NAESIN) 시험이거나 재원생 앱(/naesintest/app/...)에서 열면 한국어, 그 밖(회원 TOEIC·iBT·SAT)은 영어 그대로.
  TP.isKoreanRun = function (kind) {
    return kind === 'PREHIGH' || kind === 'NAESIN' || TP.isApp();
  };
  // SAT·AP 실전은 1~2회에만 풀면서 한국어 해설을 볼 수 있고, 3회부터는 실제 시험처럼 영어만 나온다(서버 TestPrepService.koreanHelpInRun과 같은 기준).
  TP.isEnglishOnlyRun = function (examCode) {
    const m = /^TP-(?:SAT-FULL|AP-[A-Z0-9]+)-(\d+)$/.exec(examCode || '');
    return !!m && Number(m[1]) >= 3;
  };
  // 누르면 펼쳐지는 한국어 해설(SAT·AP 해설 화면, AP 1~2회 응시 화면, TOEIC 듣기 대본 해석). 자료가 없으면 빈 글.
  // 풀이가 없는 자료(듣기 대본)는 해석과 어휘만 보여 준다. 대본의 $ 금액이 수식으로 바뀌지 않게 글자 그대로 넣는다.
  TP.koHelpHtml = (raw, open) => {
    let h = null;
    try { h = raw ? JSON.parse(raw) : null; } catch (e) { h = null; }
    if (!h) return '';
    const vocab = '<table class="help-vocab"><tbody>' + (h.vocab || []).map(v => '<tr><th>' + TP.esc(v[0]) + '</th><td>' + TP.esc(v[1]) + '</td></tr>').join('') + '</tbody></table>';
    if (!h.solution) {
      return '<details class="rv-kohelp"' + (open ? ' open' : '') + '><summary>' + TP.esc(h.translationTitle || '해석') + ' · 어휘 보기</summary>'
        + '<p class="rv-koscript">' + TP.esc(h.translation || '') + '</p>' + vocab + '</details>';
    }
    return '<details class="rv-kohelp"><summary>한글 해설 보기 (' + TP.esc(h.translationTitle || '해석') + ' · 어휘 · 풀이 · 전략)</summary>'
      + (h.translation ? '<h4>' + TP.esc(h.translationTitle || '한글 해석') + '</h4>' + SATRich.render(h.translation) : '')
      + '<h4>영어 어휘</h4>' + vocab
      + '<h4>풀이 설명</h4>' + SATRich.render(h.solution || '')
      + '<h4>풀이 전략</h4>' + SATRich.render(h.strategy || '') + '</details>';
  };
  TP.RUN_LABELS = {
    en: { title: 'Practice test', submit: 'Submit', prev: '← Previous', next: 'Next →', reviewSubmit: 'Review & Submit',
      saved: 'Answer saved', loading: 'Loading your attempt…', play: '▶ Play audio', answered: (done, total) => done + ' / ' + total + ' answered' },
    ko: { title: '시험', submit: '제출', prev: '← 이전', next: '다음 →', reviewSubmit: '검토하고 제출',
      saved: '답 저장됨', loading: '불러오는 중…', play: '▶ 듣기', answered: (done, total) => done + ' / ' + total + ' 문항 답함' }
  };
  TP.runLabels = function (kind) {
    return TP.isKoreanRun(kind) ? TP.RUN_LABELS.ko : TP.RUN_LABELS.en;
  };
  // 영역 이름(탭·문항 머리말). TOEIC 탭("Part 5")처럼 목록에 없는 이름은 그대로 둔다.
  TP.SECTION_NAMES_KO = { READING: '독해', VOCAB: '어휘', GRAMMAR: '어법', LISTENING: '듣기', WRITING: '쓰기', SPEAKING: '말하기', MC: '객관식', ESSAY: '에세이' };
  TP.SECTION_NAMES = { MC: 'Section I', ESSAY: 'Section II' };
  // AP 서술형·에세이는 1번부터 다시 센다. 객관식 수는 과목마다 다르다(영어 45).
  TP.apNo = (q, index) => { const mc = (TP.apFormat(q.taskType) || { mc: 45 }).mc; return q.section === 'ESSAY' && q.orderNo > mc ? q.orderNo - mc : index + 1; };
  // AP는 객관식 시간이 끝나면 에세이로 넘어가고, 남은 시간은 영역별로 보여 준다. 에세이·서술형 몫(영어 135분)을 뺀 것이 객관식 시간이다.
  TP.apEssaySec = questions => { const f = (questions || []).map(q => TP.apFormat(q.taskType)).find(Boolean); return f ? f.frqMin * 60 : 8100; };
  TP.apLeft = (left, section, essaySec = 8100) => section === 'MC' ? Math.max(0, left - essaySec) : left;
  TP.sectionName = function (section, korean) {
    return korean ? (TP.SECTION_NAMES_KO[section] || section) : (TP.SECTION_NAMES[section] || section);
  };
  // 한국어 응시 화면의 문항·묶음 머리말: 「독해 · 3/21번」, 「독해 · 3–5/21번」. TOEIC은 실제 시험 번호 머리말 그대로.
  TP.runQuestionLabel = function (q, index, total, korean) {
    if (!korean || TP.toeicPart(q.taskType)) return TP.questionLabel(q, index, total);
    return TP.sectionName(q.section, true) + ' · ' + (index + 1) + (total ? '/' + total : '') + '번';
  };
  TP.runGroupLabel = function (group, total, korean) {
    const first = group.questions[0];
    if (!korean || TP.toeicPart(first.taskType)) return TP.groupLabel(group, total);
    return TP.sectionName(first.section, true) + ' · ' + (group.start + 1) + '–' + (group.start + group.questions.length) + (total ? '/' + total : '') + '번';
  };

  // 앱 첫 화면이 응시 시작(POST) 응답을 응시 화면에 넘겨, 같은 문항을 한 번 더 받지 않게 한다(첫 화면 「불러오는 중」 시간 줄이기).
  // 한 번만 쓰고 지운다. 오래된(60초 넘은) 것이나 다른 응시의 것은 쓰지 않는다. 남은 시간은 넘긴 뒤 지난 시간만큼 줄인다.
  TP.HANDOFF_MAX_AGE_MS = 60000;
  TP.handoffKey = function (attemptId) {
    return 'tp-attempt:' + attemptId;
  };
  TP.handoffView = function (raw, attemptId, now) {
    let saved = null;
    try { saved = raw ? JSON.parse(raw) : null; } catch (e) { return null; }
    if (!saved || !saved.view || typeof saved.at !== 'number' || String(saved.view.attemptId) !== String(attemptId)) return null;
    const age = now - saved.at;
    if (age < 0 || age > TP.HANDOFF_MAX_AGE_MS || saved.view.status !== 'IN_PROGRESS') return null;
    return Object.assign({}, saved.view, { remainingSec: Math.max(0, saved.view.remainingSec - Math.ceil(age / 1000)) });
  };
  TP.takeHandoff = function (attemptId) {
    try {
      const key = TP.handoffKey(attemptId);
      const raw = window.sessionStorage.getItem(key);
      if (raw != null) window.sessionStorage.removeItem(key);
      return TP.handoffView(raw, attemptId, Date.now());
    } catch (e) { return null; }
  };

  // TOEIC 영역 이름과 추정 점수 표시("395 / 495"). 점수가 없으면 —.
  TP.TOEIC_SECTION_NAMES = { LISTENING: 'Listening', READING: 'Reading' };
  TP.scaledText = function (scaled, max) {
    if (scaled == null) return '—';
    return max != null ? scaled + ' / ' + max : String(scaled);
  };

  // 영역별 정답 수를 더한 표기("3 / 5" = 맞힌 수 / 자동 채점 문항 수). 추정 점수가 없는 부분 응시(오답만 다시 풀기)의 점수 자리에 쓴다.
  TP.correctCountText = function (sections) {
    const sum = key => (sections || []).reduce((n, s) => n + (s[key] || 0), 0);
    return sum('correct') + ' / ' + sum('autoCount');
  };

  // SAT 제출 결과 화면의 점수 부분(제목·합계·영역 칸). names = 영역 이름표({ RW: 'Reading and Writing', … }).
  // 오답만 다시 풀기는 추정 점수가 없으므로(totalScaled = null) 800·1600 대신 정답 수("3 / 5 correct")를 보여 준다.
  TP.satScoreHtml = function (card, names) {
    const sections = card.sections || [];
    const partial = card.totalScaled == null;
    const secs = sections.map(s => '<div class="sat-score-sec"><span>' + TP.esc(names[s.section] || s.section) + '</span>'
      + (partial ? '<b>' + s.correct + ' / ' + s.autoCount + '</b><em>correct</em>'
        : '<b>' + (s.scaled != null ? s.scaled : '—') + '</b><em>' + s.correct + ' / ' + s.autoCount + ' correct</em>')
      + '</div>').join('');
    return (partial
      ? '<h2>Your retry result</h2><p class="ko">오답만 다시 풀기 — 정답 수(추정 점수를 내지 않습니다)</p>'
        + '<div class="sat-total">' + TP.correctCountText(sections) + '<small>correct</small></div>'
      : '<h2>Your practice score</h2><p class="ko">연습 점수(추정)</p>'
        + '<div class="sat-total">' + card.totalScaled + '<small>/ 1600</small></div>')
      + '<div class="sat-score-row">' + secs + '</div>';
  };

  // 문항 묶음: 이웃한 문항들이 글자까지 같은 bodyText(지문·대본)를 가지면 한 묶음이다 → [{ start, questions }].
  // start = 묶음 첫 문항의 자리(questions 안의 index). 묶음이 아닌 문항은 문항 하나짜리 묶음이다.
  // - 떨어져 있는 같은 글은 묶지 않는다(이웃한 것만). bodyText가 없으면 묶지 않는다.
  // - 듣기(audioMode = 'TTS')와 읽기는 글이 같아도 묶지 않는다.
  // - 객관식(선택지가 있고 BUILD_SENTENCE가 아님)과 지문 속 빈칸 쓰기(COMPLETE_THE_WORDS)만 묶는다. 쓰기·말하기·문장 만들기는 언제나 문항 하나씩이다.
  TP.groupQuestions = function (questions) {
    const canJoin = q => !!q.bodyText && q.taskType !== 'BUILD_SENTENCE'
      && (q.taskType === 'COMPLETE_THE_WORDS' || (Array.isArray(q.choices) && q.choices.length > 0));
    const groups = [];
    (questions || []).forEach((q, i) => {
      const prev = i > 0 ? questions[i - 1] : null;
      const same = prev && canJoin(prev) && canJoin(q) && prev.bodyText === q.bodyText && prev.audioMode === q.audioMode;
      if (same) groups[groups.length - 1].questions.push(q);
      else groups.push({ start: i, questions: [q] });
    });
    return groups;
  };

  // 묶음 머리말(듣기 묶음의 재생 칸·복습 화면의 지문 칸). TOEIC은 "Part 3 · Conversations · No. 32–34", 그 밖은 "LISTENING · LISTEN TALK · Q5–7/28".
  TP.groupLabel = function (group, total) {
    const first = group.questions[0];
    const last = group.questions[group.questions.length - 1];
    const part = TP.toeicPart(first.taskType);
    if (part) return 'Part ' + part + ' · ' + TP.TOEIC_PART_NAMES[part] + ' · No. ' + first.orderNo + '–' + last.orderNo;
    if (String(first.taskType || '').startsWith('AP_')) return TP.sectionName(first.section) + ' · Questions ' + first.orderNo + '–' + last.orderNo;
    return first.section + ' · ' + String(first.taskType || '').replace(/_/g, ' ') + ' · Q' + (group.start + 1) + '–' + (group.start + group.questions.length) + (total ? '/' + total : '');
  };

  // 학생이 고른 오답 보기(letter)가 왜 틀렸는지를 해설에서 찾아 돌려준다. 없으면 null.
  // 해설 형식 두 가지: 「오답 풀이」 아래 "(B) 이유" 한 줄씩, 또는 한 줄 「오답: (B) 이유 (C) 이유」.
  TP.pickedWrongReason = function (explanation, letter) {
    const text = String(explanation == null ? '' : explanation);
    if (!/^[A-F]$/.test(String(letter || ''))) return null;
    const at = text.search(/(^|\s)오답( 풀이)?\s*[:\n]/);
    if (at < 0) return null;
    const tail = text.slice(at).trimStart();
    const line = new RegExp('(?:^|\\n)\\(' + letter + '\\)\\s*([^\\n]+)').exec(tail);
    if (line) return line[1].trim();
    const inline = new RegExp('\\(' + letter + '\\)\\s*([^\\n]+?)(?=\\s*\\([A-F]\\)|\\s*포인트\\s*:|\\n|$)').exec(tail.split('\n').slice(0, 2).join(' '));
    return inline ? inline[1].trim() : null;
  };

  // 시험지에 글이 없는 보기(TOEIC Part 1·2)가 대본에서 읽은 문장. 해설 화면에서 보기 옆에 적는다.
  TP.spokenChoice = function (body, letter) {
    const m = new RegExp('(?:^|\\n)' + letter + '\\. ([^\\n]+)').exec(String(body || '').split('[[show]]')[0]);
    return m ? m[1].trim() : '';
  };

  // 보기 하나의 해설. 정답이면 「근거·풀이」 줄, 오답이면 그 보기가 틀린 이유(예전 SAT 세트는 영어 "Choice X is incorrect because …").
  TP.choiceReason = function (explanation, letter, key) {
    const text = String(explanation == null ? '' : explanation);
    if (!/^[A-F]$/.test(String(letter || ''))) return null;
    if (letter === key) {
      const lines = text.split(/\n오답( 풀이)?\s*[:\n]/)[0].split('\n').filter(l => /^(근거|풀이)\s*:/.test(l));
      if (lines.length) return lines.join('\n');
      // 한 줄로 쓴 해설(TOEIC): 「정답 (B). 풀이… 오답: (A) …」의 풀이.
      const inline = new RegExp('정답 \\(' + letter + '\\)\\.\\s*([^\\n]+?)(?=\\s*오답:|\\n|$)').exec(text);
      if (inline) return inline[1].trim();
      const best = new RegExp('Choice ' + letter + ' is the best answer because ([\\s\\S]*?)(?= Choices? [A-F]| — |$)').exec(text);
      return best ? best[1].trim() : null;
    }
    const ko = TP.pickedWrongReason(text, letter);
    if (ko) return ko;
    const en = new RegExp('Choice ' + letter + ' is incorrect because ([\\s\\S]*?)(?= Choices? [A-F]| — |$)').exec(text);
    return en ? en[1].trim() : null;
  };

  // bodyText를 "읽어 줄 글(spoken)"과 "듣기 문항에서도 화면에 보여 줄 시각자료(shown)"로 나눈다.
  // [[show]] 한 줄이 있으면 그 줄 앞이 spoken, 뒤가 shown이다. 없으면 전체가 spoken이고 shown은 빈 글이다.
  TP.splitShown = function (bodyText) {
    const text = String(bodyText == null ? '' : bodyText);
    const m = /(^|\n)[ \t]*\[\[show\]\][ \t]*(\r?\n|$)/.exec(text);
    if (!m) return { spoken: text, shown: '' };
    return { spoken: text.slice(0, m.index).replace(/\s+$/, ''), shown: text.slice(m.index + m[0].length) };
  };

  // 응시 화면에 보여 줄 bodyText. 듣기(TTS)는 [[show]] 뒤의 시각자료만(없으면 빈 글), 읽기는 전체([[show]] 줄이 있으면 그 줄만 뺀다).
  TP.visibleBody = function (q) {
    const parts = TP.splitShown(q.bodyText);
    if (q.audioMode === 'TTS') return parts.shown;
    return parts.shown ? (parts.spoken ? parts.spoken + '\n' : '') + parts.shown : parts.spoken;
  };

  /** 이미 그린 화면에서 \\( … \\)와 \\[ … \\]를 수식으로 바꾼다. 수식이 있을 때만 KaTeX를 불러오고, 못 불러오면 글로 남는다. */
  TP.typeset = function (el) {
    const spans = [], walk = document.createTreeWalker(el, 4), nodes = [];
    while (walk.nextNode()) if (/\\[([]/.test(walk.currentNode.data) && !walk.currentNode.parentElement.closest('textarea,[data-own],.katex')) nodes.push(walk.currentNode);
    nodes.forEach(node => {
      const box = document.createDocumentFragment();
      TP.mathParts(node.data).forEach(p => {
        if (p.tex == null) { box.append(p.text); return; }
        const s = document.createElement('span');
        s.textContent = p.text; box.append(s); spans.push([s, p]);
      });
      node.replaceWith(box);
    });
    if (!spans.length) return Promise.resolve();
    return loadKatex().then(k => spans.forEach(([s, p]) => k.render(p.tex, s, { displayMode: p.block, throwOnError: false, strict: 'ignore' }))).catch(() => {});
  };
  TP.mathParts = function (text) {
    return String(text).split(/(\\\([\s\S]+?\\\)|\\\[[\s\S]+?\\\])/).filter(Boolean).map(s =>
      /^\\[([]/.test(s) && /\\[)\]]$/.test(s) && s.length > 4 ? { text: s, tex: s.slice(2, -2), block: s[1] === '[' } : { text: s });
  };
  let katexLoad = null;
  function loadKatex() {
    if (window.katex) return Promise.resolve(window.katex);
    if (!katexLoad) katexLoad = new Promise((resolve, reject) => {
      const base = '/vendor/katex-0.19.1/', css = document.createElement('link'), js = document.createElement('script');
      css.rel = 'stylesheet'; css.href = base + 'katex.min.css';
      js.src = base + 'katex.min.js'; js.onload = () => resolve(window.katex);
      js.onerror = () => { katexLoad = null; reject(new Error('katex')); };
      document.head.append(css, js);
    });
    return katexLoad;
  }

  /** 발문. 「__글__」은 밑줄로, 그때만 줄바꿈도 살린다(AP 영어 고쳐 쓰기). 빈칸 「______」은 그대로 둔다. */
  TP.promptHtml = function (text) {
    const html = TP.esc(text);
    const out = html.replace(/(^|[^_])__(?=[^_\s])([^\n]*?[^_\s])__(?!_)/g, '$1<u>$2</u>');
    return out === html ? html : out.replace(/\n/g, '<br>');
  };

  // 지문 → 안전한 HTML. 글은 전부 이스케이프하고, 표("|"로 시작하는 줄)와 그림([[img:/testprep/img/…]] 한 줄)만 태그로 바꾼다.
  // 표·그림 렌더는 SAT 서식(sat_rich.js의 SATRich.table·image)을 그대로 부른다. 표·그림이 없는 글은 이스케이프한 글 그대로다(기존 출력과 같다).
  TP.richBody = function (text) {
    const R = window.SATRich;
    const lines = String(text == null ? '' : text).replace(/\r\n?/g, '\n').split('\n');
    const isTable = l => /^\s*\|/.test(l);
    const isImage = l => R.imageLine(l) != null;
    if (!R || !lines.some(l => isTable(l) || isImage(l))) return TP.esc(text);
    const out = [];
    let plain = [];
    const flushPlain = () => {
      const t = plain.join('\n').replace(/^\s*\n/, '').replace(/\s+$/, '');
      if (t) out.push('<div class="tp-text">' + TP.esc(t) + '</div>');
      plain = [];
    };
    for (let i = 0; i < lines.length;) {
      if (isImage(lines[i])) { flushPlain(); out.push(R.image(R.imageLine(lines[i]))); i++; continue; }
      if (isTable(lines[i])) {
        flushPlain();
        const block = [];
        while (i < lines.length && isTable(lines[i])) block.push(lines[i++].trim());
        out.push(R.table(block));
        continue;
      }
      plain.push(lines[i++]);
    }
    flushPlain();
    return out.join('');
  };

  // 듣기 재생 횟수: TOEIC 문항은 실제 시험처럼 묶음(단독 문항 포함)당 한 번만 재생한다. 그 밖(iBT·어휘)은 제한이 없다.
  TP.playsOnce = function (q) {
    return TP.toeicPart(q.taskType) != null;
  };

  // 재생 여부를 적어 두는 열쇠(응시 id + 묶음 첫 문항 id). sessionStorage에 두어 새로 고침·이어 풀기에서도 유지한다(서버에는 보내지 않는다).
  TP.playedKey = function (attemptId, questionId) {
    return 'tp-played:' + attemptId + ':' + questionId;
  };

  const playedInPage = {}; // sessionStorage를 못 쓰는 브라우저에서도 이 화면이 열려 있는 동안은 기억한다.
  TP.isPlayed = function (key) {
    if (playedInPage[key]) return true;
    try { return window.sessionStorage.getItem(key) === '1'; } catch (e) { return false; }
  };
  TP.markPlayed = function (key) {
    playedInPage[key] = true;
    try { window.sessionStorage.setItem(key, '1'); } catch (e) { /* 저장 못 해도 이 화면에서는 기억한다 */ }
  };

  // 문장 만들기(BUILD_SENTENCE) 칩을 화면에 보여 줄 순서로 섞는다. 원래 배열은 바꾸지 않는다.
  // - 결정적: 같은 seed(문항 id)면 언제나 같은 순서다(새로 고침·이어 풀기에서도 같다).
  // - 결과가 원래 순서(= 정답 순서로 들어 있는 세트가 있다)와 같으면 다시 섞는다. 칩이 1개이거나 모두 같은 낱말이면 그대로다.
  TP.shuffleChips = function (chips, seed) {
    const src = (chips || []).slice();
    if (src.length < 2 || src.every(c => c === src[0])) return src;
    const sameOrder = arr => arr.every((c, i) => c === src[i]);
    const shuffled = start => {
      let s = (Number(start) || 0) >>> 0;
      const rand = () => { // mulberry32
        s = (s + 0x6D2B79F5) >>> 0;
        let t = s;
        t = Math.imul(t ^ (t >>> 15), t | 1);
        t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
        return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
      };
      const arr = src.slice();
      for (let i = arr.length - 1; i > 0; i--) {
        const j = Math.floor(rand() * (i + 1));
        const tmp = arr[i]; arr[i] = arr[j]; arr[j] = tmp;
      }
      return arr;
    };
    for (let round = 0; round < 8; round++) {
      const arr = shuffled((Number(seed) || 0) + round * 7919);
      if (!sameOrder(arr)) return arr;
    }
    const arr = src.slice(); // 8번 모두 원래 순서면(사실상 없다) 첫 칩을 그와 다른 첫 낱말과 맞바꾼다.
    const j = arr.findIndex(c => c !== arr[0]);
    const tmp = arr[0]; arr[0] = arr[j]; arr[j] = tmp;
    return arr;
  };

  // 듣기 대본을 읽어 줄 글. [[show]] 뒤의 시각자료는 읽지 않는다.
  // TOEIC Part 1·2의 보기 머리는 실제 시험처럼 "A."부터 그대로 읽는다.
  TP.speechText = function (q) {
    return TP.splitShown(q.bodyText).spoken;
  };

  // 듣기 대본을 화자 차례(turn)로 나눈다 → [{ speaker, text }]. 화자 꼬리표("Woman:", "Man 1:")는 text에서 뺀다.
  // - 조각 구분: " — "(줄표) 또는 줄바꿈. 꼬리표는 조각 맨 앞에서만 찾는다(대문자로 시작하는 영문자·숫자 1~3낱말 + ":" + 공백).
  //   그래서 "9:30" 같은 시각이나 문장 가운데의 콜론은 화자로 보지 않는다.
  // - 꼬리표가 없는 조각은 앞 차례에 이어 붙인다(문장 속 줄표, Part 2의 응답 줄). 화자가 없는 글은 한 차례(speaker = null)다.
  // - 낱말이 모두 대문자로 시작하지 않는 꼬리표("Lab worker:")는 꼬리표가 둘 이상인 대화에서만 화자로 본다.
  //   안내 방송의 "Attention cast members: …"를 화자로 잘못 보아 읽지 않는 일을 막는다.
  TP.speechTurns = function (text) {
    const LABEL = /^([A-Z][A-Za-z0-9]*(?: [A-Za-z0-9]+){0,2}):\s+(?=\S)/;
    const pieces = String(text || '').split(/(\s+—\s+|\s*\n\s*)/); // 짝수 칸 = 조각, 홀수 칸 = 구분 글자
    const labelOf = piece => { const m = LABEL.exec(piece); return m ? m[1] : null; };
    const dialogue = pieces.filter((p, i) => i % 2 === 0 && labelOf(p)).length >= 2;
    const isSpeaker = label => label != null && (dialogue || label.split(' ').every(w => /^[A-Z0-9]/.test(w)));
    const turns = [];
    for (let i = 0; i < pieces.length; i += 2) {
      const piece = pieces[i];
      const label = labelOf(piece);
      if (isSpeaker(label)) {
        turns.push({ speaker: label, text: piece.replace(LABEL, '') });
      } else if (turns.length) {
        turns[turns.length - 1].text += pieces[i - 1] + piece;
      } else {
        turns.push({ speaker: null, text: piece });
      }
    }
    return turns.map(t => ({ speaker: t.speaker, text: t.text.trim() })).filter(t => t.text);
  };

  // 긴 글을 문장 단위로 나눠 max자 이하의 덩어리로 묶는다(긴 발화가 브라우저에서 중간에 끊기는 것을 줄인다).
  // max자 이하의 글은 그대로 한 덩어리다. "Ms."·"Dr." 같은 줄임말 뒤에서는 끊지 않는다.
  TP.speechChunks = function (text, max) {
    max = max || 200;
    if (text.length <= max) return text ? [text] : [];
    const sentences = [];
    const END = /[.!?]+["')\]]*\s+/g;
    let start = 0;
    for (let m = END.exec(text); m; m = END.exec(text)) {
      if (/(?:^|\s)(?:Mr|Mrs|Ms|Dr|Prof|St|Mt)$/.test(text.slice(start, m.index))) continue;
      sentences.push(text.slice(start, END.lastIndex).trim());
      start = END.lastIndex;
    }
    if (start < text.length) sentences.push(text.slice(start).trim());
    const chunks = [];
    sentences.forEach(s => {
      const last = chunks.length - 1;
      if (last >= 0 && (chunks[last] + ' ' + s).length <= max) chunks[last] += ' ' + s;
      else chunks.push(s);
    });
    return chunks;
  };

  // 화자 순서대로 주는 목소리 높이: 첫 화자 1.0, 둘째 0.8, 셋째 1.2(넷째부터 되풀이). 화자가 없는 글(해설·안내)은 1.0.
  TP.SPEAKER_PITCHES = [1, 0.8, 1.2];

  // 문항 하나를 읽을 발화 목록 → [{ text, pitch }]. 화면은 이 순서대로 발화(SpeechSynthesisUtterance)를 만들어 큐에 넣는다.
  // 꼬리표는 읽지 않고 화자마다 높이를 달리한다. 화자가 없는 글은 높이 1.0으로 문장 덩어리만 나눈다.
  TP.speechQueue = function (q) {
    const speakers = [];
    const queue = [];
    TP.speechTurns(TP.speechText(q)).forEach(turn => {
      if (turn.speaker != null && !speakers.includes(turn.speaker)) speakers.push(turn.speaker);
      const pitch = turn.speaker == null ? 1 : TP.SPEAKER_PITCHES[speakers.indexOf(turn.speaker) % TP.SPEAKER_PITCHES.length];
      TP.speechChunks(turn.text).forEach(text => queue.push({ text, pitch }));
    });
    return queue;
  };

  // 듣기 대본 → 녹음 파일 이름. 읽을 글이 한 글자라도 바뀌면 이름이 달라져, 옛 녹음이 새 대본에 붙지 않는다.
  TP.audioName = function (text) {
    let a = 0xdeadbeef, b = 0x41c6ce57;
    for (let i = 0; i < text.length; i++) {
      const c = text.charCodeAt(i);
      a = Math.imul(a ^ c, 2654435761);
      b = Math.imul(b ^ c, 1597334677);
    }
    a = Math.imul(a ^ (a >>> 16), 2246822507) ^ Math.imul(b ^ (b >>> 13), 3266489909);
    b = Math.imul(b ^ (b >>> 16), 2246822507) ^ Math.imul(a ^ (a >>> 13), 3266489909);
    return (4294967296 * (2097151 & b) + (a >>> 0)).toString(36);
  };

  // 녹음 파일을 새로 만들어 바꾸면 이 값을 올린다(브라우저에 남은 옛 소리가 나오지 않게).
  const AUDIO_VERSION = '?v=20261231';

  // 문항의 녹음 주소. 녹음이 없으면(말하기 문항·새 회차) null — 화면이 브라우저 음성으로 읽는다.
  TP.recordingUrl = function (q) {
    const name = TP.audioName(TP.speechText(q));
    return name in (window.TPAudio || {}) ? '/testprep/img/audio/' + name + '.m4a' + AUDIO_VERSION : null;
  };

  // 문제 녹음 앞에 이어 트는 번호·디렉션 녹음의 주소들. 번호는 화면에 보이는 번호와 같다(TOEIC은 시험 번호, 그 밖은 화면 순서).
  // 한 문항은 "Number 7.", 묶음은 "Questions 69 and 70." 다음에 "Listen to a conversation.". TOEIC Part 3·4는 문제 녹음이 이미 번호와 디렉션으로 시작한다.
  TP.introUrls = function (group) {
    const q = group.questions[0];
    const part = TP.toeicPart(q.taskType);
    const kind = (/^LISTEN_(CONVERSATION|ANNOUNCEMENT|TALK)$/.exec(q.taskType || '') || [])[1];
    if (part ? part > 2 : !kind && q.taskType !== 'LISTEN_RESPONSE') return [];
    const from = part ? q.orderNo : group.start + 1;
    const to = from + group.questions.length - 1;
    const names = to > 100 || to - from > 3 ? [] : [from === to ? from : from + '-' + to];
    if (kind) names.push(kind.toLowerCase());
    return names.map(n => '/testprep/img/audio-intro/' + n + '.m4a' + AUDIO_VERSION);
  };

  // TOEIC 듣기 대본에 줄마다 읽은 성우의 나라를 붙인다(M-Au 호주 남자, M-Cn 캐나다 남자, W-Am 미국 여자, W-Br 영국 여자).
  // 같은 성우가 이어 읽는 줄(보기 A~D)에는 처음 한 번만 붙이고, 안내 줄에는 붙이지 않는다. 녹음이 없으면 대본 그대로.
  TP.scriptWithVoices = function (q) {
    const text = TP.splitShown(q.bodyText).spoken;
    const voices = String((window.TPAudio || {})[TP.audioName(TP.speechText(q))] || '').split(',');
    let i = 0, last = null;
    return text.split('\n').map(line => {
      if (!line.trim()) return line;
      const voice = voices[i++], first = voice !== last;
      last = voice;
      return first && /^[MW]-/.test(voice) ? voice + '  ' + line : line;
    }).join('\n');
  };

  // 녹음들을 차례로 튼다(번호 → 디렉션 → 문제). 플레이어 하나로 이어 틀어야 휴대폰이 두 번째 소리를 막지 않는다.
  // 앞의 안내를 받지 못하면 건너뛰고, 마지막(문제)을 받지 못하면 onFail(브라우저 음성으로 읽기)을 한 번 부른다. 그 사이 멈췄으면 부르지 않는다.
  let recording = null;
  TP.playRecording = function (urls, onFail) {
    TP.stopSpeech();
    const audio = recording = new Audio(urls[0]);
    let at = 0;
    const next = () => {
      audio.src = urls[++at];
      play();
    };
    const failed = i => {
      if (recording !== audio || i !== at) return;
      if (at < urls.length - 1) { next(); return; }
      recording = null;
      onFail();
    };
    const play = () => {
      const i = at;
      const started = audio.play();
      if (started) started.catch(() => failed(i));
    };
    audio.addEventListener('error', () => { if (audio.error) failed(at); }); // 다음 소리로 바꾸면 audio.error가 비워진다
    audio.addEventListener('ended', () => { if (recording === audio && at < urls.length - 1) next(); });
    play();
  };

  // 틀어 둔 녹음과 읽고 있던 브라우저 음성을 멈춘다(문항 이동·탭 이동·제출 때). 큐에 남은 발화도 모두 지운다. 음성을 지원하지 않는 브라우저에서는 아무 일도 하지 않는다.
  TP.stopSpeech = function () {
    if (recording) { recording.pause(); recording = null; }
    if (window.speechSynthesis) window.speechSynthesis.cancel();
  };

  // TOEIC 제출 결과 화면: 밴드 대신 영역별 추정 점수(5~495)와 정답 수를 보여 준다.
  // 오답만 다시 풀기는 추정 점수가 없으므로(scaled = null) 정답 수를 크게 보여 준다.
  TP.toeicScorecardHtml = function (card, auto) {
    const sections = card.sections || [];
    const noEstimate = card.totalScaled == null;
    const count = key => sections.reduce((sum, s) => sum + (s[key] || 0), 0);
    const rows = sections.map(s =>
      '<tr><td>' + TP.esc(TP.TOEIC_SECTION_NAMES[s.section] || s.section) + '</td>' + (noEstimate ? '' : '<td>' + TP.esc(TP.scaledText(s.scaled, s.scaleMax)) + '</td>')
      + '<td>' + s.correct + ' / ' + s.autoCount + '</td><td>' + (s.accuracy != null ? s.accuracy + '%' : '—') + '</td></tr>').join('');
    return `<div class="q-card" style="text-align:center">
      <div class="q-type">${auto ? 'Auto-submitted at time limit' : 'Submitted'}</div>
      <div class="band-big">${noEstimate ? count('correct') + ' / ' + count('autoCount') : TP.esc(TP.scaledText(card.totalScaled, card.totalMax))}</div>
      <p class="lead">${noEstimate ? 'Correct answers — no score estimate for short practice<span class="ko">정답 수 — 오답 다시 풀기와 10문제 연습은 추정 점수를 내지 않습니다</span>' : 'F2R score estimate<span class="ko">F2R 내부 추정 점수(5점 단위)</span>'}</p>
      <table class="tp" style="margin:16px 0"><tr><th>Section<span class="ko">영역</span></th>${noEstimate ? '' : '<th>Estimate<span class="ko">추정 점수</span></th>'}<th>Correct<span class="ko">정답 수</span></th><th>Accuracy<span class="ko">정답률</span></th></tr>${rows}</table>
      ${noEstimate ? '' : `<p class="disclaimer" style="display:inline-block">${TP.esc(card.bandDisclaimer)}<span class="ko" style="color:#7a5300">F2R 내부 추정 점수 — ETS 공식 TOEIC 점수가 아닙니다. 정답 비율을 점수 범위에 편 값이라 실제 환산 점수와 다릅니다.</span></p>`}
      <div style="margin-top:16px;display:flex;gap:10px;justify-content:center">
        <a class="btn btn-primary" href="${TP.esc(TP.reviewUrl(card.attemptId))}">Review answers &amp; explanations</a>
        <a class="btn btn-outline" href="${TP.esc(TP.homeUrl('/testprep/toeic'))}">${TP.isApp() ? '앱 첫 화면' : 'TOEIC sets'}</a>
      </div></div>`;
  };

  // 예비고1 디지털 모의고사(PREHIGH): 밴드·토플 문구 없이 맞힌 문항 수(문항당 1점)와 영역별 정답 수만 보여 준다.
  // 제출 직후 화면(card)과 해설 화면(rv)이 같은 모양(sections·accuracy·bandDisclaimer)을 받는다.
  TP.PREHIGH_SECTION_NAMES = { READING: '독해', VOCAB: '어휘', GRAMMAR: '어법' };
  TP.preHighScoreHtml = function (view) {
    const sections = view.sections || [];
    const sum = key => sections.reduce((acc, s) => acc + (s[key] || 0), 0);
    const correct = sum('correct');
    const total = sum('autoCount');
    // 영역이 하나뿐이면(어법·어휘 회차) 합계와 같은 숫자라 영역 칸은 생략한다.
    const stats = sections.length < 2 ? '' : sections.map(s =>
      '<div class="stat"><b>' + s.correct + ' / ' + s.autoCount + '</b><span>'
      + TP.esc(TP.PREHIGH_SECTION_NAMES[s.section] || s.section) + '</span></div>').join('');
    return '<div class="stat-row">'
      + '<div class="stat"><b>' + correct + ' / ' + total + '</b><span>맞힌 문항</span></div>'
      + '<div class="stat"><b>' + (view.accuracy != null ? view.accuracy + '%' : '—') + '</b><span>정답률</span></div>'
      + stats + '</div>'
      + '<p class="disclaimer">' + TP.esc(view.bandDisclaimer) + '</p>';
  };
  // AP: 객관식 정답 수와 100점 환산(영어는 객관식 45 + 에세이 55, 경제는 67 + 33). 에세이 채점이 끝나기 전에는 환산 점수를 비워 둔다. 1~5 등급은 내지 않는다.
  TP.apScoreHtml = function (view, frq) {
    const written = frq ? '서술형' : '에세이';
    const mc = (view.sections || []).find(s => s.section === 'MC');
    const part = s => s.scaled == null ? '' : ' · ' + s.scaled + ' / ' + s.scaleMax + '점';
    const essay = (view.sections || []).find(s => s.section === 'ESSAY');
    const wait = essay && view.totalScaled == null, mcMax = (mc && mc.scaleMax) || (frq ? 67 : 45);
    return '<div class="stat-row">'
      + (essay ? '<div class="stat"><b>' + (wait ? '채점 중' : view.totalScaled + ' / 100') + '</b><span>환산 점수(추정)</span></div>' : '')
      + (mc ? '<div class="stat"><b>' + mc.correct + ' / ' + mc.autoCount + '</b><span>객관식' + part(mc) + '</span></div>' : '')
      + (essay ? '<div class="stat"><b>' + (essay.scaled == null ? '—' : essay.scaled + ' / ' + essay.scaleMax) + '</b><span>' + written + ' ' + essay.totalCount + (frq ? '문항' : '편') + '</span></div>' : '')
      + '</div><p class="disclaimer">F2R이 실제 배점 비율(' + '객관식 ' + mcMax + '%, ' + written + ' ' + (100 - mcMax) + '%' + ')로 셈한 추정 점수입니다. College Board 공식 AP 점수가 아니며, 1~5점 등급은 해마다 기준이 달라 보여 주지 않습니다.</p>';
  };
  TP.apScorecardHtml = function (card, auto, frq) {
    return '<div class="q-card" style="text-align:center"><div class="q-type">' + (auto ? '시간이 끝나 자동 제출했습니다' : '제출했습니다') + '</div>'
      + TP.apScoreHtml(card, frq)
      + '<div style="margin-top:16px;display:flex;gap:10px;justify-content:center;flex-wrap:wrap"><a class="btn btn-primary" href="' + TP.esc(TP.reviewUrl(card.attemptId)) + '">해설과 ' + (frq ? '서술형' : '에세이') + ' 채점 보기</a>'
      + '<a class="btn btn-outline" href="' + TP.esc(TP.homeUrl('/testprep/scores')) + '">' + (TP.isApp() ? '앱 첫 화면' : '내 점수') + '</a></div></div>';
  };

  TP.preHighScorecardHtml = function (card, auto) {
    return `<div class="q-card" style="text-align:center">
      <div class="q-type">${auto ? '시간이 끝나 자동 제출했습니다' : '제출했습니다'}</div>
      ${TP.preHighScoreHtml(card)}
      <div style="margin-top:16px;display:flex;gap:10px;justify-content:center;flex-wrap:wrap">
        <a class="btn btn-primary" href="${TP.esc(TP.reviewUrl(card.attemptId))}">정답·해설 보기</a>
        <a class="btn btn-outline" href="${TP.esc(TP.homeUrl('/testprep/scores'))}">${TP.isApp() ? '앱 첫 화면' : '내 점수'}</a>
      </div></div>`;
  };

  // 내 학습 오답 목록의 문항 칸. TOEIC은 실제 문항 번호를 앞에 붙인다("No. 131 · …"), 그 밖은 발문만.
  TP.wrongItemLabel = function (w) {
    return (TP.toeicPart(w.taskType) && w.orderNo != null ? 'No. ' + w.orderNo + ' · ' : '') + (w.promptShort || '');
  };

  TP.requireLogin = function (then) {
    if (TP.user) { then(); return; }
    TP.openLoginModal();
    window.addEventListener('tp:login', then, { once: true });
  };

  // 로그인 후 돌아올 곳은 /testprep 내부 경로만 허용한다(open redirect 방지, 서버 핸들러도 내부 경로만 허용).
  TP.safeReturn = function (url) {
    if (typeof url !== 'string' || !/^\/testprep(\/|\?|$)/.test(url)) return null;
    if (/[\\\x00-\x1f\x7f]|\.\./.test(url)) return null;
    return url;
  };

  // target: 로그인 후 이용하려던 화면(미지정 시 현재 화면). 기존 네이버 로그인(/oauth2/authorization/naver)을 재사용한다.
  TP.openLoginModal = function (target) {
    if (document.getElementById('tp-login-modal')) return;
    const here = location.pathname + location.search.replace(/[?&](login|returnUrl)=[^&]*/g, '').replace(/^&/, '?');
    const back = TP.safeReturn(target) || TP.safeReturn(here) || '/testprep';
    const div = document.createElement('div');
    div.id = 'tp-login-modal';
    div.className = 'login-modal';
    div.innerHTML = '<div class="modal-card"><h2>TestPrep<span class="ko">로그인 필요</span></h2>'
      + '<p class="section lead" style="margin:0">TESTPREP 서비스를 이용하려면 로그인이 필요합니다.'
      + '<span class="ko">Log in to take exams, submit answers, and see your scores and review.</span></p>'
      + '<p class="modal-msg" data-msg></p>'
      + '<div style="display:flex;gap:10px;margin-top:14px;flex-wrap:wrap">'
      + '<a class="btn btn-primary" data-tp-naver href="/oauth2/authorization/naver">네이버 로그인하고 시작하기</a>'
      + '<button class="btn btn-outline" type="button" data-close>Cancel</button></div>'
      + '</div>';
    document.body.appendChild(div);
    div.querySelector('[data-tp-naver]').addEventListener('click', () => {
      // NaverOAuth2LoginSuccessHandler가 이 쿠키를 읽어 로그인 후 원래 화면으로 복귀시킨다(5분, 내부 경로만).
      const secure = location.protocol === 'https:' ? '; Secure' : '';
      document.cookie = 'oauth_return_url=' + encodeURIComponent(back) + '; Path=/; Max-Age=300; SameSite=Lax' + secure;
    });
    div.querySelector('[data-close]').addEventListener('click', () => div.remove());
    div.addEventListener('click', e => { if (e.target === div) div.remove(); });
  };

  // 비회원이 보호 화면(시험·성적·오답·학습) 링크를 누르면 이동하지 않고 로그인 안내를 띄운다.
  // 화면 숨김은 UX일 뿐이며, 실제 차단은 서버(SecurityConfig /testprep/**, /api/**)가 한다.
  TP.interceptProtectedLinks = function () {
    document.addEventListener('click', e => {
      const a = e.target.closest && e.target.closest('a[href^="/testprep/"]');
      if (!a || TP.user) return;
      e.preventDefault();
      TP.openLoginModal(a.getAttribute('href'));
    });
  };

  document.addEventListener('DOMContentLoaded', async () => {
    if (TP.isApp()) return; // 앱 화면에는 회원 로그인 창을 띄우지 않는다
    TP.interceptProtectedLinks();
    await TP.loadMe();
    const params = new URLSearchParams(location.search);
    const returnUrl = TP.safeReturn(params.get('returnUrl'));
    if (params.get('login') === 'required' && !TP.user) TP.openLoginModal(returnUrl);
    else if (TP.user && returnUrl) location.href = returnUrl;
  });
})();
