(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  const exam = $('ph-grammar');
  if (!exam) return;

  const circle = ['①', '②', '③', '④', '⑤'];
  const body = $('ph-grammar-body');
  const status = $('ph-grammar-status');
  const api = exam.dataset.api;
  const maxSeconds = Number(exam.dataset.seconds);
  let current, deadline, receivedAt = 0, pending = false, retryAfter = 0;

  function content(question) {
    return '<p class="ph-grammar-instruction">' + NT.esc(question.instruction) + '</p>'
      + (question.text ? '<p class="ph-grammar-sentence">' + NT.esc(question.text) + '</p>' : '');
  }

  function renderQuestion() {
    const item = current.item;
    body.innerHTML = '<section class="nt-page"><div class="nt-qbar">'
      + '<span class="nt-qpos"><b>' + item.number + '</b> / ' + current.count + '</span></div>'
      + content(item) + '<div class="ph-grammar-options">'
      + item.choices.map((choice, i) => '<button class="nt-btn nt-btn-line" type="button" data-choice="' + (i + 1)
        + '">' + circle[i] + ' ' + NT.esc(choice) + '</button>').join('')
      + '</div></section>';
  }

  // 채점 결과: 점수 → 틀린 문항 칩(오답·무응답 구분) → 문항 카드(문제·보기 ✘/✔·해설). 이동·보기 전환은 exam_check.js(PHReview.mount).
  function grammarExplanation(question) {
    const rows = [['완성 문장', question.completed], ['문장 해석', question.translation], ['어법 원리', question.principle],
      ['유형별 풀이 전략', question.strategy], ['이 문항의 판단 근거', question.evidence]]
      .filter(([, text]) => PHReview.hasText(text));
    return rows.length ? '<div class="ph-explanation">' + rows.map(([label, text]) => '<p><strong>' + label + '</strong>'
      + NT.esc(text) + '</p>').join('') + '</div>' : '';
  }

  function grammarCard(it) {
    const question = it.result.question;
    const notes = question.choices.map((choice, i) => (PHReview.hasText(question.choiceTranslations?.[i]) ? '<p>' + NT.esc(question.choiceTranslations[i]) + '</p>' : '')
      + (PHReview.hasText(question.reasons?.[i]) ? '<p>' + NT.esc(question.reasons[i]) + '</p>' : ''));
    const inner = content(question)
      + PHReview.choicesHtml(question.choices, it.chosen, it.answer, { notes })
      + PHReview.answerLineHtml(it.chosen, it.answer, question.choices)
      + PHReview.explanationOr(grammarExplanation(question));
    return PHReview.cardHtml(it, it.num + '번 · ' + (question.topic || '어법'), inner);
  }

  function renderReview() {
    const isCorrect = result => result.chosen === result.question.answer;
    const score = current.results.filter(isCorrect).length;
    const sections = [{ label: '어법', items: current.results.map(result => ({
      qid: 'g' + result.number, num: result.number, chosen: result.chosen, answer: result.question.answer,
      whyWrong: result.chosen ? result.question.reasons?.[result.chosen - 1] : null, result })) }];
    body.innerHTML = '<section class="nt-page nt-score"><div class="nt-score-pen"><b>' + score
      + '</b><span>/ ' + current.count + '</span></div><div class="nt-score-text">'
      + '<p class="nt-score-big">채점 결과</p><p>맞힌 문항 ' + score + '개 · 미응답 '
      + current.results.filter(result => !result.chosen).length + '개</p></div></section>'
      + PHReview.summaryHtml(sections, '<div class="nt-review-actions"><button class="nt-btn" type="button" data-action="restart">다시 풀기</button></div>')
      + sections[0].items.map(grammarCard).join('');
    PHReview.mount(body, sections, { onlyWrong: true });
  }

  function tick() {
    if (!current) return;
    const timed = Boolean(current.item) && !current.untimed;
    // 타이머 없이 풀 때는 걸린 시간이 올라간다.
    const seconds = timed
      ? Math.min(maxSeconds, Math.max(0, Math.ceil((deadline - performance.now()) / 1000)))
      : current.item ? Math.floor((current.elapsedMillis + performance.now() - receivedAt) / 1000)
      : Math.ceil(current.elapsedMillis / 1000);
    const clock = $('ph-grammar-time');
    const display = NT.fmtTime(seconds);
    if (clock.textContent !== display) clock.textContent = display;
    $('nt-timer-box').classList.toggle('is-low', timed && seconds <= 5);
    if (timed && seconds === 0 && !pending && performance.now() >= retryAfter) send('state');
  }

  async function send(action, choice = 0, untimed = false) {
    if (pending) return;
    pending = true;
    try {
      const previous = current?.item?.number;
      const focusWasInExam = body.contains(document.activeElement);
      current = await NT.api(api, {
        method: 'POST',
        body: JSON.stringify({ action, attempt: current?.id, number: previous || 0, choice, untimed })
      });
      receivedAt = performance.now();
      deadline = receivedAt + current.remainingMillis;
      retryAfter = 0;
      status.hidden = true;
      exam.classList.toggle('ph-timed', Boolean(current.item) && !current.untimed);
      $('ph-grammar-time-label').textContent = !current.item ? '총 풀이 시간'
        : current.untimed ? '걸린 시간 (타이머 없음)' : '현재 문항 남은 시간';
      if (current.item) {
        PHReview.leave();
        if (!body.querySelector('[data-choice]') || previous !== current.item.number || action === 'restart') {
          renderQuestion();
          if (focusWasInExam || action === 'start' || action === 'restart' || action === 'answer') {
            body.querySelector('[data-choice]')?.focus({ preventScroll: true });
          }
        }
      } else {
        renderReview();
        window.scrollTo(0, 0);
      }
      tick();
    } catch (error) {
      retryAfter = performance.now() + 2500;
      status.textContent = error.status === 409 ? '다른 화면에서 시험 상태가 바뀌었습니다. 페이지를 새로고침해 주세요.'
        : '시험 상태를 불러오지 못했습니다. 연결을 확인한 뒤 다시 시도해 주세요.';
      status.hidden = false;
      if (error.status === 409) current = null;
    } finally {
      pending = false;
    }
  }

  body.addEventListener('click', event => {
    const button = event.target.closest('button');
    if (!button || pending) return;
    if (button.dataset.choice && current?.item) {
      send('answer', Number(button.dataset.choice));
    } else if (button.dataset.action) {
      send(button.dataset.action, 0, button.dataset.untimed === 'true');
    }
  });
  document.addEventListener('keydown', event => {
    if (!current?.item || event.repeat || event.ctrlKey || event.metaKey || event.altKey || !/^[1-5]$/.test(event.key)) return;
    send('answer', Number(event.key));
  });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
  window.setInterval(tick, 200);
})();
