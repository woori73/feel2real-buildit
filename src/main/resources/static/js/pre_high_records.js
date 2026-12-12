/*
 * 예비고1 모의고사 첫 화면의 「내 응시 기록」(2026-12-12).
 * 학원에 연결된 학생 회원이 다 푼 회차는 새 응시 기록에 남고, 선생님이 틀린 문항을 함께 점검한다.
 * 여기서는 내 기록 목록만 보여 주고, 누르면 해설·선생님 점검(읽기 전용) 화면으로 간다. 기록이 없으면 칸을 숨긴 채로 둔다.
 */
(function () {
  'use strict';
  const PR = {};
  const esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  /** 「2026-12-12T10:05:00」 → 「12월 12일 10:05」. */
  PR.when = function (iso) {
    const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(String(iso || ''));
    return m ? Number(m[2]) + '월 ' + Number(m[3]) + '일 ' + m[4] + ':' + m[5] : '';
  };

  /** 내 기록 해설 화면 주소(로그인 전용 화면). */
  PR.recordUrl = id => '/naesintest/pre-high/records/' + encodeURIComponent(id);

  /** 기록 한 줄: 제목 · 일시 · 점수 · 틀린 문항 수(누르면 해설). */
  PR.itemHtml = function (r) {
    const wrong = r.wrongCount ? '틀린 문항 ' + r.wrongCount + '개' : '모두 맞혔습니다';
    return '<li><a href="' + esc(PR.recordUrl(r.resultId)) + '">'
      + '<b>' + esc(r.examTitle) + '</b>'
      + '<span>' + esc(PR.when(r.submittedAt)) + ' · ' + esc(r.score) + ' / ' + esc(r.maxScore) + '점 · ' + esc(wrong) + '</span>'
      + '</a></li>';
  };

  PR.listHtml = records => records.map(PR.itemHtml).join('');

  async function boot() {
    const box = document.getElementById('ph-records');
    if (!box) return;
    try {
      const res = await fetch('/api/naesintest/pre-high/records', { credentials: 'same-origin' });
      if (!res.ok) return;
      const records = await res.json();
      if (!records.length) return;
      document.getElementById('ph-records-list').innerHTML = PR.listHtml(records.slice(0, 20));
      box.hidden = false;
    } catch (e) { /* 기록을 못 읽으면 칸을 숨긴 채로 둔다 */ }
  }

  if (typeof document !== 'undefined') document.addEventListener('DOMContentLoaded', boot);
  if (typeof module !== 'undefined' && module.exports) module.exports = PR;
})();
