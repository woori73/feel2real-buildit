/*
 * 학생 앱 보내기(/easy/student-app, 원장 전용): 이름 옆 「앱 링크 보내기」 하나. 접속 막기·시험 배정·응시 기록은 「더 보기」에 있다.
 * 접속 코드는 화면에 나오지 않는다(원장 지시 2026-12-24).
 */
(function () {
  'use strict';
  const BASE = '/api/admin/easy/student-app';
  const $ = id => document.getElementById(id);
  let current = null;

  const SA = {};
  SA.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));
  SA.when = iso => { const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso || ''); return m ? m[1] + '.' + m[2] + '.' + m[3] + ' ' + m[4] + ':' + m[5] : ''; };
  SA.stateLabel = c => !c || !c.active ? '아직 안 보냄' : c.lastUsedAt ? '마지막 접속 ' + SA.when(c.lastUsedAt) : '아직 안 들어옴';
  /** 이름 찾기: 띄어쓰기는 무시한다. */
  SA.nameMatches = (name, query) => String(name || '').replace(/\s/g, '').includes(String(query || '').replace(/\s/g, ''));
  SA.score = r => r.score == null ? r.correctCount + '/' + r.totalCount : r.score + '/' + r.maxScore + '점';
  /** 휴대폰에서는 학생 칸·오류 문구가 목록 아래·위로 화면 밖에 열린다 → 그 자리로 화면을 옮긴다(2026-12-04, 「관리 눌러도 반응 없음」). */
  SA.reveal = el => { if (el && typeof el.scrollIntoView === 'function') { el.scrollIntoView({ behavior: 'smooth', block: 'start' }); return true; } return false; };
  SA.duration = sec => Math.floor((sec || 0) / 60) + '분 ' + ((sec || 0) % 60) + '초';

  const grades = () => typeof StudentGrade !== 'undefined' ? StudentGrade : require('./student_grade.js');
  /** 학생 한 줄: 「앱 링크 보내기」를 누르면 바로 아래 칸에 카톡 보내기가 나온다. */
  SA.studentRow = r => '<li data-name="' + SA.esc(r.name) + '"><div class="sa-who"><b>' + SA.esc(r.name) + '</b><span class="muted">'
    + SA.esc([((r.school || '') + (r.grade ? ' ' + grades().label(r.school, r.grade) : '')).trim(), SA.stateLabel(r.code)].filter(Boolean).join(' · ')) + '</span></div>'
    + '<button type="button" class="btn-primary" data-link="' + r.studentId + '">앱 링크 보내기</button>'
    + '<button type="button" class="sa-more" data-open="' + r.studentId + '">더 보기</button></li>';

  /** 배정 목록: 종류(내신·TOEIC·iBT·어휘·SAT)마다 묶음(optgroup)으로, 서버가 준 순서 그대로(2026-11-24). */
  SA.examOptionsHtml = function (list) {
    const groups = [];
    (list || []).forEach(e => {
      const label = e.kindLabel || '기타';
      let g = groups.find(x => x.label === label);
      if (!g) { g = { label, items: [] }; groups.push(g); }
      g.items.push('<option value="' + SA.esc(e.examCode) + '">' + SA.esc(e.title) + ' (' + e.questionCount + '문항)</option>');
    });
    return groups.map(g => '<optgroup label="' + SA.esc(g.label) + '">' + g.items.join('') + '</optgroup>').join('');
  };

  const bid = () => $('business').value;
  async function api(path, opts) {
    const sep = path.indexOf('?') >= 0 ? '&' : '?';
    const res = await fetchAuth(BASE + path + sep + 'businessId=' + encodeURIComponent(bid()),
      Object.assign({ headers: { 'Content-Type': 'application/json' } }, opts || {}));
    const text = await res.text();
    if (!res.ok) throw new Error(text || '요청을 처리하지 못했습니다.');
    return text ? JSON.parse(text) : null;
  }
  function msg(t) { const m = $('msg'); m.textContent = t || ''; m.className = 'msg err'; m.style.display = t ? 'block' : 'none'; if (t) SA.reveal(m); }

  async function loadStudents() {
    const rows = await api('/students');
    $('students').innerHTML = rows.map(SA.studentRow).join('') || '<li class="muted">다니는 학생이 없습니다.</li>';
    findName();
    $('students').querySelectorAll('[data-link]').forEach(b => b.addEventListener('click', () => sendLink(b)));
    $('students').querySelectorAll('[data-open]').forEach(b => b.addEventListener('click', () => open(Number(b.dataset.open))));
  }

  /** 누른 학생 이름 바로 아래에 보내기 칸을 연다. 다시 누르면 닫는다. */
  function sendLink(button) {
    const row = button.closest('li');
    const opened = $('students').querySelector('.sl-box');
    const again = opened && opened.parentElement === row;
    if (opened) opened.remove();
    if (again) return;
    const box = document.createElement('div');
    box.className = 'sl-box';
    row.append(box);
    StudentLink.open(box, bid(), button.dataset.link, row.dataset.name);
  }

  function findName() {
    $('students').querySelectorAll('li[data-name]').forEach(r => { r.hidden = !SA.nameMatches(r.dataset.name, $('findName').value); });
  }

  function renderPanel(p) {
    current = p.studentId;
    $('panel').hidden = false;
    $('panelTitle').textContent = p.name + ' 학생';
    $('codeState').textContent = SA.stateLabel(p.code);
    $('revoke').disabled = !p.code.active;
    $('assigned').innerHTML = p.assignments.map(a => '<li><span>' + SA.esc(a.title) + ' <span class="muted">' + SA.when(a.assignedAt) + ' 배정</span></span>'
      + '<button type="button" data-remove="' + SA.esc(a.examCode) + '">빼기</button></li>').join('') || '<li class="muted">배정한 시험이 없습니다.</li>';
    $('assigned').querySelectorAll('[data-remove]').forEach(b => b.addEventListener('click', async () => {
      try { renderPanel(await api('/students/' + current + '/assignments?examCode=' + encodeURIComponent(b.dataset.remove), { method: 'DELETE' })); loadStudents(); } catch (e) { msg(e.message); }
    }));
    $('results').innerHTML = p.results.map(r => '<li><span>' + SA.esc(r.examTitle) + ' · ' + r.attemptNo + '번째 · <b>' + SA.esc(SA.score(r)) + '</b>'
      + ' <span class="muted">' + SA.when(r.submittedAt) + ' · ' + SA.duration(r.durationSec) + (r.checkedAt ? ' · 점검함' : ' · 새 기록') + '</span></span></li>').join('')
      || '<li class="muted">아직 응시 기록이 없습니다.</li>';
  }

  async function open(studentId, reveal) {
    try { renderPanel(await api('/students/' + studentId)); if (reveal !== false) SA.reveal($('panel')); return true; } catch (e) { msg(e.message); return false; }
  }

  async function revoke() {
    if (!current || !confirm('이 학생의 앱이 바로 닫힙니다. 기록은 남습니다. 다시 열려면 「앱 링크 보내기」를 누르면 됩니다. 막을까요?')) return;
    try { await api('/students/' + current + '/code', { method: 'DELETE' }); open(current); loadStudents(); } catch (e) { msg(e.message); }
  }

  async function loadExams() {
    const list = await fetchAuth(BASE + '/exams').then(r => r.json());
    $('exam').innerHTML = SA.examOptionsHtml(list);
  }

  async function loadViewers() {
    const list = await api('/viewers');
    renderViewers(list);
  }
  function renderViewers(list) {
    $('viewers').innerHTML = list.map(v => '<li><span>' + SA.esc(v.name || v.loginId) + ' <span class="muted">' + SA.esc(v.loginId) + ' · ' + SA.esc(v.role) + '</span></span>'
      + '<button type="button" data-viewer="' + v.userId + '">해제</button></li>').join('') || '<li class="muted">지정한 사람이 없습니다(원장만 봅니다).</li>';
    $('viewers').querySelectorAll('[data-viewer]').forEach(b => b.addEventListener('click', async () => {
      try { renderViewers(await api('/viewers/' + b.dataset.viewer, { method: 'DELETE' })); } catch (e) { msg(e.message); }
    }));
  }

  async function boot() {
    const businesses = await Easy.loadBusinesses();
    businesses.forEach(b => $('business').add(new Option(b.name, String(b.businessId))));
    $('businessRow').hidden = businesses.length < 2; // 학원이 하나면 고를 것이 없다
    $('business').addEventListener('change', () => { $('panel').hidden = true; loadStudents(); loadViewers(); });
    $('findName').addEventListener('input', findName);
    $('revoke').addEventListener('click', revoke);
    $('assign').addEventListener('click', async () => {
      if (!current || !$('exam').value) return;
      try { renderPanel(await api('/students/' + current + '/assignments', { method: 'POST', body: JSON.stringify({ examCode: $('exam').value }) })); loadStudents(); } catch (e) { msg(e.message); }
    });
    $('addViewer').addEventListener('click', async () => {
      try { renderViewers(await api('/viewers', { method: 'POST', body: JSON.stringify({ loginId: $('viewerId').value }) })); $('viewerId').value = ''; } catch (e) { msg(e.message); }
    });
    if (!businesses.length) return;
    await Promise.all([loadStudents(), loadExams(), loadViewers()]);
    const want = new URLSearchParams(location.search).get('studentId');
    if (want) open(Number(want));
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = SA;
  if (typeof document !== 'undefined' && document.addEventListener) document.addEventListener('DOMContentLoaded', () => boot().catch(e => msg(e.message)));
})();
