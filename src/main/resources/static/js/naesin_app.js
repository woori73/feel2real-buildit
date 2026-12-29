/*
 * 디지털 모의고사 시험 목록(/naesintest/app?exams=1): 원장이 배정한 시험 → 내 응시 기록.
 * - 로그인·설치는 학생 앱(/student)에서만 한다. 로그인이 없으면 학생 앱으로 보낸다.
 * - 시험·해설은 기존 화면을 앱 모드로 쓴다: 내신은 /naesintest/app/run·review,
 *   TOEIC·iBT·어휘는 /naesintest/app/tp-run, SAT은 /naesintest/app/sat-run, 둘의 해설은 /naesintest/app/tp-review(2026-11-24).
 */
(function () {
  'use strict';
  const NA = {};
  NA.duration = function (sec) {
    sec = Math.max(0, Math.floor(Number(sec) || 0));
    return Math.floor(sec / 60) + '분 ' + (sec % 60) + '초';
  };

  NA.when = function (iso) {
    if (!iso) return '';
    const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
    return m ? Number(m[2]) + '월 ' + Number(m[3]) + '일 ' + m[4] + ':' + m[5] : iso;
  };

  NA.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  // 시험 종류 → 화면 이름·응시 화면·해설 화면(서버 StudentExamAdminService.KIND_LABELS와 같은 이름).
  const KIND_LABELS = { TOEIC: 'TOEIC', PRACTICE: 'iBT', VOCAB: '어휘', SAT: 'SAT', AP: 'AP', PREHIGH: '예비고1 모의고사', STUDYPACK: '학원 예상문제' };
  // 학원이 만들어 보낸 예상문제(STUDYPACK)는 내신 시험 화면에서 푼다.
  const naesinScreen = kind => !kind || kind === 'NAESIN' || kind === 'STUDYPACK';
  NA.kindLabel = kind => KIND_LABELS[kind] || '';
  NA.runUrl = function (kind, attemptId) {
    const base = naesinScreen(kind) ? '/naesintest/app/run' : (kind === 'SAT' ? '/naesintest/app/sat-run' : '/naesintest/app/tp-run');
    return base + '?attempt=' + encodeURIComponent(attemptId);
  };
  NA.reviewUrl = function (kind, attemptId) {
    return (naesinScreen(kind) ? '/naesintest/app/review' : '/naesintest/app/tp-review') + '?attempt=' + encodeURIComponent(attemptId);
  };

  // 응시 시작(POST) 응답을 TestPrep 응시 화면(tp-run)에 넘긴다 → 그 화면이 같은 문항을 다시 받지 않는다(testprep.js TP.takeHandoff, 같은 열쇠).
  // 내신(run)·SAT(sat-run) 화면은 따로 읽으므로 넘기지 않는다. 저장소를 못 쓰면 그냥 넘어간다(응시 화면이 서버에서 읽는다).
  NA.saveHandoff = function (storage, kind, view, now) {
    if (!view || !view.attemptId || naesinScreen(kind) || kind === 'SAT') return false;
    try { storage.setItem('tp-attempt:' + view.attemptId, JSON.stringify({ at: now, view })); return true; } catch (e) { return false; }
  };

  NA.score = (s, max) => (s == null ? '' : s + (max == null ? '' : ' / ' + max) + '점');

  NA.examItem = function (e) {
    const meta = [e.questionCount + '문항'];
    if (NA.kindLabel(e.kind)) meta.unshift(NA.kindLabel(e.kind));
    if (e.attempts) meta.push(e.attempts + '번 응시');
    if (e.lastScore != null) meta.push('최근 ' + NA.score(e.lastScore, e.lastMax));
    const label = e.inProgressAttemptId ? '이어서 풀기' : (e.attempts ? '다시 풀기' : '시험 보기');
    const action = e.assignmentId && !e.available && !e.inProgressAttemptId
      ? '<span class="na-meta">' + (e.attempts ? '제출 완료' : '응시 기간 외') + '</span>'
      : '<button type="button" class="na-btn" data-start="' + NA.esc(e.examCode) + '" data-kind="' + NA.esc(e.kind || '')
        + '" data-assignment="' + NA.esc(e.assignmentId || '') + '">' + label + '</button>';
    return '<li><b>' + NA.esc(e.title) + '</b><div class="na-row"><span class="na-meta">' + NA.esc(meta.join(' · ')) + '</span>'
      + action + '</div></li>';
  };

  NA.resultItem = function (r) {
    return '<li><b>' + NA.esc(r.examTitle) + '</b><div class="na-row"><span class="na-score">' + NA.esc(NA.score(r.score, r.maxScore)) + '</span>'
      + '<span class="na-meta">' + r.attemptNo + '번째 응시 · ' + NA.esc(NA.when(r.submittedAt)) + ' · ' + r.correctCount + '/' + r.totalCount + ' 정답 · ' + NA.duration(r.durationSec) + '</span></div>'
      + '<a class="na-btn is-line" href="' + NA.esc(NA.reviewUrl(r.kind, r.attemptId)) + '">틀린 문제 해설</a></li>';
  };

  async function call(url, opts) {
    const res = await fetch(url, Object.assign({ credentials: 'same-origin', headers: { 'Content-Type': 'application/json' } }, opts || {}));
    let body = null;
    try { body = res.status === 204 ? null : await res.json(); } catch (e) { /* 본문 없음 */ }
    if (!res.ok) { const err = new Error((body && body.message) || '잠시 뒤에 다시 시도해 주세요.'); err.status = res.status; throw err; }
    return body;
  }

  function $(id) { return document.getElementById(id); }
  function status(t) { $('naStatus').textContent = t || ''; }

  async function load() {
    try {
      const me = await call('/api/naesintest/app/me');
      $('naHome').hidden = false;
      $('naName').textContent = me.studentName || '';
      $('naExams').innerHTML = me.exams.length ? me.exams.map(NA.examItem).join('')
        : '<li class="na-empty">아직 배정된 시험이 없습니다. 원장님께 말씀해 주세요.</li>';
      $('naResults').innerHTML = me.results.length ? me.results.map(NA.resultItem).join('')
        : '<li class="na-empty">아직 응시 기록이 없습니다.</li>';
      $('naExams').querySelectorAll('[data-start]').forEach(b => b.addEventListener('click', () => start(b)));
    } catch (e) {
      if (e.status === 401 || e.status === 403) { location.replace('/student'); return; } // 로그인은 학생 앱에서만 한다
      status(e.message);
    }
  }

  async function start(btn) {
    btn.disabled = true;
    try {
      const params = btn.dataset.assignment ? { assignmentId: Number(btn.dataset.assignment) } : { examCode: btn.dataset.start };
      const a = await call('/api/naesintest/app/attempts', { method: 'POST', body: JSON.stringify(params) });
      const kind = a.kind || btn.dataset.kind;
      try { NA.saveHandoff(window.sessionStorage, kind, a, Date.now()); } catch (e) { /* 저장소를 못 쓰는 브라우저 */ }
      location.href = NA.runUrl(kind, a.attemptId);
    } catch (e) { btn.disabled = false; status(e.message); }
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = NA;
  if (typeof document !== 'undefined' && document.addEventListener) document.addEventListener('DOMContentLoaded', load);
})();
