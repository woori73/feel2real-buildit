(function () {
  'use strict';
  // 한 화면에 목록이 둘일 수 있다(SAT·AP). data-kind가 없으면 화면의 종류를 쓴다. data-hide-empty면 공개된 세트가 없을 때 그 구역을 감춘다.
  document.querySelectorAll('[data-catalog]').forEach(box => draw(box, box.dataset.kind || window.TP_KIND));
  async function draw(box, kind) {
  try {
    if (!window.TP) throw new Error('app not loaded');
    await (TP.user ? Promise.resolve() : TP.loadMe());
    // 로그인 없이 열리는 화면(SAT·AP)에서는 로그인 창을 먼저 띄우지 않고 단추 하나만 보인다.
    if (window.TP_PUBLIC && !TP.user) {
      if (box.hasAttribute('data-hide-empty')) { box.closest('section').hidden = true; return; }
      box.innerHTML = '<div class="card exam-card"><div><h3>SAT 연습 시험</h3><p>첫 세트는 회원이면 누구나 풉니다.</p></div><button class="btn btn-primary" type="button" data-login>로그인하고 풀기</button></div>';
      box.querySelector('[data-login]').addEventListener('click', () => TP.openLoginModal());
      return;
    }
    const exams = await TP.api('/api/testprep/exams?kind=' + kind);
    // 전 세트 이용자인지(재원생·관리자). 못 불러오면 표시 없이 두고, 시작할 때 서버가 막는다.
    let full = true;
    try { full = !!(await TP.api('/api/naesintest/access')).full; } catch (e) { /* 표시만 생략 */ }
    if (!exams.length && box.hasAttribute('data-hide-empty')) { box.closest('section').hidden = true; return; }
    if (!exams.length) { box.innerHTML = '<p class="lead">No published exams yet.<span class="ko">아직 공개된 시험이 없습니다.</span></p>'; return; }
    box.innerHTML = exams.map((e, i) => `
      <div class="card exam-card" style="margin-bottom:14px">
        <div>
          <h3>${TP.esc(e.title)}</h3>
          <p>${TP.esc(e.subtitle || '')}</p>
          ${e.kind === 'SAT'
            ? '<div class="meta">' + e.questionCount + '문항 · 모듈별 시간 제한</div>'
            : e.kind === 'AP' ? '<div class="meta">' + (/^TP-AP-CALC/.test(e.examCode) ? '객관식 42문항 100분 · 서술형 6문항 90분' : /^TP-AP-(MICRO|MACRO)-/.test(e.examCode) ? '객관식 60문항 70분 · 서술형 3문항 60분' : '객관식 45문항 60분 · 에세이 3편 135분') + '</div>'
            : `<div class="meta">${e.questionCount} questions · ${Math.round(e.timeLimitSec / 60)} min${e.difficulty ? ' · ' + TP.esc(e.difficulty) : ''}<span class="ko">문항 ${e.questionCount}개 · 시간 ${Math.round(e.timeLimitSec / 60)}분</span></div>`}
        </div>
        ${TP.startButtonHtml(e, i, full)}
      </div>`).join('');
    box.querySelectorAll('[data-start]').forEach(btn => btn.addEventListener('click', () => {
      TP.requireLogin(async () => {
        btn.disabled = true;
        try {
          const attempt = await TP.api('/api/testprep/attempts', { method: 'POST', body: JSON.stringify({ examCode: btn.dataset.start }) });
          location.href = TP.runUrl(attempt.kind, attempt.attemptId);
        } catch (err) {
          btn.disabled = false;
          alert('Could not start: ' + err.message + '\n시작할 수 없습니다: ' + err.message);
        }
      });
    }));
  } catch (err) {
    if (box.hasAttribute('data-hide-empty')) { box.closest('section').hidden = true; return; }
    box.innerHTML = '<p class="lead">Failed to load exams: ' + TP.esc(err.message) + '<span class="ko">시험을 불러오지 못했습니다: ' + TP.esc(err.message) + '</span></p>';
  }
  }
})();
