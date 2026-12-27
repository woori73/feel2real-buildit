/* 학생 앱 「토플·SAT」(/naesintest/app/global). 세트를 골라 바로 시작하고, 푼 세트는 결과를 다시 본다. */
(function () {
  'use strict';
  const API = '/api/naesintest/app';
  const NOTE = {
    PRACTICE: '쓰기와 말하기도 제출하면 예상 점수와 첨삭이 나와요. ETS 공식 점수가 아니라 공개된 채점표를 참고한 예상 점수예요.',
    SAT: '디지털 SAT 형식을 바탕으로 F2R이 만든 연습 세트예요. 점수는 College Board 공식 점수가 아니라 예상 점수예요.'
  };
  const SG = {
    esc: s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])),
    /** 「TOEFL iBT Practice — Set 03 (…)」 → 「토플 3회」. */
    name(e) {
      const set = /SET(\d+)$/.exec(e.examCode);
      if (e.kind === 'PRACTICE') return set ? '토플 ' + Number(set[1]) + '회' : '토플 1회 (짧은 맛보기)';
      if (/PRAC-(\d+)$/.test(e.examCode)) return 'SAT 연습 ' + Number(RegExp.$1) + '회';
      if (/-KO-/.test(e.examCode)) return 'SAT 짧은 세트 (한국어)';
      const mini = /MINI-(\d+)$/.exec(e.examCode);
      return mini ? 'SAT 짧은 세트 ' + Number(mini[1]) : e.title;
    },
    /** SAT은 시험 화면이 과목별 시간을 따로 재므로 전체 시간을 적지 않는다. */
    info(e) {
      return e.questionCount + '문항' + (e.kind === 'PRACTICE' ? ' · ' + Math.round(e.timeLimitSec / 60) + '분' : '');
    },
    result(e) {
      if (e.state === 'IN_PROGRESS') return '푸는 중';
      if (e.state !== 'DONE') return '';
      if (e.kind === 'SAT') return e.score == null ? '풀었어요' : '예상 ' + e.score + '점';
      return e.band == null ? '풀었어요' : '예상 밴드 ' + e.band + ' / 6';
    },
    runUrl: (kind, id) => (kind === 'SAT' ? '/naesintest/app/sat-run' : '/naesintest/app/tp-run') + '?attempt=' + encodeURIComponent(id),
    row(e) {
      const again = e.state === 'DONE', label = again ? '다시 풀기' : e.state === 'IN_PROGRESS' ? '이어 풀기' : '시작';
      const result = SG.result(e);
      return '<li><div><b>' + SG.esc(SG.name(e)) + '</b><span>' + SG.esc(SG.info(e)) + '</span>'
        + (result ? '<span class="sg-score">' + SG.esc(result) + '</span>' : '') + '</div><div class="sg-acts">'
        + (again ? '<button type="button" data-review="' + SG.esc(e.attemptId) + '">결과</button>' : '')
        + '<button type="button"' + (again ? ' class="is-line"' : '') + ' data-start="' + SG.esc(e.examCode) + '" data-kind="' + SG.esc(e.kind) + '">' + label + '</button></div></li>';
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = SG; return; }

  const $ = id => document.getElementById(id);
  let exams = [], kind = location.hash === '#sat' ? 'SAT' : 'PRACTICE';

  async function api(path, body) {
    const res = await fetch(API + path, Object.assign({ credentials: 'same-origin' },
      body ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) } : {}));
    if (res.status === 401) { location.href = '/student'; throw new Error('다시 들어와 주세요.'); }
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || '연결이 고르지 않아요. 잠시 뒤 다시 눌러 주세요.');
    return data;
  }

  function draw() {
    document.querySelectorAll('.sg-tabs button').forEach(b => b.setAttribute('aria-selected', String(b.dataset.kind === kind)));
    $('sgList').setAttribute('aria-labelledby', 'sgTab' + kind);
    $('sgList').innerHTML = exams.filter(e => e.kind === kind).map(SG.row).join('');
    $('sgNote').textContent = NOTE[kind];
  }

  document.querySelector('.sg-tabs').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    kind = b.dataset.kind; history.replaceState(null, '', kind === 'SAT' ? '#sat' : '#toefl'); draw();
  });
  $('sgList').addEventListener('click', async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.review) { location.href = '/naesintest/app/tp-review?attempt=' + encodeURIComponent(b.dataset.review); return; }
    b.disabled = true; $('sgStatus').textContent = '시험을 여는 중…';
    try {
      const attempt = await api('/attempts', { examCode: b.dataset.start });
      location.href = SG.runUrl(b.dataset.kind, attempt.attemptId);
    } catch (err) { $('sgStatus').textContent = err.message; b.disabled = false; }
  });
  api('/open-exams').then(list => { exams = list; $('sgStatus').textContent = ''; draw(); }).catch(err => { $('sgStatus').textContent = err.message; });
})();
