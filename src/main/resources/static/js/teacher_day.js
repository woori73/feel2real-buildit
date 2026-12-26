// 원장·강사 앱의 출결(/teacher/attendance)과 수납(/teacher/tuition). 한 번 눌러 적고, 다시 눌러 취소한다.
(function () {
  'use strict';
  const ACTS = [['CHECK_IN', '등원'], ['CHECK_OUT', '하원'], ['LATE', '지각'], ['ABSENT', '결석']];
  const won = n => Number(n || 0).toLocaleString('ko-KR') + '원';
  /** 출결 단추 네 개: 누른 것은 시각을 보이고, 다시 누르면 취소할 기록 번호를 갖는다. */
  const actsOf = marks => ACTS.map(([type, label]) => {
    const m = marks.find(x => x.type === type);
    return { type, label: m ? label + ' ' + m.time : label, eventId: m ? m.eventId : null };
  });
  /** 오늘 올 수 있는 학생과 오늘 기록이 있는 학생이 위로 온다. 다른 요일에만 오는 학생은 접어 둔다. */
  const splitToday = rows => ({ main: rows.filter(r => r.today || r.marks.length), rest: rows.filter(r => !r.today && !r.marks.length) });
  const attendanceSum = rows => {
    const n = type => rows.filter(r => r.marks.some(m => m.type === type)).length;
    return '등원 ' + n('CHECK_IN') + '명 · 하원 ' + n('CHECK_OUT') + '명 · 결석 ' + n('ABSENT') + '명';
  };
  const tuitionSum = rows => {
    const left = rows.filter(r => r.state !== 'PAID' && r.fee > 0);
    return '받은 돈 ' + won(rows.reduce((a, r) => a + r.paid, 0)) + ' · 아직 ' + left.length + '명 ' + won(left.reduce((a, r) => a + r.fee - r.paid, 0));
  };
  /** 수납 한 줄: 아직 안 낸 학생이 위, 낸 학생은 아래. */
  const splitPaid = rows => ({ main: rows.filter(r => r.state !== 'PAID'), rest: rows.filter(r => r.state === 'PAID') });
  function tuitionLine(r) {
    if (r.state === 'PAID') return won(r.fee) + (r.paidOn ? ' · ' + Number(r.paidOn.slice(5, 7)) + '/' + Number(r.paidOn.slice(8)) + ' 냄' : ' 냄');
    if (r.fee == null) return '수강료를 아직 안 적었어요';
    return r.paid > 0 ? won(r.fee) + ' 중 ' + won(r.paid) + ' 냄' : won(r.fee);
  }
  /** 「250,000」처럼 적은 금액. 숫자가 아니면 null. */
  const amountOf = text => { const t = String(text || '').replace(/[,\s원]/g, ''); return /^\d{1,9}$/.test(t) ? Number(t) : null; };
  if (typeof module !== 'undefined' && module.exports) { module.exports = { actsOf, splitToday, attendanceSum, tuitionSum, splitPaid, tuitionLine, amountOf }; return; }

  const $ = id => document.getElementById(id);
  const tuition = document.body.dataset.kind === 'tuition';
  const status = text => { $('tdStatus').hidden = !text; $('tdStatus').textContent = text || ''; };
  let business = null, owner = false, rows = [], editing = null; // owner가 아니면(권한을 받은 선생님) 학생 등록·고치기·수강료 적기를 감춘다
  async function call(method, path, body, query) {
    const q = new URLSearchParams(Object.assign({}, business ? { businessId: business } : {}, tuition && $('tdMonth').value ? { month: $('tdMonth').value } : {}, query));
    let res;
    try { res = await fetch('/api/tutor/easy/day' + path + '?' + q, { method, credentials: 'same-origin', headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher?app=1'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) {
      const got = await res.json().catch(() => null);
      throw Object.assign(new Error((got && got.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'), { status: res.status });
    }
    return res.json();
  }
  const make = (tag, cls, text) => { const el = document.createElement(tag); if (cls) el.className = cls; if (text) el.textContent = text; return el; };
  /** 누르는 동안 그 줄의 단추를 잠그고, 끝나면 새 목록으로 다시 그린다. */
  async function press(li, work) {
    li.querySelectorAll('button').forEach(b => { b.disabled = true; });
    try { rows = await work(); status(''); } catch (e) { status(e.message); }
    draw();
  }
  function who(r, small) {
    const box = make('div', 'td-who');
    box.append(make('strong', '', r.name), make('small', '', small));
    if (!owner) return box;
    const edit = make('button', 'na-link', '고치기');
    edit.type = 'button'; edit.setAttribute('aria-label', r.name + ' 고치기');
    edit.addEventListener('click', () => openForm(r));
    box.append(edit);
    return box;
  }
  function act(label, pressed, onClick, type) {
    const b = make('button', 'td-act', label);
    b.type = 'button'; b.setAttribute('aria-pressed', String(pressed)); if (type) b.dataset.type = type;
    b.addEventListener('click', onClick);
    return b;
  }
  function attendanceRow(r) {
    const li = make('li', 'td-row'), acts = make('div', 'td-acts');
    for (const a of actsOf(r.marks)) acts.append(act(a.label, !!a.eventId, () => {
      if (a.eventId && !confirm(r.name + ' ' + a.label + ' 기록을 취소할까요?')) return;
      press(li, () => a.eventId ? call('DELETE', '/attendance/events/' + a.eventId) : call('POST', '/attendance/' + r.studentId, { type: a.type }));
    }, a.type));
    li.append(who(r, r.gradeLabel || ''), acts);
    return li;
  }
  function tuitionRow(r) {
    const li = make('li', 'td-row'), acts = make('div', 'td-acts');
    if (r.state !== 'PAID') acts.append(r.fee > 0
      ? act(r.paid > 0 ? '나머지 냈어요' : '냈어요', false, () => press(li, () => call('POST', '/tuition/' + r.studentId + '/paid')))
      : owner ? act('수강료 적기', false, () => openForm(r)) : '원장님이 수강료를 적으면 누를 수 있어요.');
    else if (r.canUndo) acts.append(act('취소', false, () => { if (confirm(r.name + ' 수강료를 안 낸 것으로 되돌릴까요?')) press(li, () => call('DELETE', '/tuition/' + r.studentId + '/paid')); }));
    li.append(who(r, tuitionLine(r)), acts);
    return li;
  }
  function draw() {
    const { main, rest } = tuition ? splitPaid(rows) : splitToday(rows);
    $('tdMain').replaceChildren(...main.map(tuition ? tuitionRow : attendanceRow));
    $('tdOthers').replaceChildren(...rest.map(tuition ? tuitionRow : attendanceRow));
    $('tdRest').hidden = !rest.length;
    $('tdRestTitle').textContent = (tuition ? '낸 학생 ' : '다른 학생 ') + rest.length + '명';
    $('tdSum').textContent = rows.length ? (tuition ? tuitionSum(rows) : attendanceSum(rows)) : owner ? '아직 등록한 학생이 없어요. 아래에서 등록해 주세요.' : '아직 등록한 학생이 없어요.';
  }
  const load = async () => { rows = await call('GET', tuition ? '/tuition' : '/attendance'); draw(); };
  /** 고치기: 출결 화면은 이름·학교·학년, 수납 화면은 수강료만 고친다. 새 학생은 모두 적는다. */
  function openForm(r) {
    editing = r || null;
    const feeOnly = !!r && tuition;
    $('tdFormTitle').textContent = r ? r.name + ' 고치기' : '학생 등록';
    $('tdName').value = r ? r.name : ''; $('tdSchool').value = (r && r.school) || ''; $('tdGrade').value = (r && r.grade) || '';
    $('tdFee').value = r && r.fee ? Number(r.fee).toLocaleString('ko-KR') : '';
    $('tdName').parentElement.hidden = feeOnly; $('tdSchool').closest('.td-pair').hidden = feeOnly;
    $('tdFeeBox').hidden = !!r && !tuition; $('tdLeave').hidden = !r || tuition;
    $('tdForm').hidden = false; $('tdAdd').hidden = true;
    $('tdForm').scrollIntoView({ block: 'center' }); (feeOnly ? $('tdFee') : $('tdName')).focus();
  }
  const closeForm = () => { $('tdForm').hidden = true; $('tdAdd').hidden = false; editing = null; };
  async function save(event) {
    event.preventDefault();
    const fee = amountOf($('tdFee').value);
    if ($('tdFee').value.trim() && fee === null) { status('수강료를 숫자로 적어 주세요.'); return; }
    const form = { name: $('tdName').value, school: $('tdSchool').value, grade: $('tdGrade').value ? Number($('tdGrade').value) : null, fee };
    $('tdSave').disabled = true;
    try {
      if (editing && tuition) await call('PUT', '/tuition/' + editing.studentId + '/fee', { amount: fee });
      else if (editing) await call('PUT', '/students/' + editing.studentId, form);
      else await call('POST', '/students', form);
      closeForm(); await load(); status('저장했어요.');
    } catch (e) { status(e.message); }
    $('tdSave').disabled = false;
  }
  async function start() {
    const now = new Date(Date.now() + 9 * 3600 * 1000);
    if (tuition) { $('tdMonth').value = now.toISOString().slice(0, 7); $('tdWhen').textContent = '이번 달 수강료'; }
    else $('tdWhen').textContent = (now.getUTCMonth() + 1) + '월 ' + now.getUTCDate() + '일 ' + '일월화수목금토'[now.getUTCDay()] + '요일';
    let list;
    try { list = await call('GET', '/businesses', null, { tuition }); }
    catch (e) { if (e.status !== 403) throw e; list = []; }
    if (!list.length) { $('tdNoAcademy').hidden = false; return; }
    const pick = b => { business = b.businessId; owner = b.owner; $('tdAdd').hidden = !owner; };
    pick(list[0]);
    $('tdBusiness').addEventListener('change', () => { closeForm(); pick(list.find(b => b.businessId === Number($('tdBusiness').value))); load().catch(e => status(e.message)); });
    $('tdBusiness').hidden = list.length < 2;
    $('tdBusiness').replaceChildren(...list.map(b => new Option(b.name, b.businessId)));
    $('tdBody').hidden = false;
    await load();
  }
  if (tuition) $('tdMonth').addEventListener('change', () => { $('tdWhen').textContent = Number($('tdMonth').value.slice(5)) + '월 수강료'; load().catch(e => status(e.message)); });
  $('tdAdd').addEventListener('click', () => openForm(null));
  $('tdCancel').addEventListener('click', closeForm);
  $('tdForm').addEventListener('submit', save);
  $('tdLeave').addEventListener('click', () => {
    if (!editing || !confirm(editing.name + ' 학생을 그만둔 학생으로 옮길까요? 출결과 수납 기록은 남습니다.')) return;
    call('POST', '/students/' + editing.studentId + '/leave').then(() => { closeForm(); return load(); }).then(() => status('옮겼어요.')).catch(e => status(e.message));
  });
  start().catch(e => status(e.message));
})();
