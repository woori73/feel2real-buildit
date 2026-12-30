/**
 * /easy/students — 원장 목록/등록/수정 + ?id= 상세(수납 합계·내역).
 */
(function () {
  let editingId = null;

  const STATUS_LABEL = { ENROLLED: '재원', WITHDRAWN: '퇴원', GRADUATED: '졸업' };

  async function init() {
    await Easy.guardAdmin();
    document.getElementById('btnSave').addEventListener('click', save);
    document.getElementById('toggleForm').addEventListener('click', toggleForm);
    const id = new URLSearchParams(location.search).get('id');
    if (id) {
      await showDetail(id);
    } else {
      await showList();
    }
  }

  function toggleForm() {
    const form = document.getElementById('studentForm');
    const btn = document.getElementById('toggleForm');
    const hidden = form.style.display === 'none';
    form.style.display = hidden ? 'block' : 'none';
    btn.textContent = hidden ? '접기 ›' : '펼치기 ›';
  }

  async function showList() {
    document.getElementById('listView').style.display = 'block';
    document.getElementById('detailView').style.display = 'none';
    const res = await fetchAuth('/api/admin/easy/students');
    if (!res.ok) throw new Error('목록 조회 실패');
    renderList(await res.json());
  }

  function renderList(students) {
    const ul = document.getElementById('studentList');
    ul.innerHTML = '';
    if (!students.length) {
      ul.innerHTML = '<li class="empty">등록된 학생이 없습니다.</li>';
      return;
    }
    students.forEach(s => {
      const a = document.createElement('a');
      a.className = 'item';
      a.href = '/easy/students?id=' + encodeURIComponent(s.studentId);
      const top = document.createElement('div');
      top.className = 'row';
      const name = document.createElement('span');
      name.className = 't';
      name.textContent = s.name + (s.school ? ' · ' + s.school + (s.grade ? ' ' + StudentGrade.label(s.school, s.grade) : '') : '');
      const badge = document.createElement('span');
      badge.className = 'badge';
      badge.textContent = STATUS_LABEL[s.status] || s.status;
      top.appendChild(name);
      top.appendChild(badge);
      const sub = document.createElement('div');
      sub.className = 'row';
      const info = document.createElement('span');
      info.className = 's';
      const parts = [];
      if (s.balance > 0) parts.push('미수 ' + Easy.fmtWon(s.balance));
      else parts.push('미수 없음');
      parts.push('누적 납부 ' + Easy.fmtWon(s.paidTotal));
      info.textContent = parts.join(' · ');
      const edit = document.createElement('button');
      edit.type = 'button';
      edit.className = 'btn-edit-link';
      edit.textContent = '수정';
      edit.addEventListener('click', ev => { ev.preventDefault(); startEdit(s); });
      sub.appendChild(info);
      sub.appendChild(edit);
      const twin = students.find(o => o.name === s.name && o.studentId !== s.studentId);
      if (twin) sub.appendChild(mergeButton(s, twin));
      a.appendChild(top);
      a.appendChild(sub);
      ul.appendChild(a);
    });
  }

  /** 같은 이름이 두 번 있을 때: 이 기록을 남기고 다른 기록을 합친 뒤 지운다. 두 번 눌러야 실행한다. */
  function mergeButton(keep, remove) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'btn-edit-link';
    button.textContent = '#' + keep.studentId + ' 남기고 #' + remove.studentId + ' 합쳐 삭제';
    let armed = false;
    button.addEventListener('click', async ev => {
      ev.preventDefault();
      if (!armed) {
        armed = true;
        button.textContent = '같은 학생이면 한 번 더 (#' + remove.studentId + ' 삭제, 되돌릴 수 없음)';
        return;
      }
      button.disabled = true;
      const res = await fetchAuth('/api/admin/easy/students/' + keep.studentId + '/merge', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ removeStudentId: remove.studentId })
      });
      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        Easy.showError('formError', body.message || '합치지 못했습니다.');
        return;
      }
      Easy.showOk('formOk', '#' + remove.studentId + ' 기록을 #' + keep.studentId + '로 합치고 삭제했습니다.');
      await showList();
    });
    return button;
  }

  function readForm() {
    return {
      name: document.getElementById('fName').value.trim(),
      status: document.getElementById('fStatus').value,
      school: document.getElementById('fSchool').value.trim(),
      grade: document.getElementById('fGrade').value === ''
        ? 0 : Number(document.getElementById('fGrade').value),
      phone: document.getElementById('fPhone').value.trim() || null,
      parentPhone: document.getElementById('fParentPhone').value.trim() || null,
      enrolledOn: document.getElementById('fEnrolledOn').value || null,
      memo: document.getElementById('fMemo').value.trim() || null
    };
  }

  async function save() {
    const errEl = document.getElementById('formError');
    errEl.style.display = 'none';
    Easy.hideMsg('formOk');
    const body = readForm();
    if (!body.name) {
      Easy.showError('formError', '학생 이름을 입력해 주세요.');
      return;
    }
    const url = editingId
      ? '/api/admin/easy/students/' + encodeURIComponent(editingId)
      : '/api/admin/easy/students';
    const res = await fetchAuth(url, {
      method: editingId ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    if (!res.ok) {
      Easy.showError('formError', await res.text() || '저장에 실패했습니다.');
      return;
    }
    const wasEdit = !!editingId;
    resetForm();
    Easy.showOk('formOk', wasEdit ? '학생 정보가 수정되었습니다.' : '학생이 등록되었습니다.');
    await showList();
  }

  function resetForm() {
    editingId = null;
    document.getElementById('btnSave').textContent = '등록하기';
    ['fName', 'fSchool', 'fGrade', 'fPhone', 'fParentPhone', 'fEnrolledOn', 'fMemo'].forEach(id => {
      document.getElementById(id).value = '';
    });
    document.getElementById('fStatus').value = 'ENROLLED';
  }

  function startEdit(s) {
    editingId = s.studentId;
    document.getElementById('fName').value = s.name || '';
    document.getElementById('fStatus').value = s.status || 'ENROLLED';
    document.getElementById('fSchool').value = s.school || '';
    document.getElementById('fGrade').value = StudentGrade.value(s.school, s.grade) || '';
    document.getElementById('fPhone').value = s.phone || '';
    document.getElementById('fParentPhone').value = s.parentPhone || '';
    document.getElementById('fEnrolledOn').value = s.enrolledOn || '';
    document.getElementById('fMemo').value = s.memo || '';
    document.getElementById('btnSave').textContent = '수정 완료';
    document.getElementById('studentForm').style.display = 'block';
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  async function showDetail(id) {
    document.getElementById('listView').style.display = 'none';
    document.getElementById('detailView').style.display = 'block';
    const res = await fetchAuth('/api/admin/easy/students/' + encodeURIComponent(id) + '/ledger');
    if (!res.ok) {
      alert('학생 정보를 불러오지 못했습니다.');
      location.href = '/easy/students';
      return;
    }
    const d = await res.json();
    const s = d.student;
    document.getElementById('detailName').textContent = s.name;
    const info = [];
    if (s.school) info.push(s.school + (s.grade ? ' ' + StudentGrade.label(s.school, s.grade) : ''));
    info.push(STATUS_LABEL[s.status] || s.status);
    if (s.phone) info.push(s.phone);
    if (s.parentPhone) info.push('학부모 ' + s.parentPhone);
    if (d.businesses && d.businesses.length) info.push('소속: ' + d.businesses.join(', '));
    document.getElementById('detailInfo').textContent = info.join(' · ');
    renderDetailStats(s);
    renderDetailPayments(d.payments || []);
    if (s.status === 'WITHDRAWN') await showSplitOptions(s);
  }

  async function showSplitOptions(source) {
    const businesses = await Easy.loadBusinesses();
    const academy = businesses.find(b => b.code === 'ACADEMY');
    if (!academy) return;
    const response = await fetchAuth('/api/admin/easy/attendance/student-overview?businessId=' + academy.businessId);
    if (!response.ok) return;
    const students = await response.json();
    const pairs = document.getElementById('splitPairs');
    const result = document.getElementById('splitResult');
    for (const first of students.filter(s => s.name && source.name.startsWith(s.name))) {
      for (const second of students.filter(s => s.name && s.studentId !== first.studentId && first.name + s.name === source.name)) {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'btn-secondary';
        const label = s => s.name + ' (#' + s.studentId + ')';
        button.textContent = label(first) + ' · ' + label(second) + ' 등원 분리';
        button.onclick = async () => {
          for (const b of pairs.children) b.disabled = true;
          try {
            const url = '/api/admin/easy/attendance/students/' + source.studentId + '/split-check-ins?businessId=' + academy.businessId;
            const response = await fetchAuth(url, {method:'POST', headers:{'Content-Type':'application/json'},
              body:JSON.stringify({firstId:first.studentId, secondId:second.studentId})});
            const report = await response.json();
            if (!response.ok) throw new Error(report.message || '저장 실패');
            result.textContent = report.dates.length ? '합산 등원 ' + report.dates.length + '건 정리 · ' + first.name + ' ' + report.firstAdded
              + '건 추가 · ' + second.name + ' ' + report.secondAdded + '건 추가. 날짜 ' + report.dates.join(', ') : '옮길 합산 등원 기록이 없습니다.';
          } catch (error) {
            result.textContent = error.message;
            for (const b of pairs.children) b.disabled = false;
          }
        };
        pairs.appendChild(button);
      }
    }
    document.getElementById('splitCheckIns').hidden = !pairs.childElementCount;
  }

  function statCards(grid, cards) {
    grid.innerHTML = '';
    cards.forEach(c => {
      const div = document.createElement('div');
      div.className = 'stat-card';
      const l = document.createElement('div');
      l.className = 'l';
      l.textContent = c.l;
      const n = document.createElement('div');
      n.className = 'n ' + c.c;
      n.textContent = c.n;
      div.appendChild(l);
      div.appendChild(n);
      grid.appendChild(div);
    });
  }

  function renderDetailStats(s) {
    const grid = document.getElementById('detailStats');
    statCards(grid, [
      { l: '청구액', n: Easy.fmtWon(s.billedTotal), c: '' },
      { l: '납부액', n: Easy.fmtWon(s.paidTotal), c: 'plus' },
      { l: '미수금', n: Easy.fmtWon(s.balance), c: s.balance > 0 ? 'warn' : '' }
    ]);
  }

  function paymentItem(p) {
    const li = document.createElement('li');
    li.className = 'item';
    const top = document.createElement('div');
    top.className = 'row';
    const t = document.createElement('span');
    t.className = 't';
    t.textContent = Easy.fmtMonth(p.targetMonth) + ' · ' + (p.businessName || '');
    const amt = document.createElement('span');
    amt.className = 'amt';
    amt.textContent = Easy.fmtWon(p.paidAmount) + ' / ' + Easy.fmtWon(p.billedAmount);
    top.appendChild(t);
    top.appendChild(amt);
    const sub = document.createElement('div');
    sub.className = 'row';
    const meta = document.createElement('span');
    meta.className = 's';
    meta.textContent = (p.paidOn ? p.paidOn + ' 납부' : '미납부') + (p.payMethod ? ' · ' + p.payMethod : '');
    const badge = document.createElement('span');
    badge.className = 'badge ' + Easy.statusClass(p.status);
    badge.textContent = Easy.statusLabel(p.status);
    sub.appendChild(meta);
    sub.appendChild(badge);
    li.appendChild(top);
    li.appendChild(sub);
    return li;
  }

  function renderDetailPayments(payments) {
    const now = new Date();
    const thisMonth = now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0');
    const current = payments.filter(p => p.targetMonth === thisMonth);
    const past = payments.filter(p => p.targetMonth !== thisMonth);
    const ul = document.getElementById('detailPayments');
    ul.innerHTML = '';
    if (!payments.length) {
      ul.innerHTML = '<li class="empty">수납 내역이 없습니다.</li>';
      return;
    }
    if (current.length) {
      const head = document.createElement('li');
      head.className = 's';
      head.style.padding = '8px 0 4px';
      head.textContent = '이번 달 (' + Easy.fmtMonth(thisMonth) + ')';
      ul.appendChild(head);
      let billed = 0;
      let paid = 0;
      current.forEach(p => {
        billed += Number(p.billedAmount || 0);
        paid += Number(p.paidAmount || 0);
        ul.appendChild(paymentItem(p));
      });
      const sum = document.createElement('li');
      sum.className = 'item';
      const row = document.createElement('div');
      row.className = 'row';
      const t = document.createElement('span');
      t.className = 't';
      t.textContent = '이번 달 합계';
      const amt = document.createElement('span');
      amt.className = 'amt' + (billed - paid > 0 ? ' out' : '');
      amt.textContent = Easy.fmtWon(paid) + ' / ' + Easy.fmtWon(billed);
      row.appendChild(t);
      row.appendChild(amt);
      sum.appendChild(row);
      ul.appendChild(sum);
    }
    if (past.length) {
      const head = document.createElement('li');
      head.className = 's';
      head.style.padding = '8px 0 4px';
      head.textContent = '과거 내역';
      ul.appendChild(head);
      past.forEach(p => ul.appendChild(paymentItem(p)));
    }
  }

  document.addEventListener('DOMContentLoaded', () => {
    init().catch(err => console.error(err));
  });
})();
