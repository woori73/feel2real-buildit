(function () {
  'use strict';

  const LETTERS = ['A', 'B', 'C', 'D', 'E', 'F'];
  const MC_TYPES = ['COMPLETE_THE_WORDS', 'READ_DAILY_LIFE', 'READ_PASSAGE', 'LISTEN_RESPONSE',
    'LISTEN_CONVERSATION', 'LISTEN_ANNOUNCEMENT', 'LISTEN_TALK', 'VOCAB_E2S', 'VOCAB_S2E', 'VOCAB_CLOZE', 'AP_LANG_READING', 'AP_LANG_WRITING'];

  let attempt = null;
  let questions = [];
  let groups = []; // 한 화면에 함께 보이는 문항 묶음(TP.groupQuestions) — 이전/다음은 묶음 단위로 움직인다.
  let answers = {}; // questionId -> value
  let dirty = new Set();
  let current = 0;
  let deadlineEpoch = 0;
  let timerId = null;
  let submitting = false;
  let closing = false; // 시간이 다 되어 마지막 답을 저장하고 있는 중
  let korean = false; // 한국어 응시 화면(TP.isKoreanRun) — 예비고1·내신 시험이거나 재원생 앱
  let enOnly = false; // AP 실전 3회부터는 실제 시험처럼 영어만(TP.isEnglishOnlyRun)
  let L = TP.RUN_LABELS.en;

  const stage = document.getElementById('stage');
  const PLAYED_TEXT = '✓ Already played · 이미 재생했습니다';

  async function boot() {
    const id = new URLSearchParams(location.search).get('attempt');
    if (!id) { location.href = TP.homeUrl('/testprep/practice'); return; }
    applyLabels(null);
    try {
      // 회원 확인과 응시 읽기를 함께 보낸다(차례로 기다리지 않는다). 앱 첫 화면이 넘긴 시작 응답이 있으면 다시 받지 않는다.
      const handoff = TP.takeHandoff(id);
      const loaded = await Promise.all([TP.loadMe(), handoff ? Promise.resolve(handoff) : TP.api(TP.attemptsApi() + '/' + id)]);
      attempt = loaded[1];
    } catch (err) {
      if (err.status >= 502 && window.tpAgain) { window.tpAgain(); return; } // 서버를 새로 올리는 중
      stage.innerHTML = '<p class="lead">Cannot open this attempt: ' + TP.esc(err.message) + '<span class="ko">이 응시를 열 수 없습니다: ' + TP.esc(err.message) + '</span></p>';
      return;
    }
    if (attempt.status === 'SUBMITTED') { location.href = TP.reviewUrl(attempt.attemptId); return; }
    if (attempt.kind === 'SAT') { location.href = TP.runUrl('SAT', attempt.attemptId); return; }
    questions = attempt.questions;
    groups = TP.groupQuestions(questions);
    answers = {};
    questions.forEach(q => { answers[q.questionId] = attempt.savedAnswers[q.questionId] || null; });
    deadlineEpoch = Date.now() + attempt.remainingSec * 1000;
    applyLabels(attempt.kind);
    document.getElementById('exam-title').textContent = attempt.title;
    TP.markNav(document, TP.navHref(attempt.kind));
    renderTabs();
    renderQuestion();
    startTimer();
    setInterval(flushDirty, 15000);
    window.addEventListener('beforeunload', () => { flushDirty().catch(() => {}); });
  }

  // 머리(제출 버튼·진행)와 불러오는 중 글자를 시험 종류에 맞는 말로(TP.runLabels).
  function applyLabels(kind) {
    enOnly = !!attempt && TP.isEnglishOnlyRun(attempt.examCode);
    korean = !enOnly && TP.isKoreanRun(kind);
    L = enOnly ? TP.RUN_LABELS.en : TP.runLabels(kind);
    if (stage.classList) stage.classList.toggle('en-only', enOnly);
    document.getElementById('btn-submit').textContent = L.submit;
    if (!attempt && korean) { // 영어 화면은 템플릿 글자(영어 + 한국어 보조) 그대로
      document.getElementById('exam-title').textContent = L.title;
      document.getElementById('progress').textContent = L.answered(0, 0);
      stage.innerHTML = '<p class="lead" style="margin-top:30px">' + TP.esc(L.loading) + '</p>';
    }
  }

  function startTimer() {
    const el = document.getElementById('timer');
    const tick = () => {
      const total = Math.max(0, Math.floor((deadlineEpoch - Date.now()) / 1000));
      if (sectionTimed() && mcOver(total) && questions[current].section === 'MC') {
        current = questions.findIndex(q => q.section === 'ESSAY'); flushDirty(); renderTabs(); renderQuestion();
        alert(enOnly ? 'Time is up for Section I. Moving on to Section II.' : '객관식 시간이 끝나 ' + (questions.some(q => TP.isFrq(q.taskType)) ? '서술형으로' : '에세이로') + ' 넘어갑니다.');
      }
      const left = sectionTimed() ? TP.apLeft(total, questions[current].section, TP.apEssaySec(questions)) : total;
      const m = String(Math.floor(left / 60)).padStart(2, '0');
      const s = String(left % 60).padStart(2, '0');
      el.textContent = m + ':' + s;
      el.classList.toggle('low', left <= 120);
      if (left <= 0 && !submitting && !closing) {
        closing = true; // 녹음을 끝내고 마지막 답까지 저장한 다음에 제출한다.
        stopRecording().then(flushDirty).then(() => { submitting = true; return doSubmit(true); }).catch(() => {}).then(() => { closing = false; });
      }
    };
    tick();
    timerId = setInterval(tick, 1000);
  }

  // AP 전체 응시: 객관식 60분 → 에세이 135분. 객관식 시간이 끝나면 객관식으로 돌아갈 수 없다. 틀린 문항만 다시 풀 때는 나누지 않는다.
  function sectionTimed() { return !!attempt && attempt.kind === 'AP' && sections().includes('MC') && sections().includes('ESSAY'); }
  function mcOver(total) { return TP.apLeft(total, 'MC', TP.apEssaySec(questions)) <= 0; }
  function secondsLeft() { return Math.max(0, Math.floor((deadlineEpoch - Date.now()) / 1000)); }

  // 탭 묶음: TOEIC은 Part별, 그 밖은 영역별(TP.groupOf).
  function sections() {
    const seen = [];
    questions.forEach(q => { const g = TP.groupOf(q); if (!seen.includes(g)) seen.push(g); });
    return seen;
  }

  function renderTabs() {
    const tabs = document.getElementById('sec-tabs');
    tabs.innerHTML = sections().map(s => '<button class="sec-tab" data-sec="' + TP.esc(s) + '"' + (s === 'MC' && sectionTimed() && mcOver(secondsLeft()) ? ' disabled' : '') + '>' + TP.esc(TP.sectionName(s, korean)) + '</button>').join('');
    tabs.querySelectorAll('[data-sec]').forEach(b => b.addEventListener('click', () => {
      if (b.dataset.sec === 'MC' && sectionTimed() && mcOver(secondsLeft())) return;
      const first = questions.findIndex(q => TP.groupOf(q) === b.dataset.sec);
      if (first >= 0) { current = first; renderQuestion(); }
    }));
  }

  function markTab() {
    document.querySelectorAll('.sec-tab').forEach(b => b.classList.toggle('active', b.dataset.sec === TP.groupOf(questions[current])));
    const done = Object.entries(answers).filter(([, v]) => v !== null && v !== undefined && v !== '').length;
    document.getElementById('progress').textContent = L.answered(done, questions.length);
  }

  function isMC(q) { return q.choices.length > 0 && (MC_TYPES.includes(q.taskType) || /^AP_[A-Z0-9]+_MC$/.test(q.taskType) || TP.toeicPart(q.taskType) != null); }

  // 듣기 칸: 재생 버튼 하나 + ([[show]] 뒤의 표·그림이 있으면) 시각자료. 대본은 보여 주지 않는다.
  // TOEIC은 묶음당 한 번만 재생한다(TP.playsOnce) — 이미 재생했으면 버튼이 꺼져 있다.
  function listenHtml(q) {
    const once = TP.playsOnce(q);
    const played = once && TP.isPlayed(TP.playedKey(attempt.attemptId, q.questionId));
    const shown = TP.visibleBody(q);
    return '<div class="audio-row"><button class="btn btn-outline btn-sm" data-tts' + (played ? ' disabled' : '') + '>' + (played ? PLAYED_TEXT : TP.esc(L.play)) + '</button>'
      + '<span class="saved-note">' + (TP.recordingUrl(q)
        ? 'Computer-generated voices. The real test uses human speakers.<span class="ko">컴퓨터로 만든 음성입니다. 실제 시험은 사람이 읽은 녹음을 사용합니다.</span>'
        : 'Practice mode: browser speech. The real test uses recorded audio.<span class="ko">연습 모드: 브라우저 음성입니다. 실제 시험에서는 녹음된 음성을 사용합니다.</span>')
      + (once ? '<span class="ko" id="tts-note">' + (played ? '이미 재생했습니다.' : '실제 시험처럼 한 번만 재생됩니다.') + '</span>' : '')
      + '</span></div>'
      + (shown ? '<div class="q-body q-visual">' + TP.richBody(shown) + '</div>' : '');
  }

  function passageHtml(q) {
    return '<div class="q-body">' + TP.richBody(TP.visibleBody(q)) + '</div>';
  }

  // AP 1~2회: 문항마다 누르면 펼쳐지는 한국어 해설. 3회부터는 서버가 자료를 보내지 않는다.
  function helpHtml(q) { return attempt.kind === 'AP' ? TP.koHelpHtml(q.koHelpJson) : ''; }

  // 문항의 답 칸(선택지·문장 만들기·쓰기·말하기).
  function answerHtml(q) {
    if (isMC(q)) {
      return '<div class="opts">' + q.choices.map((c, i) => `
        <label class="opt ${answers[q.questionId] === LETTERS[i] ? 'sel' : ''}" data-letter="${LETTERS[i]}" data-q="${q.questionId}">
          <input type="radio" name="q${q.questionId}" value="${LETTERS[i]}" data-q="${q.questionId}" ${answers[q.questionId] === LETTERS[i] ? 'checked' : ''}>
          <span><strong>${LETTERS[i]}.</strong> ${TP.esc(c)}</span></label>`).join('') + '</div>';
    } else if (q.taskType === 'COMPLETE_THE_WORDS') {
      // 실전처럼 빠진 글자를 직접 쓴다(2026-12-27). 낱말 전체를 써도 맞다.
      return '<input type="text" class="ctw-input" data-ctw="' + q.questionId + '" value="' + TP.esc(answers[q.questionId] || '') + '"'
        + ' autocomplete="off" autocapitalize="off" autocorrect="off" spellcheck="false" inputmode="text"'
        + ' placeholder="' + TP.esc(korean ? '빠진 글자 입력' : 'Type the missing letters') + '" aria-label="' + TP.esc(korean ? '빠진 글자' : 'Missing letters') + '">';
    } else if (TP.isFrq(q.taskType)) {
      return window.TPFrq.html(q.taskType === 'AP_PSYCH_FRQ');
    } else if (q.taskType === 'BUILD_SENTENCE') {
      return buildSentenceHtml(q);
    } else if (q.taskType === 'WRITE_EMAIL' || q.taskType === 'WRITE_DISCUSSION' || TP.isEssay(q.taskType)) {
      return '<textarea class="answer' + (q.section === 'ESSAY' ? ' answer-essay' : '') + '" id="wta" placeholder="Type your response…' + (enOnly ? '' : ' / 답변을 입력하세요…') + '">' + TP.esc(answers[q.questionId] || '') + '</textarea>'
        + '<p class="saved-note" id="wc"></p>'
        + '<p class="saved-note">You will get an estimated score and corrections after you submit.<span class="ko">제출하면 예상 점수와 첨삭을 받습니다.</span></p>';
    } else if (q.taskType === 'SPEAK_REPEAT' || q.taskType === 'SPEAK_INTERVIEW') {
      return '<div class="audio-row">'
        + '<button class="btn btn-outline btn-sm" id="rec-btn">● 녹음 시작 · Record</button>'
        + '<span class="saved-note" id="rec-state"></span></div>'
        + '<audio id="playback" controls ' + (answers[q.questionId] ? '' : 'hidden ') + 'src="' + TP.esc(answers[q.questionId] || '') + '"></audio>'
        + '<p class="saved-note">You will get an estimated score after you submit.<span class="ko">제출하면 녹음을 듣고 예상 점수와 고칠 점을 알려 줍니다.</span></p>';
    } else if (q.choices.length > 0) {
      return '<div class="opts">' + q.choices.map((c, i) => `
        <label class="opt" data-letter="${LETTERS[i]}" data-q="${q.questionId}"><input type="radio" name="q${q.questionId}" value="${LETTERS[i]}" data-q="${q.questionId}">
        <span><strong>${LETTERS[i]}.</strong> ${TP.esc(c)}</span></label>`).join('') + '</div>';
    }
    return '';
  }

  // AP 에세이: 왼쪽에 자료·지문, 오른쪽에 과제와 답 칸. 항목별 서술형은 왼쪽에 문제, 오른쪽에 답 칸.
  function essayHtml(q) {
    if (TP.isFrq(q.taskType)) return '<div class="q-group q-group-read"><div class="q-group-passage"><div class="q-card"><div class="q-type">' + TP.esc(TP.runQuestionLabel(q, current, questions.length, korean)) + '</div>'
      + (q.bodyText ? q.taskType === 'AP_PSYCH_FRQ' ? TP.sourceHeads(passageHtml(q)) : passageHtml(q) : '') + '<p class="q-prompt" style="white-space:pre-line">' + TP.esc(q.prompt) + '</p></div></div><div class="q-group-items"><div class="q-card">' + answerHtml(q) + '<p class="saved-note" id="save-note"></p></div></div></div>';
    const task = '<div class="q-card"><div class="q-type">' + TP.esc(TP.runQuestionLabel(q, current, questions.length, korean)) + '</div>'
      + '<p class="q-prompt" style="white-space:pre-line">' + TP.esc(q.prompt) + '</p>' + answerHtml(q) + '<p class="saved-note" id="save-note"></p></div>';
    if (!q.bodyText) return task;
    return '<div class="q-group q-group-read"><div class="q-group-passage">' + passageHtml(q) + '</div><div class="q-group-items">' + task + '</div></div>';
  }

  // 묶음이 아닌 문항 하나(기존 화면 그대로).
  function singleHtml(q) {
    if (TP.isEssay(q.taskType) || TP.isFrq(q.taskType)) return essayHtml(q);
    // TOEIC 읽기(Part 6·7)는 실제 시험지처럼 지문을 먼저 보여 주고 그 아래에 질문을 둔다.
    const passageFirst = TP.toeicPart(q.taskType) != null && q.audioMode !== 'TTS' && q.bodyText;
    let inner = '<div class="q-card"><div class="q-type">' + TP.esc(TP.runQuestionLabel(q, current, questions.length, korean)) + '</div>'
      + (passageFirst ? passageHtml(q) : '')
      + '<p class="q-prompt">' + TP.promptHtml(q.prompt) + '</p>';

    if (passageFirst) {
      // 지문은 위에서 이미 그렸다.
    } else if (q.audioMode === 'TTS' && q.bodyText) {
      inner += listenHtml(q);
    } else if (q.bodyText) {
      inner += passageHtml(q);
    }
    return inner + answerHtml(q) + helpHtml(q) + '<p class="saved-note" id="save-note"></p></div>';
  }

  // 묶음(같은 지문·대본을 쓰는 이웃 문항들)을 한 화면에: 지문(읽기) 또는 재생 버튼 하나(듣기) + 문항들.
  // 읽기 묶음은 넓은 화면에서 왼쪽 지문 / 오른쪽 문항 2단이다(testprep.css의 .q-group-read).
  function groupHtml(group) {
    const first = group.questions[0];
    const listening = first.audioMode === 'TTS';
    return '<div class="q-group ' + (listening ? 'q-group-listen' : 'q-group-read') + '"><div class="q-group-passage">'
      + (listening
        ? '<div class="q-card"><div class="q-type">' + TP.esc(TP.runGroupLabel(group, questions.length, korean)) + '</div>' + listenHtml(first) + '</div>'
        : passageHtml(first))
      + '</div><div class="q-group-items">'
      + group.questions.map((q, i) => '<div class="q-card"><div class="q-type">' + TP.esc(TP.runQuestionLabel(q, group.start + i, questions.length, korean)) + '</div>'
        + '<p class="q-prompt">' + TP.promptHtml(q.prompt) + '</p>' + answerHtml(q) + helpHtml(q) + '</div>').join('')
      + '<p class="saved-note" id="save-note"></p></div></div>';
  }

  // 지금 문항(current)이 들어 있는 묶음의 자리.
  function groupIndex() {
    return groups.findIndex(g => current >= g.start && current < g.start + g.questions.length);
  }

  function renderQuestion() {
    const gi = groupIndex();
    const group = groups[gi];
    if (!group) return;
    TP.stopSpeech(); // 문항·탭을 옮기면 앞 문항의 음성을 멈춘다.
    stopRecording(); // 녹음 중이면 여기서 끝내고 그 문항의 답으로 저장한다.
    stage.innerHTML = (group.questions.length > 1 ? groupHtml(group) : singleHtml(group.questions[0]))
      + '<div class="q-pager"><button class="btn btn-outline" id="prev"' + (gi === 0 ? ' disabled' : '') + '>' + TP.esc(L.prev) + '</button>'
      + '<button class="btn btn-primary" id="next">' + TP.esc(gi === groups.length - 1 ? L.reviewSubmit : L.next) + '</button></div>';
    // 읽기 묶음의 지문 칸이 위쪽 고정 머리(메뉴 + 시험 머리) 바로 아래에 붙도록 그 높이를 알려 준다.
    const head = document.querySelector ? document.querySelector('.run-head') : null;
    if (head && stage.style) stage.style.setProperty('--tp-sticky-top', Math.round(head.getBoundingClientRect().bottom + 10) + 'px');
    if (TP.apFormat(group.questions[0].taskType)) TP.typeset(stage);
    bindQuestion(group.questions[0]);
    markTab();
  }

  function buildSentenceHtml(q) {
    const saved = (answers[q.questionId] || '').split(/\s+/).filter(Boolean);
    const pool = TP.shuffleChips(q.choices, q.questionId); // 칩이 정답 순서대로 들어 있는 세트가 있어 화면에서는 섞어 보여 준다.
    saved.forEach(w => { const i = pool.indexOf(w); if (i >= 0) pool.splice(i, 1); });
    return '<div class="sentence-box" id="sbox">' + saved.map(w => '<button class="chip" data-placed="' + TP.esc(w) + '">' + TP.esc(w) + '</button>').join('') + '</div>'
      + '<div class="chips" id="cpool">' + pool.map(w => '<button class="chip" data-word="' + TP.esc(w) + '">' + TP.esc(w) + '</button>').join('') + '</div>'
      + '<p class="saved-note">Tap words in order. Tap a placed word to remove it. End the sentence with its punctuation word.<span class="ko">단어를 순서대로 탭하세요. 배치한 단어를 탭하면 제거됩니다. 문장부호 단어로 문장을 마무리하세요.</span></p>';
  }

  function bindQuestion(q) {
    const tts = stage.querySelector('[data-tts]');
    if (tts) tts.addEventListener('click', () => {
      const key = TP.playedKey(attempt.attemptId, q.questionId);
      if (TP.playsOnce(q) && TP.isPlayed(key)) return;
      if (!speak(q) || !TP.playsOnce(q)) return;
      // TOEIC: 한 번 재생하면 버튼을 끈다(재생 중 문항을 옮겨 멈춘 뒤에도 다시 재생할 수 없다).
      TP.markPlayed(key);
      tts.disabled = true;
      tts.textContent = PLAYED_TEXT;
      const note = document.getElementById('tts-note');
      if (note) note.textContent = '이미 재생했습니다.';
    });

    // 선택지는 문항별로(data-q) 답을 저장한다 — 묶음 화면에는 여러 문항의 선택지가 함께 있다.
    stage.querySelectorAll('.opt input').forEach(r => r.addEventListener('change', () => {
      setAnswer(Number(r.dataset.q), r.value);
      stage.querySelectorAll('.opt[data-q="' + r.dataset.q + '"]').forEach(o => o.classList.toggle('sel', o.contains(r) && r.checked));
    }));

    // 낱말 완성 칸도 문항별로(data-ctw) 저장한다 — 지문 묶음 화면에는 빈칸 여러 개가 함께 있다.
    stage.querySelectorAll('input[data-ctw]').forEach(inp => inp.addEventListener('input', () => {
      setAnswer(Number(inp.dataset.ctw), inp.value.trim());
    }));

    const frq = document.querySelector && document.querySelector('.frq');
    if (frq) window.TPFrq.bind(frq, answers[q.questionId], v => setAnswer(q.questionId, v));

    const wta = document.getElementById('wta');
    if (wta) {
      const wc = document.getElementById('wc');
      wta.addEventListener('input', () => { wc.textContent = wta.value.trim().split(/\s+/).filter(Boolean).length + ' words'; setAnswer(q.questionId, wta.value); });
      wc.textContent = (answers[q.questionId] || '').trim().split(/\s+/).filter(Boolean).length + ' words';
    }

    const sbox = document.getElementById('sbox');
    if (sbox) {
      sbox.parentElement.querySelectorAll('.chip').forEach(bindChip);
      setAnswer(q.questionId, currentSentence(sbox), true);
    }

    const recBtn = document.getElementById('rec-btn');
    if (recBtn) bindRecorder(q, recBtn);

    const go = gi => { current = groups[gi].start; renderQuestion(); if (window.scrollTo) window.scrollTo(0, 0); };
    document.getElementById('prev').addEventListener('click', () => { flushDirty(); const gi = groupIndex();
      if (gi > 0 && !(sectionTimed() && groups[gi - 1].questions[0].section === 'MC' && mcOver(secondsLeft()))) go(gi - 1); });
    document.getElementById('next').addEventListener('click', () => {
      flushDirty();
      const gi = groupIndex();
      if (gi < groups.length - 1) go(gi + 1); else submitFlow();
    });
  }

  function bindChip(chip) {
    chip.addEventListener('click', () => {
      const sbox = document.getElementById('sbox');
      const cpool = document.getElementById('cpool');
      if (chip.dataset.placed !== undefined) {
        const back = document.createElement('button');
        back.className = 'chip'; back.dataset.word = chip.dataset.placed; back.textContent = chip.dataset.placed;
        cpool.appendChild(back); bindChip(back); chip.remove();
      } else {
        const placed = document.createElement('button');
        placed.className = 'chip'; placed.dataset.placed = chip.dataset.word; placed.textContent = chip.dataset.word;
        sbox.appendChild(placed); bindChip(placed); chip.remove();
      }
      const q = questions[current];
      setAnswer(q.questionId, currentSentence(sbox));
    });
  }

  function currentSentence(sbox) {
    return Array.from(sbox.querySelectorAll('.chip')).map(c => c.dataset.placed).join(' ');
  }

  // 지금 하고 있는 녹음. 문항을 옮기거나 제출할 때 이것으로 끝내고, 저장될 때까지 기다린다.
  let activeRecording = null;
  function stopRecording() { return activeRecording ? activeRecording.stop() : Promise.resolve(); }

  function bindRecorder(q, btn) {
    const state = document.getElementById('rec-state');
    const player = document.getElementById('playback');
    let mine = null, asking = false;
    if (!navigator.mediaDevices || !window.MediaRecorder) {
      state.textContent = 'Recording is not supported in this browser — ask your tutor about alternatives.';
      btn.disabled = true; return;
    }
    btn.addEventListener('click', async () => {
      if (mine) { mine.stop(); return; }
      if (asking) return;
      asking = true;
      try {
        const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
        if (btn.isConnected === false) { stream.getTracks().forEach(t => t.stop()); return; } // 허용을 누르기 전에 다른 문항으로 갔다.
        TP.stopSpeech(); // 문제 소리가 녹음에 섞이지 않게 한다.
        mine = startRecording(q, stream, btn, state, player, () => { mine = null; });
      } catch (e) {
        state.textContent = '마이크를 쓸 수 없습니다. 화면에 떠 있는 다른 앱을 닫고 다시 눌러 「허용」을 골라 주세요. · Microphone permission denied.';
      } finally { asking = false; }
    });
  }

  function startRecording(q, stream, btn, state, player, ended) {
    const chunks = [];
    const rec = new MediaRecorder(stream);
    let saved, clock = 0, sec = 0;
    const done = new Promise(resolve => { saved = resolve; });
    const me = { stop() { if (rec.state !== 'inactive') rec.stop(); return done; } };
    rec.ondataavailable = e => chunks.push(e.data);
    rec.onstop = async () => {
      clearInterval(clock);
      stream.getTracks().forEach(t => t.stop());
      btn.textContent = '● 다시 녹음 · Record again';
      btn.classList.remove('rec-on');
      state.textContent = 'Saving… / 저장 중';
      ended();
      try {
        const blob = await TP.speechBlob(new Blob(chunks, { type: (rec.mimeType || 'audio/webm').split(';')[0] }));
        if (blob.size > 3_000_000) { state.textContent = 'Recording too long (>90s?) — please re-record shorter.'; return; }
        const data = await dataUrl(blob);
        setAnswer(q.questionId, data);
        player.src = data; player.hidden = false;
        state.textContent = 'Saved ✓ 저장됨';
      } catch (e) {
        state.textContent = '녹음을 저장하지 못했습니다. 다시 녹음해 주세요.';
      } finally {
        if (activeRecording === me) activeRecording = null;
        saved();
      }
    };
    rec.start();
    activeRecording = me;
    btn.textContent = '■ 녹음 끝내기 · Stop';
    btn.classList.add('rec-on');
    const show = () => { state.textContent = '녹음 중 ' + sec + '초 · 다 말했으면 「■ 녹음 끝내기」를 누르세요 (최대 90초)'; };
    show();
    clock = setInterval(() => { sec += 1; if (sec >= 90) me.stop(); else show(); }, 1000);
    return me;
  }

  function dataUrl(blob) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result);
      reader.onerror = () => reject(reader.error);
      reader.readAsDataURL(blob);
    });
  }

  // 녹음이 있으면 번호·디렉션에 이어 녹음을 틀고, 없거나 받지 못하면 브라우저 음성으로 읽는다.
  function speak(q) {
    const url = TP.recordingUrl(q);
    if (!url) return speakByBrowser(q);
    TP.playRecording(TP.introUrls(groups[groupIndex()]).concat(url), () => speakByBrowser(q));
    return true;
  }

  // 대본을 화자 차례·문장 덩어리로 나눈 발화 목록(TP.speechQueue)을 순서대로 큐에 넣는다. 화자 꼬리표는 읽지 않는다.
  // 재생을 시작했으면 true, 음성을 지원하지 않는 브라우저면 false.
  function speakByBrowser(q) {
    if (!('speechSynthesis' in window)) { alert('This browser cannot speak audio.'); return false; }
    window.speechSynthesis.cancel();
    TP.speechQueue(q).forEach(part => {
      const u = new SpeechSynthesisUtterance(part.text);
      u.lang = 'en-US'; u.rate = 0.95; u.pitch = part.pitch;
      window.speechSynthesis.speak(u);
    });
    return true;
  }

  function setAnswer(questionId, value, silent) {
    answers[questionId] = value;
    dirty.add(questionId);
    markTab();
    if (!silent) scheduleFlush();
  }

  let flushTimer = null;
  function scheduleFlush() { clearTimeout(flushTimer); flushTimer = setTimeout(flushDirty, 600); }

  // 저장 요청을 직렬화한다. 다음/제출 버튼이 flushDirty()를 await하지 않아도, 이후 submitFlow의 flushDirty()가
  // 앞선 저장이 끝날 때까지 기다리므로 제출(POST)이 마지막 답안 저장(PUT)과 겹치지 않는다.
  async function flushOnce() {
    if (!dirty.size || submitting) return;
    const ids = Array.from(dirty);
    for (const id of ids) {
      dirty.delete(id);
      try {
        const body = JSON.stringify({ questionId: id, answerText: answers[id] });
        await TP.untilServed(() => TP.api(TP.attemptsApi() + '/' + attempt.attemptId + '/answers', { method: 'PUT', body }));
        const note = document.getElementById('save-note');
        if (note) note.textContent = L.saved;
      } catch (e) { dirty.add(id); return; }
    }
  }

  const flushDirty = TP.serialize(flushOnce);

  async function submitFlow() {
    submitting = false;
    await stopRecording(); // 녹음 중에 바로 제출해도 그 답이 빠지지 않는다.
    await flushDirty();
    const unanswered = questions.filter(q => !answers[q.questionId]).length;
    if (unanswered > 0 && !confirm(unanswered + ' question(s) are unanswered. Submit anyway?' + (enOnly ? '' : '\n\n미답변 문항이 ' + unanswered + '개 있습니다. 그래도 제출할까요?'))) { submitting = false; return; }
    submitting = true;
    doSubmit(false);
  }

  async function doSubmit(auto) {
    TP.stopSpeech(); // 제출하면 읽던 음성을 멈춘다.
    try {
      const card = await TP.untilServed(() => TP.api(TP.attemptsApi() + '/' + attempt.attemptId + '/submit', { method: 'POST', body: JSON.stringify({}) }));
      clearInterval(timerId);
      showScorecard(card, auto);
    } catch (e) { submitting = false; alert('Submit failed: ' + e.message + '\n제출 실패: ' + e.message); }
  }

  function showScorecard(card, auto) {
    if (card.kind === 'TOEIC') { showToeicScorecard(card, auto); return; }
    if (card.kind === 'AP') { stage.innerHTML = TP.apScorecardHtml(card, auto, questions.some(q => TP.isFrq(q.taskType))); document.getElementById('btn-submit').disabled = true; return; }
    if (card.kind === 'PREHIGH') { stage.innerHTML = TP.preHighScorecardHtml(card, auto); document.getElementById('btn-submit').disabled = true; return; }
    const rows = (card.sections || []).map(s =>
      '<tr><td>' + TP.esc(s.section) + '</td><td>' + (s.band != null ? 'Band ' + s.band : card.kind === 'PRACTICE' && s.answered ? 'scoring… / 채점 중' : '—')
      + '</td><td>' + (s.accuracy != null ? s.accuracy + '%' : '—')
      + '</td><td>' + s.correct + '/' + s.autoCount + ' auto · ' + s.totalCount + ' total</td></tr>').join('');
    stage.innerHTML = `<div class="q-card" style="text-align:center">
      <div class="q-type">${auto ? 'Auto-submitted at time limit' : 'Submitted'}</div>
      <div class="band-big">${card.overallBand != null ? 'Band ' + card.overallBand : 'No auto score'}</div>
      <p class="lead">overall internal estimate${card.accuracy != null ? ' · accuracy ' + card.accuracy + '%' : ''}<span class="ko">종합 내부 추정치${card.accuracy != null ? ' · 정답률 ' + card.accuracy + '%' : ''}</span></p>
      <div class="table-scroll" style="margin:16px 0"><table class="tp"><tr><th>Section<span class="ko">영역</span></th><th>Band<span class="ko">밴드</span></th><th>Accuracy<span class="ko">정답률</span></th><th>Auto-scored<span class="ko">자동 채점</span></th></tr>${rows}</table></div>
      <p class="disclaimer" style="display:inline-block">${TP.esc(card.bandDisclaimer)}<span class="ko" style="color:#7a5300">TestPrep 내부 밴드 추정치 — 공식 ETS TOEFL iBT 점수가 아닙니다.</span></p>
      ${card.kind === 'PRACTICE' ? '<p class="lead">Writing and speaking scores will appear on the review page.<span class="ko">쓰기·말하기 점수와 첨삭은 해설 화면에 채점되는 대로 나타납니다.</span></p>' : ''}
      <div style="margin-top:16px;display:flex;gap:10px;justify-content:center">
        <a class="btn btn-primary" href="${TP.esc(TP.reviewUrl(card.attemptId))}">Review answers &amp; explanations</a>
        <a class="btn btn-outline" href="${TP.esc(TP.homeUrl('/testprep/scores'))}">${TP.isApp() ? '앱 첫 화면' : 'My Scores'}</a>
      </div></div>`;
    document.getElementById('btn-submit').disabled = true;
  }

  // TOEIC: 밴드 대신 영역별 추정 점수(5~495)와 정답 수를 보여 준다.
  function showToeicScorecard(card, auto) {
    stage.innerHTML = TP.toeicScorecardHtml(card, auto);
    document.getElementById('btn-submit').disabled = true;
  }

  document.getElementById('btn-submit').addEventListener('click', submitFlow);
  boot();
})();
