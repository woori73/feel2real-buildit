/* 원장용 F2R 학원 전용 코디 주간 리포트(/easy/student-codi). 실명 없이 숫자·학년·익명 번호만. */
(function () {
  'use strict';
  const BASE = '/api/admin/easy/student-codi';
  const $ = id => document.getElementById(id);
  const esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));
  const KIND = { FEEDBACK: '바라는 점', SUGGESTION: '제안', ISSUE: '불편' };
  const STATUS = { NEW: '검토 전', ADOPTED: '채택', REFLECTED: '반영됨', DECLINED: '보류' };

  async function api(path, opts) {
    const sep = path.indexOf('?') >= 0 ? '&' : '?';
    const res = await fetchAuth(BASE + path + sep + 'businessId=' + encodeURIComponent($('business').value),
      Object.assign({ headers: { 'Content-Type': 'application/json' } }, opts || {}));
    const text = await res.text();
    if (!res.ok) throw new Error(text || '요청을 처리하지 못했습니다.');
    return text ? JSON.parse(text) : null;
  }

  const list = (id, items, render, empty) => {
    $(id).innerHTML = items && items.length ? items.map(render).join('') : '<li class="muted">' + (empty || '아직 없음') + '</li>';
  };

  function kpi(label, value) { return '<div class="kpi"><b>' + esc(value) + '</b><span>' + esc(label) + '</span></div>'; }

  async function load() {
    $('msg').textContent = '';
    try {
      const r = await api('/report' + ($('week').value ? '?week=' + $('week').value : ''));
      $('summary').innerHTML = r.summary.map(esc).join('<br>');
      const ch = r.channels || {};
      $('kpis').innerHTML = [
        kpi('초대(코드 발급)', r.invited), kpi('가입(코디 시작)', r.joined), kpi('이번 주 사용', r.activeWeek),
        kpi('주 3회 이상', r.active3PerWeek), kpi('4주 잔존', r.retention4wPct == null ? '집계 중' : r.retention4wPct + '%'),
        kpi('1인당 AI 비용(주)', r.costPerPersonWon + '원'), kpi('전체 AI 비용(주)', r.costTotalWon + '원'),
        // 이번 달 학원 전체 학생 코디 비용 / 월 상한. 다 차면 학생 질문이 모델 호출 전에 막힌다.
        kpi('이번 달 AI 비용 / 상한', r.monthBudget ? r.monthBudget.spentWon.toLocaleString('ko-KR') + ' / '
          + r.monthBudget.capWon.toLocaleString('ko-KR') + '원' + (r.monthBudget.reached ? ' (다 참: 학생 질문 멈춤)' : '') : '-'),
        kpi('첫 사용까지(중앙값)', r.firstUseMedianMin == null ? '-' : r.firstUseMedianMin + '분'),
        kpi('버튼·사진 비율', r.buttonPct + '%'), kpi('버튼/사진/입력/음성', (ch.BUTTON || 0) + '/' + (ch.PHOTO || 0) + '/' + (ch.TYPED || 0) + '/' + (ch.VOICE || 0)),
        kpi('개선 반영', r.reflectedCount + '건')].join('');
      list('candidates', r.candidates, c => '<li><span>' + c.priority + '. ' + esc(c.title) + ' <span class="muted">' + esc(c.reason) + ' · 학생 투표 ' + c.votes + '</span></span></li>');
      list('ranking', r.featureRanking, f => '<li><span>' + esc(f.label) + '</span><span class="muted">' + f.uses + '회 · 실패 ' + f.fails + ' · 중단 ' + f.abandons + ' · 평균 ' + Math.round(f.avgLatencyMs / 100) / 10 + '초</span></li>');
      list('dropoffs', r.dropoffs, f => '<li><span>' + esc(f.label) + '</span><span class="muted">' + f.uses + '번 중 ' + (f.fails + f.abandons) + '번 끊김</span></li>', '끊김이 잦은 곳 없음');
      list('missing', r.missingRequests, d => '<li><span>' + esc(d.label) + '</span><span class="muted">' + d.count + '건</span></li>');
      list('voices', r.voices, v => '<li><span>' + esc(KIND[v.kind] || v.kind) + ' · ' + esc(v.summary) + ' <span class="muted">' + (v.grade ? StudentGrade.label(null, v.grade) + ' · ' : '') + esc(v.who) + ' · ' + esc(STATUS[v.status]) + '</span></span>'
        + '<span class="row-btns">' + ['ADOPTED', 'REFLECTED', 'DECLINED'].map(s => '<button type="button" data-id="' + v.id + '" data-status="' + s + '">' + STATUS[s] + '</button>').join('') + '</span></li>');
      list('reflected', r.reflected, x => '<li><span>' + esc(x.summary) + '</span><span class="muted">' + esc(x.reflectedOn || '') + (x.releaseRef ? ' · ' + esc(x.releaseRef) : '') + (x.credit ? ' · 별명 표시' : '') + '</span></li>');
      $('promo').innerHTML = (r.promo && r.promo.lines || []).map(esc).join('<br>');
      const consents = await api('/consents');
      const names = await api('/features');
      list('consents', consents, s => '<li><span>' + esc(s.maskedName) + ' · ' + StudentGrade.label(null, s.grade) + ' · ' + (s.consent ? '동의 완료(' + esc(s.consent) + ')' : '미동의') + '</span>'
        + (s.consent ? '' : '<button type="button" data-consent="' + s.studentId + '">서면 동의 받음</button>')
        + Object.keys(names).map(k => { const on = !s.features || s.features[k] !== false;
          return '<button type="button" data-feature="' + esc(k) + '" data-student="' + s.studentId + '" data-on="' + (on ? '0' : '1') + '">'
            + esc(names[k]) + (on ? ' 켜짐' : ' 꺼짐') + '</button>'; }).join('') + '</li>', '초대한 학생 없음');
    } catch (e) { $('msg').textContent = e.message; }
  }

  document.addEventListener('click', async e => {
    const t = e.target;
    try {
      if (t.dataset && t.dataset.status) {
        const body = { status: t.dataset.status };
        if (t.dataset.status === 'REFLECTED') body.releaseRef = prompt('관련 PR·릴리스 번호(없으면 비워 두세요)', '') || null;
        await api('/contributions/' + t.dataset.id, { method: 'POST', body: JSON.stringify(body) });
        load();
      } else if (t.dataset && t.dataset.consent) {
        if (!confirm('보호자 서면 동의서를 받았나요?')) return;
        await api('/consents/' + t.dataset.consent, { method: 'POST' });
        load();
      } else if (t.dataset && t.dataset.feature) {
        await api('/features/' + t.dataset.student, { method: 'POST', body: JSON.stringify({ feature: t.dataset.feature, on: t.dataset.on === '1' }) });
        load();
      }
    } catch (err) { $('msg').textContent = err.message; }
  });

  document.addEventListener('DOMContentLoaded', async () => {
    const businesses = await Easy.loadBusinesses();
    businesses.forEach(b => $('business').add(new Option(b.name, String(b.businessId))));
    $('reload').addEventListener('click', load);
    $('business').addEventListener('change', load);
    if (businesses.length) load();
  });
})();
