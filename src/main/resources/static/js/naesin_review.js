/*
 * 내신 실전 연습 채점 화면(/naesintest/review?attempt=ID)
 * 빨간 펜 점수, 문항별 O/X 표, 틀린 문제(기본) 또는 전체 문항 해설로 복습한다.
 */
(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  let data = null, filter = 'wrong', examCode = null, attemptId = null;
  // 강사 함께 점검 화면(/dashboard/exam-results/{id}/review)은 응시 기록의 해설 API를 쓴다(ExamCheck, 2026-12-11).
  const staff = () => window.ExamCheck && ExamCheck.mode() === 'staff';
  // 정해진 기록의 해설(강사 점검 또는 예비고1 내 응시 기록, <body data-review-api>): 다시 풀기 없이 목록으로만 돌아간다.
  const fixed = () => !!document.body.getAttribute('data-review-api');


  function itemHtml(it, n) {
    const number = data.versionHash ? it.orderNo : n;
    const auto = !data.versionHash || it.autoScore;
    const state = !auto ? '' : it.isCorrect ? 'is-right' : 'is-wrong';
    const mine = it.yourAnswer ? (it.choices.length ? NT.circ(it.yourAnswer) : it.yourAnswer) : '안 씀';
    return '<article class="nt-item ' + state + '" id="q' + n + '" data-qid="' + NT.esc(it.questionId) + '" data-order="' + NT.esc(it.orderNo) + '">'
      + '<div class="nt-item-head"><span class="nt-qno" aria-label="' + number + '번 ' + (!auto ? '교사 채점' : it.isCorrect ? '맞음' : '틀림') + '">' + number + '</span>'
      + '<span class="nt-ans' + (auto && !it.isCorrect ? ' nt-ans-wrong">✘ ' : '">') + '내 답 <b>' + NT.esc(mine) + '</b></span>'
      + '<span class="nt-ans">' + (auto ? '✔ ' : '') + '정답 <b class="nt-right">' + (auto ? NT.esc(NT.circ(it.correctAnswer)) : '교사 채점') + '</b></span>'
      + (it.awardedPoints != null ? '<span class="nt-pts">채점 ' + it.awardedPoints + '점</span>' : '')
      + (it.points != null ? '<span class="nt-pts">' + it.points + '점</span>' : '') + '</div>'
      + '<div class="nt-sheet">'
      + NT.questionHtml(it, number, examCode, data.examTitle, '', data.images)
      + '</div>'
      + '<div class="nt-exp">' + (data.images ? NT.sheetHtml(it.explanation, n + '번 해설', '', data.images) : NT.expHtml(it.explanation, it)) + '</div></article>';
  }

  function render() {
    const items = data.items;
    const sec = data.sections && data.sections[0];
    const right = items.filter(i => i.isCorrect).length;
    const wrong = items.filter(i => (!data.versionHash || i.autoScore) && !i.isCorrect).length;
    const blank = items.filter(i => (!data.versionHash || i.autoScore) && !i.yourAnswer).length;
    const shown = items.map((it, k) => [it, k + 1]).filter(([it]) => filter === 'all' || ((!data.versionHash || it.autoScore) && !it.isCorrect));
    $('review').innerHTML =
      '<div class="nt-paperhead"><h1 class="nt-paperhead-title">' + NT.esc(data.examTitle) + '<span class="nt-paperhead-sub">채점 결과</span></h1></div>'
      + '<div class="nt-score">'
      + '<div class="nt-score-pen" aria-label="점수 ' + data.totalScaled + '점, 만점 ' + data.totalMax + '점"><b>' + (data.totalScaled == null ? '-' : data.totalScaled) + '</b><span>/ ' + (data.totalMax == null ? '-' : data.totalMax) + '</span></div>'
      + '<div class="nt-score-text"><p class="nt-score-big">' + items.length + '문항 중 ' + right + '문항 맞음 · ' + wrong + '문항 틀림</p>'
      + (blank ? '<p>틀린 ' + wrong + '문항 = 오답 ' + (wrong - blank) + ' + 무응답(답 안 함) ' + blank + '</p>' : '')
      + (data.overtime ? '<p>시험 시간이 끝난 뒤 제출되었습니다.</p>' : '')
      + '<p><small>' + NT.esc(data.bandDisclaimer || '') + (sec && sec.accuracy != null ? ' 정답률 ' + sec.accuracy + '%' : '') + '</small></p></div></div>'
      + '<section class="nt-ox" aria-labelledby="nt-ox-t"><h2 id="nt-ox-t">문항별 채점</h2><div class="nt-ox-grid">'
      + items.map((it, k) => '<button type="button" class="nt-ox-cell' + (it.yourAnswer ? '' : ' is-blank') + '" data-jump="' + (k + 1) + '" aria-label="' + (k + 1) + '번 ' + (it.isCorrect ? '맞음' : it.yourAnswer ? '틀림' : '무응답') + '">' + (k + 1) + '<span>' + (it.isCorrect ? '○' : '╱') + '</span></button>').join('')
      + '</div></section>'
      + '<div class="nt-filter" role="group" aria-label="복습할 문항">'
      + '<button type="button" data-filter="wrong" aria-pressed="' + (filter === 'wrong') + '">틀린 문제 ' + wrong + '</button>'
      + '<button type="button" data-filter="all" aria-pressed="' + (filter === 'all') + '">전체 ' + items.length + '</button></div>'
      + '<section class="nt-review-list">'
      + (shown.length ? shown.map(([it, n]) => itemHtml(it, n)).join('') : '<p class="nt-msg">틀린 문제가 없습니다. 전체 문항 해설은 위 “전체”에서 볼 수 있습니다.</p>')
      + '</section>'
      + (data.versionHash ? '<p class="nt-msg">시험 버전 ' + NT.esc(data.versionHash.slice(0, 8)) + '</p>' : '')
      + '<div class="nt-review-actions"><button type="button" class="nt-btn" id="nt-again">이 회차 다시 풀기</button><a class="nt-btn nt-btn-line" id="nt-list" href="' + NT.pageBase() + '">' + (NT.isApp() ? '내 시험 목록' : '다른 회차 고르기') + '</a></div>';

    NT.typeset($('review'));
    $('review').querySelectorAll('[data-filter]').forEach(b => b.addEventListener('click', () => { filter = b.dataset.filter; render(); }));
    $('review').querySelectorAll('[data-jump]').forEach(b => b.addEventListener('click', () => {
      const n = Number(b.dataset.jump);
      if (filter === 'wrong' && items[n - 1].isCorrect) { filter = 'all'; render(); }
      const el = $('q' + n); if (el) el.scrollIntoView({ block: 'start' });
    }));
    if (data.versionHash || fixed()) $('nt-again').remove();
    if (fixed()) {
      $('nt-list').textContent = staff() ? '새 응시 기록으로' : '목록으로';
      $('nt-list').href = (window.ExamCheck && ExamCheck.backUrl()) || (staff() ? '/dashboard/exam-results' : NT.pageBase());
      const back = $('nt-back'); if (back) back.href = $('nt-list').href;
    }
    else $('nt-again').addEventListener('click', again);
    if (examCode && !fixed()) { $('nt-list').href = NT.listUrl(examCode); const back = $('nt-back'); if (back) back.href = NT.listUrl(examCode); }
    if (window.ExamCheck) ExamCheck.decorate($('review'), data.items, { attemptId, toggles: false, chips: false, ask: NT.isApp(), print: true });
  }

  async function again() {
    $('nt-again').disabled = true;
    try {
      const a = await NT.api(NT.attemptsApi(), { method: 'POST', body: JSON.stringify({ examCode }) });
      location.href = NT.pageBase() + '/run?attempt=' + a.attemptId;
    } catch (e) { $('nt-again').disabled = false; }
  }

  async function boot() {
    const id = new URLSearchParams(location.search).get('attempt');
    attemptId = id;
    if (!id && !fixed()) { location.href = NT.pageBase(); return; }
    const own = NT.attemptsApi() + '/' + encodeURIComponent(id) + '/review';
    try { data = await NT.api(window.ExamCheck ? ExamCheck.reviewApi(own) : own); }
    catch (e) {
      $('review').innerHTML = '<p class="nt-msg">채점 결과를 열 수 없습니다. ' + NT.esc(e.message) + '</p><p class="nt-msg"><a class="nt-btn" href="' + NT.pageBase() + '">목록으로</a></p>';
      return;
    }
    if (!NT.isOurs(data.kind)) { location.replace(NT.pageBase()); return; }
    // 채점 결과에는 시험 코드가 없어 응시 기록에서 찾는다(학교 페이지로 돌아가기·다시 풀기에 쓴다).
    if (!fixed()) {
      try { const me = (await NT.api(NT.attemptsApi())).find(h => h.attemptId === data.attemptId); examCode = me && me.examCode; } catch (e) { /* 목록 주소는 기본값 */ }
    }
    data.items.sort((a, b) => (a.orderNo || 0) - (b.orderNo || 0));
    if (!data.items.some(i => !i.isCorrect)) filter = 'all';
    // ?q=7·#q-7로 연 문항이 「틀린 문제」 보기에 없으면(맞힌 문항) 전체로 열어 그 문항을 보여 준다.
    const target = window.ExamCheck && ExamCheck.targetOrder(location.search, location.hash);
    if (target && data.items.some(i => String(i.orderNo) === target && !((!data.versionHash || i.autoScore) && !i.isCorrect))) filter = 'all';
    document.title = '채점 결과 · ' + data.examTitle;
    render();
  }

  document.addEventListener('DOMContentLoaded', boot);
})();
