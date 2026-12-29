(function () {
  'use strict';
  const LETTERS = ['A', 'B', 'C', 'D', 'E', 'F'];
  const box = document.getElementById('rv-items');
  // exam_check.js가 없는 곳(예: 단위 테스트의 가짜 화면)에서는 점검 기능 없이 예전 해설만 그린다.
  const ExamCheck = window.ExamCheck || {
    mode: () => null, reviewApi: own => own, backUrl: () => null, decorate: () => {},
    isBlank: it => !it || it.yourAnswer == null || String(it.yourAnswer).trim() === '',
    isWrong: it => !!it && it.autoScore !== false && it.correctAnswer != null && String(it.correctAnswer).trim() !== '' && it.isCorrect !== true
  };

  // 채점 중인 문항이 있으면 4초마다 다시 읽어 그 칸과 밴드만 바꾼다(최대 15분).
  function followScores(rv, aiHtml, drawBands, load, left = 225) {
    if (!left || !rv.items.some(it => it.ai && it.ai.status === 'PENDING')) return;
    setTimeout(async () => {
      let next = rv;
      try {
        next = await load();
        next.items.forEach((it, i) => {
          const was = rv.items[i] && rv.items[i].ai, slot = it.ai && box.querySelector('[data-ai="' + it.questionId + '"]');
          if (slot && (!was || was.status !== it.ai.status)) { slot.innerHTML = aiHtml(it); if (TP.isCalc(it.taskType)) TP.typeset(slot); }
        });
        drawBands(next);
      } catch (e) { /* 잠깐 끊긴 것이면 다음 번에 다시 읽는다 */ }
      followScores(next, aiHtml, drawBands, load, left - 1);
    }, 4000);
  }

  // 고쳐 쓴 답을 다시 채점한다. 처음 점수는 그대로 두고 아래에 새 결과를 보여 준다.
  let wallet = null;
  async function rewrite(btn, attemptId) {
    const card = btn.closest('[data-ai]'), out = card.querySelector('[data-rewrite-result]');
    const area = card.querySelector('textarea');
    if (area.hidden) {
      const own = btn.closest('.review-item').querySelector('[data-own]');
      area.value = own ? own.textContent : ''; area.hidden = false; area.focus();
      btn.disabled = true;
      try { wallet = await TP.api(TP.attemptsApi().replace(/attempts$/, 'points')); } catch (e) { out.textContent = e.message; }
      btn.disabled = false; btn.textContent = TP.rewriteLabel(wallet);
      return;
    }
    btn.disabled = true; out.textContent = '채점 중… 20초쯤 걸립니다.';
    try {
      const ai = await TP.api(TP.attemptsApi() + '/' + attemptId + '/rewrite/' + card.dataset.ai, { method: 'POST', body: JSON.stringify({ text: area.value, price: wallet && wallet.rewrite || null }) });
      out.innerHTML = '<strong>고친 글</strong>' + TP.aiScoreHtml(ai, false, card.dataset.task);
    } catch (e) { out.textContent = e.message; }
    btn.disabled = false;
  }

  async function boot() {
    const id = new URLSearchParams(location.search).get('attempt');
    // 강사 함께 점검 화면(/dashboard/exam-results/{id}/review)은 응시 기록의 해설 API를 쓴다(ExamCheck.reviewApi).
    const staff = ExamCheck.mode() === 'staff';
    if (!id && !staff) { box.innerHTML = '<p class="lead">No attempt specified.<span class="ko">응시 기록이 지정되지 않았습니다.</span></p>'; return; }
    await TP.loadMe();
    let rv;
    try {
      rv = await TP.api(ExamCheck.reviewApi(TP.attemptsApi() + '/' + id + '/review'));
    } catch (err) { box.innerHTML = '<p class="lead">Cannot load review: ' + TP.esc(err.message) + '<span class="ko">복습 화면을 불러오지 못했습니다: ' + TP.esc(err.message) + '</span></p>'; return; }

    const titleEl = document.getElementById('rv-title');
    titleEl.innerHTML = TP.esc(rv.examTitle) + '<span class="ko">정답 복습</span>';
    const wrongAll = rv.items.filter(ExamCheck.isWrong);
    const blankCount = wrongAll.filter(ExamCheck.isBlank).length;
    document.getElementById('rv-sub').innerHTML =
      TP.esc((rv.submittedAt || '') + ' · ' + rv.items.length + ' questions' + (rv.overtime ? ' · submitted after time limit' : ''))
      + '<span class="ko">' + TP.esc(rv.submittedAt || '') + ' · 문항 ' + rv.items.length + '개 · 오답 ' + (wrongAll.length - blankCount) + ' · 무응답 ' + blankCount
      + (rv.overtime ? ' · 시간 제한 종료 후 제출' : '') + '</span>';

    const isSat = rv.kind === 'SAT' && window.SATRich;
    const isToeic = rv.kind === 'TOEIC';
    const rich = t => isSat ? '<div class="sat-prompt sat-review-rich">' + SATRich.render(t) + '</div>' : TP.esc(t);
    const richInline = t => isSat ? SATRich.inline(t) : TP.esc(t);
    const SEC = { RW: 'Reading and Writing', MATH: 'Math' };
    const koHelpHtml = raw => {
      let h = null;
      try { h = raw ? JSON.parse(raw) : null; } catch (e) { h = null; }
      if (!h) return '';
      return '<details class="rv-kohelp"><summary>한글 해설 보기 (' + TP.esc(h.translationTitle || '해석') + ' · 어휘 · 풀이 · 전략)</summary>'
        + (h.translation ? '<h4>' + TP.esc(h.translationTitle || '한글 해석') + '</h4>' + SATRich.render(h.translation) : '')
        + '<h4>영어 어휘</h4><table class="help-vocab"><tbody>' + (h.vocab || []).map(v => '<tr><th>' + TP.esc(v[0]) + '</th><td>' + TP.esc(v[1]) + '</td></tr>').join('') + '</tbody></table>'
        + '<h4>풀이 설명</h4>' + SATRich.render(h.solution || '')
        + '<h4>풀이 전략</h4>' + SATRich.render(h.strategy || '') + '</details>';
    };
    if ((rv.kind === 'SAT' || rv.kind === 'AP') && TP.markNav) TP.markNav(document, TP.navHref(rv.kind));
    if (isSat) {
      // 오답만 다시 풀기(부분 응시)는 추정 점수가 없다(totalScaled = null) → 점수 자리에 정답 수를 보여 준다.
      const partial = rv.totalScaled == null;
      document.getElementById('rv-score').innerHTML =
        '<div class="stat-row">'
        + (partial
          ? '<div class="stat"><b>' + TP.correctCountText(rv.sections) + ' correct</b><span>wrong-answer retry — no score estimate<span class="ko">오답만 다시 풀기 — 정답 수(추정 점수 없음)</span></span></div>'
          : '<div class="stat"><b>' + rv.totalScaled + '</b><span>total (estimate, 400–1600)<span class="ko">합계(추정)</span></span></div>')
        + (rv.sections || []).map(s => '<div class="stat"><b>' + (s.scaled != null ? s.scaled : '—') + '</b><span>' + TP.esc(SEC[s.section] || s.section) + ' · ' + s.correct + '/' + s.autoCount + '</span></div>').join('')
        + '</div><p class="disclaimer">' + TP.esc(rv.bandDisclaimer) + '<span class="ko" style="color:#7a5300">F2R 내부 추정 점수 — College Board 공식 SAT 점수가 아닙니다.</span></p>';
    } else if (isToeic) {
      // TOEIC: 영역별 추정 점수(5~495)와 정답 수. ETS 환산표가 아니라 F2R 내부 추정치다.
      document.getElementById('rv-score').innerHTML =
        '<div class="stat-row">'
        + (rv.totalScaled == null ? '<div class="stat"><b>' + TP.correctCountText(rv.sections) + '</b><span>correct<span class="ko">맞힌 개수(추정 점수 없음)</span></span></div>'
          : '<div class="stat"><b>' + TP.esc(TP.scaledText(rv.totalScaled, rv.totalMax)) + '</b><span>total (estimate)<span class="ko">합계(추정)</span></span></div>')
        + (rv.sections || []).map(s => '<div class="stat"><b>' + (s.scaled == null ? s.accuracy + '%' : TP.esc(TP.scaledText(s.scaled, null))) + '</b><span>' + TP.esc(TP.TOEIC_SECTION_NAMES[s.section] || s.section) + ' · ' + s.correct + '/' + s.autoCount + '</span></div>').join('')
        + '</div>' + (rv.totalScaled == null ? '' : '<p class="disclaimer">' + TP.esc(rv.bandDisclaimer) + '<span class="ko" style="color:#7a5300">F2R 내부 추정 점수 — ETS 공식 TOEIC 점수가 아닙니다.</span></p>');
    } else if (rv.kind === 'AP') {
      drawBands(rv);
    } else if (rv.kind === 'PREHIGH') {
      // 예비고1 모의고사: 맞힌 문항 수만(토플 밴드 칸·문구 없음).
      document.getElementById('rv-score').innerHTML = TP.preHighScoreHtml(rv);
    } else drawBands(rv);
    function drawBands(rv) { document.getElementById('rv-score').innerHTML = rv.kind === 'AP' ? TP.apScoreHtml(rv, rv.items.some(i => TP.isFrq(i.taskType))) :
      '<div class="stat-row">'
      + '<div class="stat"><b>' + (rv.overallBand != null ? rv.overallBand : '—') + '</b><span>overall band (internal)<span class="ko">종합 밴드(내부)</span></span></div>'
      + '<div class="stat"><b>' + (rv.accuracy != null ? rv.accuracy + '%' : '—') + '</b><span>auto-score accuracy<span class="ko">자동 채점 정답률</span></span></div>'
      + (rv.sections || []).map(s => '<div class="stat"><b>' + (s.band != null ? s.band : '—') + '</b><span>' + TP.esc(s.section) + (s.autoCount ? ' · ' + s.correct + '/' + s.autoCount : '') + '</span></div>').join('')
      + '</div><p class="disclaimer">' + TP.esc(rv.bandDisclaimer) + '<span class="ko" style="color:#7a5300">TestPrep 내부 밴드 추정치 — 공식 ETS TOEFL iBT 점수가 아닙니다.</span></p>'; }

    // 지문·대본 칸(TOEIC·iBT). 듣기는 대본([[show]] 앞)을 글로, [[show]] 뒤의 표·그림은 시각자료로 보여 준다.
    const bodyHtml = it => {
      if (it.audioMode !== 'TTS') return '<div class="q-body">' + TP.richBody(TP.visibleBody(it)) + '</div>';
      const parts = TP.splitShown(it.bodyText);
      return '<div class="q-body">' + (isToeic ? '<strong>Script · 대본</strong>\n' : '') + TP.esc(parts.spoken) + '</div>'
        + (parts.shown ? '<div class="q-body q-visual">' + TP.richBody(parts.shown) + '</div>' : '');
    };
    // 틀린 객관식: 내가 고른 보기가 왜 틀렸는지를 해설 위에 따로 크게 보여 준다(해설에 그 보기 줄이 있을 때만).
    const pickedHtml = it => {
      if (!it.autoScore || it.isCorrect || !it.choices.length || it.taskType === 'BUILD_SENTENCE') return '';
      const reason = TP.pickedWrongReason(it.explanation, it.yourAnswer);
      return reason ? '<div class="rv-picked"><strong>✘ 내가 고른 (' + TP.esc(it.yourAnswer) + ')가 틀린 이유</strong><span>' + richInline(reason) + '</span></div>' : '';
    };
    const blank = it => !it.yourAnswer || !String(it.yourAnswer).trim();
    const aiHtml = it => TP.aiScoreHtml(it.ai, (/^WRITE_/.test(it.taskType) || TP.isEssay(it.taskType)) && !staff, it.taskType);
    // withBody = false: 묶음의 문항(지문·대본은 묶음 위에 한 번만 그렸다).
    const itemHtml = (it, idx, withBody) => {
      const verdict = !it.autoScore ? (it.ai || !blank(it) ? '' : '<span class="tag neutral">no answer<span class="ko">무응답</span></span>')
        : it.isCorrect ? '<span class="tag good">correct<span class="ko">정답</span></span>' : '<span class="tag bad">wrong<span class="ko">오답</span></span>';
      let answerHtml = '';
      if (it.choices.length && it.taskType !== 'BUILD_SENTENCE') {
        answerHtml = '<div class="opts">' + it.choices.map((c, i) => {
          const isKey = it.correctAnswer === LETTERS[i];
          const isYours = it.yourAnswer === LETTERS[i];
          const cls = isKey ? 'sel' : isYours ? 'yours-wrong' : '';
          // 보기를 누르면 그 보기의 해설(정답은 근거·풀이, 오답은 틀린 이유)이 바로 아래에 열린다.
          const why = TP.choiceReason(it.explanation, LETTERS[i], it.correctAnswer);
          const label = '<span><strong>' + LETTERS[i] + '.</strong> ' + richInline(c) + ' '
            + (isKey ? '✔ key / 정답' : '') + (isYours && !isKey ? ' ✘ (your answer / 당신의 답)' : '') + '</span>';
          if (!why) return '<div class="opt ' + cls + '">' + label + '</div>';
          return '<button type="button" class="opt opt-why ' + cls + '" data-why aria-expanded="false">' + label + '<em>해설</em></button>'
            + '<div class="rv-why' + (isKey ? ' is-key' : '') + '" hidden><strong>(' + LETTERS[i] + ')가 ' + (isKey ? '정답인' : '틀린') + ' 이유</strong>' + richInline(why) + '</div>';
        }).join('') + '</div>';
      } else if (it.taskType === 'BUILD_SENTENCE') {
        answerHtml = '<p style="margin:6px 0"><strong>Your order:</strong> ' + TP.esc(it.yourAnswer || '(blank)') + '<span class="ko">당신의 배열: ' + TP.esc(it.yourAnswer || '(비어 있음)') + '</span></p>'
          + '<p style="margin:6px 0"><strong>Correct:</strong> ' + TP.esc(it.correctAnswer || '—') + '<span class="ko">정답: ' + TP.esc(it.correctAnswer || '—') + '</span></p>';
      } else if (it.taskType === 'COMPLETE_THE_WORDS') {
        // 서답형 낱말 완성(2026-12-27): 정답 키 「빠진 글자|완성 낱말」.
        const parts = String(it.correctAnswer || '').split('|');
        const correct = parts[0] ? parts[0] + (parts[1] ? ' (' + parts[1] + ')' : '') : '—';
        answerHtml = '<p style="margin:6px 0"><strong>Your answer:</strong> ' + TP.esc(it.yourAnswer || '(blank)') + '<span class="ko">입력한 답: ' + TP.esc(it.yourAnswer || '(비어 있음)') + '</span></p>'
          + '<p style="margin:6px 0"><strong>Correct:</strong> ' + TP.esc(correct) + '<span class="ko">정답: ' + TP.esc(correct) + '</span></p>';
      } else if (it.taskType === 'SAT_MATH_SPR') {
        answerHtml = '<p style="margin:6px 0"><strong>Your answer:</strong> ' + TP.esc(it.yourAnswer || '(blank)') + '<span class="ko">입력한 답: ' + TP.esc(it.yourAnswer || '(비어 있음)') + '</span></p>'
          + '<p style="margin:6px 0"><strong>Accepted answers:</strong> ' + TP.esc((it.correctAnswer || '—').split('|').join(' or ')) + '<span class="ko">정답으로 인정하는 답</span></p>';
      } else {
        answerHtml = blank(it) ? '' : '<p style="margin:8px 0 2px"><strong>내 답</strong></p>' + (TP.isFrq(it.taskType) ? window.TPFrq.viewHtml(it.yourAnswer) : '<div class="q-body" data-own>' + TP.esc(it.yourAnswer) + '</div>');
      }
      return `<div class="q-card review-item ${it.autoScore ? (it.isCorrect ? 'correct' : 'wrong') : ''}" data-qid="${TP.esc(it.questionId)}" data-order="${TP.esc(it.orderNo)}">
        <div class="q-type">${isToeic || rv.kind === 'AP' ? TP.esc(TP.questionLabel(it, idx)) : TP.esc(isSat ? (SEC[it.section] || it.section) : it.section) + ' · ' + TP.esc(isSat ? (it.taskType === 'SAT_MATH_SPR' ? 'Student-produced response' : 'Multiple choice') : it.taskType.replace(/_/g, ' ')) + ' · Q' + (idx + 1)}</div>
        ${isSat && it.bodyText ? rich(it.bodyText) : ''}
        ${withBody && (isToeic || TP.isFrq(it.taskType)) && it.bodyText ? bodyHtml(it) : ''}
        <div class="q-prompt"${TP.isEssay(it.taskType) || TP.isFrq(it.taskType) ? ' style="white-space:pre-line"' : ''}>${isSat ? rich(it.prompt) : TP.promptHtml(it.prompt)}</div>
        ${withBody && !isSat && !isToeic && !TP.isFrq(it.taskType) && it.bodyText ? bodyHtml(it) : ''}
        ${verdict} ${answerHtml}
        ${it.correctAnswer && it.choices.length ? '<p style="margin:8px 0 0;font-size:14px"><strong>Correct answer: ' + TP.esc(it.correctAnswer) + '</strong><span class="ko">정답: ' + TP.esc(it.correctAnswer) + '</span></p>' : ''}
        ${pickedHtml(it)}
        ${it.ai ? '<div data-ai="' + TP.esc(it.questionId) + '" data-task="' + TP.esc(it.taskType) + '">' + aiHtml(it) + '</div>' : ''}
        ${it.explanation && TP.isFrq(it.taskType) ? '<div class="q-body frq-key">💡 ' + TP.richBody(it.explanation) + '</div>' : it.explanation ? '<p style="margin:8px 0 0;font-size:14px;color:var(--muted);white-space:pre-line">💡 ' + richInline(it.autoScore ? it.explanation : TP.withoutManualNote(it.explanation)) + '</p>' : ''}
        ${isSat || (rv.kind === 'AP' && window.SATRich) ? koHelpHtml(it.koHelpJson) : ''}
      </div>`;
    };
    // 같은 지문·대본을 쓰는 이웃 문항(TP.groupQuestions)은 지문을 한 번만 보여 주고 그 아래에 문항별 답·해설을 둔다. SAT은 묶지 않는다.
    const groups = isSat ? rv.items.map((it, i) => ({ start: i, questions: [it] })) : TP.groupQuestions(rv.items);
    box.innerHTML = groups.map(g => g.questions.length === 1 ? itemHtml(g.questions[0], g.start, true)
      : '<div class="rv-group"><div class="q-card rv-passage"><div class="q-type">' + TP.esc(TP.groupLabel(g)) + '</div>' + bodyHtml(g.questions[0]) + '</div>'
        + g.questions.map((it, i) => itemHtml(it, g.start + i, false)).join('') + '</div>').join('')
      + '<div class="rv-actions" style="display:flex;gap:10px;margin:18px 0 40px">'
      + (staff ? '<a class="btn btn-primary" href="' + TP.esc(ExamCheck.backUrl() || '/dashboard/exam-results') + '">새 응시 기록으로</a>'
        : TP.isApp() ? '<a class="btn btn-primary" href="/student">앱 첫 화면으로</a>'
        : (isSat ? '<a class="btn btn-primary" href="/testprep/sat">Back to Digital SAT</a>'
          : rv.kind === 'AP' ? '<a class="btn btn-primary" href="/testprep/sat">SAT · AP 연습으로</a>'
          : isToeic ? '<a class="btn btn-primary" href="/testprep/toeic">Back to TOEIC</a>' : '<a class="btn btn-primary" href="/testprep/learning">Practice wrong words again</a>')
          + '<a class="btn btn-outline" href="/testprep/scores">Back to My Scores</a>')
      + '</div>';
    const jump = TP.openJumpHtml(rv.items);
    if (jump) box.insertAdjacentHTML('afterbegin', jump);
    followScores(rv, aiHtml, drawBands, () => TP.api(ExamCheck.reviewApi(TP.attemptsApi() + '/' + id + '/review')));
    box.onclick = e => {
      const w = e.target.closest('[data-why]');
      if (w) { const open = w.nextElementSibling.hidden; w.nextElementSibling.hidden = !open; w.setAttribute('aria-expanded', String(open)); }
      const b = e.target.closest('[data-rewrite]'); if (b) rewrite(b, id);
      const j = e.target.closest('[data-open-jump]'); const card = j && box.querySelector('[data-qid="' + j.dataset.openJump + '"]'); if (card) TP.jumpTo(card); };
    ExamCheck.decorate(box, rv.items, { attemptId: id, toggles: true, chips: true, ask: TP.isApp(), print: true });
    if (rv.items.some(i => TP.isCalc(i.taskType))) TP.typeset(box);
  }
  boot();
})();
