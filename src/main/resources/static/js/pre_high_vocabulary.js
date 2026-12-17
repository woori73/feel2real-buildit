(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  const exam = $('ph-vocabulary');
  if (!exam) return;

  const circle = ['①', '②', '③', '④', '⑤'];
  const body = $('ph-vocab-body');
  const status = $('ph-vocab-status');
  const timer = $('ph-vocab-timer');
  const escaped = NT.esc;
  let state, deadline, pending = false, retryAt = 0;

  function renderItem(item) {
    const instruction = item.cloze ? '빈칸에 들어갈 표현을 고르세요.' : '영어 단어의 뜻을 고르세요.';
    body.innerHTML = '<section class="nt-page"><p class="ph-grammar-instruction">' + instruction
      + '</p><h2 class="ph-grammar-sentence" lang="en">' + escaped(item.prompt) + '</h2>'
      + '<div class="ph-grammar-options">' + item.choices.map((choice, i) =>
        '<button type="button" class="nt-btn nt-btn-line" data-choice="' + (i + 1) + '"'
        + (item.cloze ? ' lang="en"' : '') + '>' + circle[i] + ' ' + escaped(choice) + '</button>').join('')
      + '</div></section>';
    body.querySelector('[data-choice]')?.focus({ preventScroll: true });
  }

  // 채점 결과: 점수 → 틀린 문항 칩(오답·무응답 구분) → 문항 카드(문제·보기 ✘/✔·뜻·완성 문장). 이동·보기 전환은 exam_check.js(PHReview.mount).
  function vocabularyCard(it) {
    const { question, completed } = it.result;
    const explanation = (PHReview.hasText(question.meaning) ? '<p><strong>' + (question.idiom ? '숙어 뜻' : '단어 뜻') + '</strong>'
        + escaped(question.term) + ' = ' + escaped(question.meaning) + '</p>' : '')
      + (completed ? '<p><strong>완성 문장</strong><span lang="en">' + escaped(completed) + '</span></p>' : '')
      + (PHReview.hasText(question.translation) ? '<p><strong>문장 번역</strong>' + escaped(question.translation) + '</p>' : '');
    const cloze = Boolean(question.sentence);
    const inner = '<p class="ph-grammar-instruction">' + (cloze ? '빈칸에 들어갈 표현을 고르세요.' : '영어 단어의 뜻을 고르세요.') + '</p>'
      + '<p class="ph-grammar-sentence" lang="en">' + escaped(cloze ? question.sentence : question.term) + '</p>'
      + PHReview.choicesHtml(question.choices, it.chosen, it.answer, cloze ? { lang: 'en' } : {})
      + PHReview.answerLineHtml(it.chosen, it.answer, question.choices)
      + PHReview.explanationOr(explanation ? '<div class="ph-explanation">' + explanation + '</div>' : '');
    return PHReview.cardHtml(it, it.num + '번 · ' + question.term, inner);
  }

  function renderReview() {
    const wrong = state.results.filter(r => r.chosen !== r.question.answer);
    const omissions = wrong.filter(r => r.chosen === 0).length;
    const sections = [{ label: '어휘', items: state.results.map(result => ({
      qid: 'v' + result.number, num: result.number, chosen: result.chosen, answer: result.question.answer,
      explanation: result.explanation, result })) }];
    body.innerHTML = '<section class="nt-page nt-score"><div class="nt-score-pen"><b>' + state.score
      + '</b><span>/ 100</span></div><div class="nt-score-text"><h2 class="nt-score-big" tabindex="-1">채점 결과</h2>'
      + '<p>정답 ' + (state.count - wrong.length) + '개 · 오답 ' + (wrong.length - omissions) + '개 · 미응답 '
      + omissions + '개</p></div></section>'
      + PHReview.summaryHtml(sections, '<div class="nt-review-actions"><button type="button" class="nt-btn" data-action="restart">다시 풀기</button></div>')
      + sections[0].items.map(vocabularyCard).join('');
    PHReview.mount(body, sections, { onlyWrong: true });
  }

  function tick() {
    if (!state?.item) return;
    if (state.untimed) {
      // 타이머 없이 풀 때는 시간이 지나도 넘어가지 않는다.
      timer.textContent = '제한 없음';
      $('nt-timer-box').classList.remove('is-low');
      return;
    }
    const seconds = Math.min(state.item.seconds, Math.max(0, Math.ceil((deadline - performance.now()) / 1000)));
    timer.textContent = seconds + '초';
    $('nt-timer-box').classList.toggle('is-low', seconds <= 2);
    if (seconds === 0 && !pending && performance.now() >= retryAt) send('state');
  }

  async function send(action, choice = 0, untimed = false) {
    if (pending) return;
    pending = true;
    const previous = state?.item?.number;
    try {
      state = await NT.api(exam.dataset.api, {
        method: 'POST',
        body: JSON.stringify({ action, attempt: state?.id, number: previous ?? 0, choice, untimed })
      });
      retryAt = 0;
      status.hidden = true;
      exam.classList.toggle('ph-timed', Boolean(state.item) && !state.untimed);
      if (state.item) {
        PHReview.leave();
        const item = state.item;
        deadline = performance.now() + state.remainingMillis;
        $('ph-vocab-progress').textContent = item.number + ' / ' + state.count;
        $('ph-vocab-kind').textContent = item.cloze ? '문장 빈칸' : '뜻 고르기';
        if (previous !== item.number || action === 'start' || action === 'restart') renderItem(item);
        tick();
      } else {
        $('ph-vocab-progress').textContent = '총 ' + state.count + '문항';
        $('ph-vocab-kind').textContent = '시험 완료';
        $('nt-timer-box').classList.remove('is-low');
        timer.textContent = '—';
        renderReview();
        body.querySelector('.nt-score-big')?.focus();
      }
    } catch (error) {
      retryAt = performance.now() + 1200;
      if (error.status === 409) state = undefined;
      status.textContent = error.status === 409
        ? '응시 상태가 변경되었습니다. 페이지를 새로고침한 뒤 이어 풀어 주세요.'
        : '연결을 확인해 주세요. 같은 화면에서 다시 시도할 수 있습니다.';
      status.hidden = false;
    } finally {
      pending = false;
    }
  }

  body.addEventListener('click', event => {
    const button = event.target.closest('button');
    if (!button || pending) return;
    if (button.dataset.choice && state?.item) {
      send('answer', Number(button.dataset.choice));
    } else if (button.dataset.action) {
      send(button.dataset.action, 0, button.dataset.untimed === 'true');
    }
  });
  document.addEventListener('keydown', event => {
    if (state?.item && !event.repeat && !event.ctrlKey && !event.metaKey && !event.altKey && /^[1-5]$/.test(event.key)) {
      event.preventDefault();
      send('answer', Number(event.key));
    }
  });
  document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
  window.setInterval(tick, 80);
})();
