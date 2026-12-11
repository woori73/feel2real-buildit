/* 새 응시 기록(/dashboard/exam-results): 재원생 앱 응시 기록 — 원장·지정한 강사만. 점검 표시만 하고 지우지 않는다. */
(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  let onlyNew = true;
  const ER = {};
  ER.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));
  ER.when = iso => { const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso || ''); return m ? Number(m[2]) + '월 ' + Number(m[3]) + '일 ' + m[4] + ':' + m[5] : ''; };
  ER.wrong = items => (items || []).map(w => w.no + '번' + (w.topic ? '(' + w.topic + ')' : '')).join(', ');
  // 무응답: 응시 기록의 틀린 문항 이유가 「내 답 없음 · 정답 ③」(StudentExamAdminService.unanswered와 같은 규칙).
  ER.isBlank = w => !!w && typeof w.reason === 'string' && w.reason.indexOf('내 답 없음') === 0;
  /** 답 없는 응시(모든 채점 문항이 무응답). 시간 초과면 「미응시 / 시간 초과」. */
  ER.abandoned = r => r.totalCount > 0 && r.correctCount === 0 && (r.unansweredCount || 0) >= r.totalCount;
  ER.scoreText = r => ER.abandoned(r) ? (r.timedOut ? '미응시 / 시간 초과' : '미응시(답 없음)')
    : (r.score == null ? r.correctCount + '/' + r.totalCount : r.score + '/' + r.maxScore + '점') + (r.timedOut ? ' · 시간 초과' : '');
  /** 걸린 시간: 마감 뒤 제출(시간 초과)이면 실제 경과 시간 대신 제한 시간을 표시한다(며칠 뒤 자동 제출된 기록). */
  ER.duration = r => {
    const mmss = sec => Math.floor(sec / 60) + '분 ' + (sec % 60) + '초';
    if (r.timedOut) return '시간 초과(제한 ' + (r.timeLimitSec ? Math.round(r.timeLimitSec / 60) + '분' : '시간') + ' 지나 제출)';
    if (r.durationSec > 6 * 3600) return '확인 필요(6시간 넘게 열려 있었음)';
    return mmss(r.durationSec);
  };
  ER.reviewUrl = (r, businessId, no) => '/dashboard/exam-results/' + encodeURIComponent(r.resultId) + '/review?businessId='
    + encodeURIComponent(businessId) + (no != null ? '&q=' + encodeURIComponent(no) : '');
  /** 연속 번호를 묶는다: [101,102,103,105] → [[101,103],[105,105]]. */
  ER.ranges = nos => {
    const out = [];
    nos.forEach(n => { const last = out[out.length - 1]; if (last && n === last[1] + 1) last[1] = n; else out.push([n, n]); });
    return out;
  };
  /** 틀린 문항 칩(오답은 번호마다, 무응답은 연속 번호를 묶어서). 누르면 그 문항의 함께 점검 화면. */
  ER.chips = (r, businessId) => {
    const wrong = r.wrongItems || [];
    const answered = wrong.filter(w => !ER.isBlank(w));
    const blankNos = wrong.filter(ER.isBlank).map(w => Number(w.no)).filter(n => !isNaN(n));
    const chip = (no, label, cls, title) => '<a class="er-chip' + cls + '" href="' + ER.esc(ER.reviewUrl(r, businessId, no)) + '" title="' + ER.esc(title) + '">' + ER.esc(label) + '</a>';
    return (answered.length ? '<span class="er-chips"><span class="er-chip-label">오답</span>'
        + answered.map(w => chip(w.no, w.no, '', w.no + '번' + (w.topic ? ' · ' + w.topic : '') + ' — 눌러서 함께 점검')).join('') + '</span>' : '')
      + (blankNos.length ? '<span class="er-chips"><span class="er-chip-label">무응답</span>'
        + ER.ranges(blankNos).map(([a, b]) => chip(a, a === b ? String(a) : a + '–' + b, ' is-blank', (a === b ? a + '번' : a + '~' + b + '번') + ' 답 안 함')).join('') + '</span>' : '');
  };
  ER.item = (r, businessId) => '<li><div class="er-head"><b>' + ER.esc(r.studentName) + ' · ' + ER.esc(r.examTitle) + ' · ' + r.attemptNo + '번째 응시</b>'
    + '<span class="er-score' + (ER.abandoned(r) || r.timedOut ? ' is-timeout' : '') + '">' + ER.esc(ER.scoreText(r)) + '</span></div>'
    + '<span class="muted">' + ER.when(r.submittedAt) + ' · 정답 ' + r.correctCount + '/' + r.totalCount
    + ((r.unansweredCount || 0) ? ' · 무응답 ' + r.unansweredCount : '') + (r.timedOut ? ' · ' : ' · 걸린 시간 ') + ER.esc(ER.duration(r))
    + (r.checkedAt ? ' · ' + ER.when(r.checkedAt) + ' 점검' : '') + '</span>'
    + (r.wrongItems && r.wrongItems.length ? '<div class="er-wrong">' + ER.chips(r, businessId) + '</div>' : '<span class="er-wrong">모두 맞혔습니다.</span>')
    + '<div class="er-actions">'
    + (r.wrongItems && r.wrongItems.length ? '<a class="er-review" href="' + ER.esc(ER.reviewUrl(r, businessId, r.wrongItems[0].no)) + '">틀린 문항 점검</a>'
      + '<span class="er-progress">점검 ' + (r.reviewDone || 0) + '/' + (r.reviewTotal || r.wrongItems.length) + '</span>' : '')
    + (r.checkedAt ? '' : '<button type="button" data-check="' + r.resultId + '">점검함</button>') + '</div></li>';

  async function json(url, opts) {
    const res = await fetchAuth(url, opts);
    const text = await res.text();
    if (!res.ok) throw new Error(text || '불러오지 못했습니다.');
    return text ? JSON.parse(text) : null;
  }
  function msg(t) { $('msg').textContent = t || ''; $('msg').style.display = t ? 'block' : 'none'; }

  async function load() {
    msg('');
    try {
      const d = await json('/api/exam-results?businessId=' + encodeURIComponent($('business').value) + '&onlyNew=' + onlyNew);
      $('newCount').textContent = d.newCount ? '(' + d.newCount + ')' : '';
      $('list').innerHTML = d.results.map(r => ER.item(r, $('business').value)).join('') || '<li class="muted">' + (onlyNew ? '새 응시 기록이 없습니다.' : '응시 기록이 없습니다.') + '</li>';
      $('list').querySelectorAll('[data-check]').forEach(b => b.addEventListener('click', async () => {
        b.disabled = true;
        try { await json('/api/exam-results/' + b.dataset.check + '/check?businessId=' + encodeURIComponent($('business').value), { method: 'POST' }); load(); }
        catch (e) { b.disabled = false; msg(e.message); }
      }));
    } catch (e) { $('list').innerHTML = ''; msg(e.message); }
  }

  async function boot() {
    const list = await json('/api/exam-results/businesses');
    if (!list.length) { msg('원장님이 지정한 사람만 응시 기록을 볼 수 있습니다.'); return; }
    list.forEach(b => $('business').add(new Option(b.name, String(b.businessId))));
    $('business').addEventListener('change', load);
    $('tabNew').addEventListener('click', () => { onlyNew = true; $('tabNew').setAttribute('aria-pressed', 'true'); $('tabAll').setAttribute('aria-pressed', 'false'); load(); });
    $('tabAll').addEventListener('click', () => { onlyNew = false; $('tabAll').setAttribute('aria-pressed', 'true'); $('tabNew').setAttribute('aria-pressed', 'false'); load(); });
    load();
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = ER;
  if (typeof document !== 'undefined' && document.addEventListener) document.addEventListener('DOMContentLoaded', () => boot().catch(e => msg(e.message)));
})();
