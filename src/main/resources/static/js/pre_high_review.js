/*
 * 예비고1 디지털 영어 모의고사(1~7부) 채점 결과의 틀린 문항 칩·문항 상세(2026-12-12).
 * 새 응시 기록 「틀린 문항 함께 점검」(exam_check.js, PR #1693)의 칩·이동 막대·전체/틀린 문항만·?q= 이동을 그대로 쓴다.
 * 이 파일은 각 부 화면(pre_high_english.js·pre_high_grammar.js·pre_high_vocabulary.js)이 그릴 문항 카드의 공통 조각만 만든다.
 *  - 틀린 문항 칩: 오답은 번호마다, 무응답은 연속 번호를 묶어(예: 41–45) 따로 표시
 *  - 문항 카드: 내 답 ✘(빨강)·정답 ✔(초록), 해설이 없으면 「해설 준비 중」, 「결과로 돌아가기」
 * 응시는 서버 세션에 있는 내 응시만 쓴다(다른 학생의 응시를 열 길이 없다).
 */
(function () {
  'use strict';
  const PH = {};
  const CIRCLE = ['①', '②', '③', '④', '⑤'];
  PH.CIRCLE = CIRCLE;
  PH.PENDING = '해설 준비 중';

  PH.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  /** 글자가 있는지(빈칸·공백만이면 없음). */
  PH.hasText = v => v != null && String(v).trim() !== '';

  /** 정답·오답·무응답. 고른 답이 0(또는 없음)이면 무응답. */
  PH.verdict = (chosen, answer) => !chosen ? 'blank' : chosen === answer ? 'correct' : 'wrong';

  /** 연속 번호를 묶는다: [41,42,43,45] → [[41,43],[45,45]]. */
  PH.ranges = function (nos) {
    const out = [];
    nos.forEach(n => {
      const last = out[out.length - 1];
      if (last && n === last[1] + 1) last[1] = n; else out.push([n, n]);
    });
    return out;
  };

  /**
   * 틀린 문항 칩. sections: [{ label, items: [{ qid, num, chosen, answer }] }].
   * 오답은 번호마다, 무응답은 연속 번호를 묶는다. 누르면 exam_check.js가 그 문항 카드로 옮긴다(data-ec-jump).
   */
  PH.chipsHtml = function (sections) {
    const parts = sections.map(s => {
      const wrong = s.items.filter(it => PH.verdict(it.chosen, it.answer) === 'wrong');
      const blank = s.items.filter(it => PH.verdict(it.chosen, it.answer) === 'blank');
      if (!wrong.length && !blank.length) {
        return '<div class="ph-rv-chiprow"><b>' + PH.esc(s.label) + '</b><span class="ph-rv-allright">모두 맞혔습니다</span></div>';
      }
      const byNum = new Map(blank.map(it => [it.num, it]));
      const chip = (it, label, cls, aria) => '<button type="button" class="ec-chip' + cls + '" data-ec-jump="' + PH.esc(it.qid)
        + '" aria-label="' + PH.esc(aria) + '">' + PH.esc(label) + '</button>';
      return '<div class="ph-rv-chiprow"><b>' + PH.esc(s.label) + '</b>'
        + (wrong.length ? '<span class="ph-rv-chiplabel">오답</span>'
          + wrong.map(it => chip(it, it.num, '', s.label + ' ' + it.num + '번 오답 — 눌러서 해설 보기')).join('') : '')
        + (blank.length ? '<span class="ph-rv-chiplabel">무응답</span>'
          + PH.ranges(blank.map(it => it.num)).map(([a, b]) => chip(byNum.get(a), a === b ? String(a) : a + '–' + b, ' is-blank',
            s.label + ' ' + (a === b ? a + '번' : a + '~' + b + '번') + ' 답 안 함 — 눌러서 해설 보기')).join('') : '')
        + '</div>';
    });
    return '<nav class="ec-chips ph-rv-chips" aria-label="틀린 문항으로 가기">' + parts.join('') + '</nav>';
  };

  /** 보기 한 칸 글: 「③ 보기」 또는 보기가 그림이면 「③」. */
  const choiceText = (choices, n) => CIRCLE[n - 1] + (choices && choices[n - 1] != null ? ' ' + PH.esc(choices[n - 1]) : '');

  /** 내 답 ✘(빨강)·정답 ✔(초록) 한 줄. 맞힌 문항은 ✔ 하나. */
  PH.answerLineHtml = function (chosen, answer, choices) {
    const v = PH.verdict(chosen, answer);
    if (v === 'correct') return '<p class="ph-rv-answers"><span class="ph-rv-key">✔ 내 답 ' + choiceText(choices, answer) + ' · 정답</span></p>';
    return '<p class="ph-rv-answers"><span class="ph-rv-yours' + (v === 'blank' ? ' is-blank' : '') + '">✘ 내 답 '
      + (v === 'blank' ? '없음(무응답)' : choiceText(choices, chosen)) + '</span>'
      + '<span class="ph-rv-key">✔ 정답 ' + choiceText(choices, answer) + '</span></p>';
  };

  /** 글 보기 목록. 내가 고른 오답은 ✘ 빨강, 정답은 ✔ 초록. notes[i]는 보기 아래 붙일 HTML(어법 보기별 해설 등). */
  PH.choicesHtml = function (choices, chosen, answer, opts) {
    opts = opts || {};
    return '<ol class="ph-rv-choices"' + (opts.lang ? ' lang="' + PH.esc(opts.lang) + '"' : '') + '>' + choices.map((c, i) => {
      const n = i + 1;
      const key = n === answer;
      const yours = n === chosen && !key;
      return '<li class="' + (key ? 'is-key' : yours ? 'is-yours' : '') + '"><span class="ph-rv-choice">' + CIRCLE[i] + ' ' + PH.esc(c)
        + (key ? ' <b class="ph-rv-mark">✔ 정답</b>' : '') + (yours ? ' <b class="ph-rv-mark">✘ 내 답</b>' : '') + '</span>'
        + (opts.notes && opts.notes[i] ? opts.notes[i] : '') + '</li>';
    }).join('') + '</ol>';
  };

  /** 해설이 없으면 빈칸 대신 「해설 준비 중」. */
  PH.explanationOr = html => PH.hasText(html) ? html : '<p class="ph-rv-pending">' + PH.PENDING + '</p>';

  /**
   * 문항 카드. it: { qid, num, chosen, answer, explanation?(해설 글), whyWrong?(내가 고른 보기가 왜 틀렸는지) }, title: 카드 제목, inner: 지문·보기·해설 HTML.
   * 맞힌 문항은 「정답」 표시, 틀린 문항 표시(오답/무응답)는 exam_check.js가 붙인다.
   */
  PH.cardHtml = function (it, title, inner) {
    const v = PH.verdict(it.chosen, it.answer);
    return '<article class="nt-page ph-rv-item" data-qid="' + PH.esc(it.qid) + '" data-order="' + PH.esc(it.order || it.num) + '">'
      + '<h3 class="ph-rv-title">' + PH.esc(title) + (v === 'correct' ? ' <span class="ec-tag ec-tag-done">정답</span>' : '') + '</h3>'
      + inner
      + '<div class="ph-rv-foot"><button type="button" class="nt-btn nt-btn-line ph-rv-back" data-ph-back>결과로 돌아가기</button></div>'
      + '</article>';
  };

  /** exam_check.js가 읽는 문항 모양으로 바꾼다(정답 키가 있는 자동 채점 문항). */
  PH.checkItems = sections => [].concat(...sections.map(s => s.items.map(it => ({
    questionId: it.qid, orderNo: it.order || it.num, autoScore: true,
    yourAnswer: it.chosen ? String(it.chosen) : null, correctAnswer: String(it.answer),
    isCorrect: it.chosen === it.answer, explanation: it.explanation || null, whyWrong: it.whyWrong || null, bodyText: null
  }))));

  /** 결과 화면 맨 위(점수·칩) 묶음. */
  PH.summaryHtml = function (sections, actionsHtml) {
    return '<section class="nt-page ph-rv-summary" id="ph-rv-top" tabindex="-1"><h2>틀린 문항</h2>'
      + '<p class="ph-rv-help">번호를 누르면 지문·보기·내 답·정답·해설이 열립니다. <span class="ph-rv-legend"><span class="ec-chip">7</span> 오답 <span class="ec-chip is-blank">8–9</span> 무응답</span></p>'
      + PH.chipsHtml(sections) + (actionsHtml || '') + '</section>';
  };

  /* ---------------- 브라우저 ---------------- */

  /** 결과 화면을 그린 뒤 부른다. 칩·이동 막대·전체/틀린 문항만은 exam_check.js에 맡긴다. */
  PH.mount = function (root, sections, opts) {
    opts = opts || {};
    const EC = typeof window !== 'undefined' ? window.ExamCheck : null;
    if (!EC) return;
    EC.reset();
    const items = PH.checkItems(sections);
    const anyWrong = items.some(EC.isWrong);
    EC.decorate(root, items, { toggles: true, chips: false, onlyWrong: !!opts.onlyWrong && anyWrong });
    if (!root.hasAttribute('data-ph-back-bound')) {
      root.setAttribute('data-ph-back-bound', '');
      root.addEventListener('click', event => {
        const back = event.target.closest && event.target.closest('[data-ph-back]');
        if (!back) return;
        if (EC.isOne && EC.isOne()) { EC.exitOne(); return; }
        const top = document.getElementById('ph-rv-top');
        if (!top) return;
        top.scrollIntoView({ block: 'start', behavior: 'smooth' });
        top.focus({ preventScroll: true });
      });
    }
  };

  /** 결과 화면을 떠날 때(다시 풀기) 이동 막대를 지운다. */
  PH.leave = function () {
    if (typeof window !== 'undefined' && window.ExamCheck) window.ExamCheck.reset();
  };

  if (typeof window !== 'undefined') window.PHReview = PH;
  if (typeof module !== 'undefined' && module.exports) module.exports = PH;
})();
