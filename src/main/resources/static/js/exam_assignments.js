'use strict';

document.querySelectorAll('form[data-score]').forEach(form => {
  const status = form.querySelector('output');
  const history = form.parentElement.querySelector('ul');
  const submit = form.querySelector('button');
  form.parentElement.addEventListener('toggle', async () => {
    if (!form.parentElement.open) return;
    try {
      const response = await fetch(form.dataset.history, { cache: 'no-store' });
      if (!response.ok) throw new Error();
      const changes = await response.json();
      const entries = changes.map(change => {
        const entry = document.createElement('li');
        entry.textContent = change.changedAt.replace('T', ' ').slice(0, 16) + ' · 담당자 #' + change.changedBy
          + ' · ' + change.previousScore + ' → ' + change.newScore + '점 · ' + change.reason;
        return entry;
      });
      history.replaceChildren(...entries);
      if (!entries.length) {
        const entry = document.createElement('li');
        entry.textContent = '점수 변경 이력이 없습니다.';
        history.append(entry);
      }
    } catch (error) {
      status.textContent = '점수 변경 이력을 불러오지 못했습니다.';
    }
  });

  form.addEventListener('submit', async event => {
    event.preventDefault();
    const values = new FormData(form);
    submit.disabled = true;
    try {
      const response = await fetch(form.dataset.score, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ score: Number(values.get('score')), reason: values.get('reason') })
      });
      if (!response.ok) {
        const failure = await response.json().catch(() => ({}));
        throw new Error(failure.message || '점수 변경을 저장하지 못했습니다.');
      }
      location.reload();
    } catch (error) {
      submit.disabled = false;
      status.textContent = error.message;
    }
  });
});

document.querySelectorAll('button[data-code]').forEach(button => {
  button.addEventListener('click', async () => {
    const status = button.parentElement.querySelector('output');
    button.disabled = true;
    status.replaceChildren();
    try {
      const response = await fetch(button.dataset.code, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}'
      });
      if (!response.ok) throw new Error();
      const { code, appUrl } = await response.json();
      const link = document.createElement('a');
      link.href = appUrl;
      link.textContent = '학생 앱 접속 링크';
      status.append(code + ' · ', link);
    } catch (error) {
      status.textContent = '접속 코드를 발급하지 못했습니다. 재원 상태를 확인해 주세요.';
      button.disabled = false;
    }
  });
});

const find = (id) => document.getElementById(id);
// 시험 종류 이름(서버 StudentExamAdminService.KIND_LABELS와 같음). 내신 밖의 종류는 TestPrep 세트로 배정한다.
const KIND_LABELS = { NAESIN: '디지털 모의고사(내신)', TOEIC: 'TOEIC', PRACTICE: 'iBT', VOCAB: '어휘', SAT: 'SAT' };
const isSet = (kind) => !!kind && kind !== 'NAESIN';
const api = '/api/tutor/easy/exam-assignments';
const node = (tag, text) => {
  const el = document.createElement(tag);
  if (text != null) el.textContent = text;
  return el;
};
const actionButton = (text, handler) => {
  const button = node('button', text);
  button.type = 'button';
  button.addEventListener('click', handler);
  return button;
};

async function request(path, params, method, payload) {
  const url = api + path + '?' + new URLSearchParams(params);
  const response = await fetch(url, payload == null ? { cache: 'no-store' } : {
    method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload)
  });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    const error = new Error(data.message || data.detail || '이 작업을 처리할 수 없습니다.');
    error.status = response.status;
    throw error;
  }
  return response.status === 204 ? null : response.json();
}

const openAssignment = find('exam-new');
if (openAssignment) {
  const modal = find('exam-assign');
  const form = find('exam-assign-form');
  const exam = form.elements.examCode;
  const filter = find('exam-filter');
  const selected = new Set();
  const message = find('exam-assign-message');
  const params = { businessId: openAssignment.dataset.business };
  let options;
  let mode = 'group';
  let revision;
  let previewSequence = 0;
  let pendingAssignment;
  let saving = false;

  async function version() {
    const sequence = ++previewSequence;
    revision = null;
    find('exam-assign-submit').disabled = true;
    const label = find('exam-version');
    label.textContent = exam.value ? '버전을 확인하고 있습니다.' : '';
    if (!exam.value) return;
    try {
      const data = await request('/preview', params, 'POST', { examCode: exam.value });
      if (sequence !== previewSequence) return;
      revision = data;
      const set = isSet(data.kind);
      form.elements.opensAt.disabled = set;
      form.elements.closesAt.disabled = set;
      label.textContent = set
        ? (KIND_LABELS[data.kind] || data.kind) + ' 세트 · ' + data.questionCount + '문항 · 기간 없이 학생 앱·학생 코디 목록에 바로 보입니다.'
        : 'v' + data.versionNo + ' · ' + data.questionCount + '문항 · ' + data.versionHash.slice(0, 8);
      find('exam-assign-submit').disabled = false;
    } catch (error) {
      if (sequence === previewSequence) label.textContent = error.message;
    }
  }

  function targets() {
    if (mode === 'class') return options.students.filter(s => s.classIds.includes(Number(filter.value)));
    return mode === 'grade' && filter.value ? options.students.filter(s => s.grade === Number(filter.value)) : options.students;
  }

  function renderStudents() {
    const left = find('exam-targets');
    const right = find('exam-selected');
    const shown = targets();
    const picked = mode === 'class' ? shown : options.students.filter(s => selected.has(s.studentId));
    find('exam-selected-title').textContent = '선택한 학생 ' + picked.length + '명';
    left.replaceChildren();
    right.replaceChildren();
    if (mode !== 'class') {
      shown.filter(s => !selected.has(s.studentId)).forEach(student => {
        const row = node('li');
        row.append(actionButton('＋ ' + student.name, () => {
          selected.add(student.studentId);
          renderStudents();
        }));
        left.append(row);
      });
    } else {
      left.append(node('li', '선택한 반의 재원생 전체'));
    }
    picked.forEach(student => {
      const item = node('li');
      item.append(mode === 'class' ? document.createTextNode(student.name) : actionButton('− ' + student.name, () => {
        selected.delete(student.studentId);
        renderStudents();
      }));
      right.append(item);
    });
  }

  function targetMode(next) {
    mode = next;
    form.querySelectorAll('[data-mode]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.mode === mode)));
    const placeholder = mode === 'class' ? '반 선택' : mode === 'grade' ? '학년 선택' : '최근 학생 묶음';
    find('exam-filter-label').firstChild.textContent = placeholder + ' ';
    find('exam-group-label').hidden = mode === 'class';
    filter.replaceChildren(new Option(placeholder, ''));
    if (mode === 'class') options.classes.forEach(row => filter.add(new Option(row.name, row.classId)));
    else if (mode === 'grade') [...new Set(options.students.map(s => s.grade).filter(x => x != null))]
      .sort((a,b) => a-b).forEach(k => filter.add(new Option(k + '학년', k)));
    else options.groups.forEach((group, i) => filter.add(new Option(group.name, i)));
    renderStudents();
  }

  filter.addEventListener('change', () => {
    if (mode === 'group' && filter.value) {
      const group = options.groups[Number(filter.value)];
      selected.clear();
      group.studentIds.forEach(studentId => selected.add(studentId));
      form.elements.groupName.value = group.name;
    }
    renderStudents();
  });
  form.querySelectorAll('[data-mode]').forEach(button => button.addEventListener('click', () => targetMode(button.dataset.mode)));
  exam.addEventListener('change', version);
  find('exam-assign-close').addEventListener('click', () => modal.close());
  openAssignment.addEventListener('click', async () => {
    openAssignment.disabled = true;
    try {
      options = await request('/options', params);
      const groups = new Map();
      options.exams.forEach(row => {
        const kind = row.kind || 'NAESIN';
        if (!groups.has(kind)) {
          const group = document.createElement('optgroup');
          group.label = KIND_LABELS[kind] || kind;
          groups.set(kind, group);
        }
        groups.get(kind).append(new Option(row.title + ' · ' + row.examCode, row.examCode));
      });
      exam.replaceChildren(new Option('시험 선택', ''), ...groups.values());
      selected.clear();
      message.textContent = '';
      targetMode('group');
      modal.showModal();
      version();
    } catch (error) {
      openAssignment.insertAdjacentText('afterend', ' ' + error.message);
    } finally {
      openAssignment.disabled = false;
    }
  });

  const kst = (epoch) => new Date(epoch + 9 * 3600_000).toISOString().slice(0, 19);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    if (!revision || saving) return;
    const start = form.elements.opensAt.value || null;
    const close = form.elements.closesAt.value || null;
    const target = mode === 'class' ? { classId: Number(filter.value) }
      : { studentIds: [...selected], groupName: form.elements.groupName.value };
    if (mode === 'class' ? !target.classId : selected.size === 0 || !target.groupName.trim()) {
      message.textContent = '배정할 학생과 배정 이름 또는 반을 선택해 주세요.';
      return;
    }
    if (isSet(revision.kind)) {
      saving = true;
      find('exam-assign-submit').disabled = true;
      try {
        const done = await request('/sets', params, 'POST', { ...target, examCode: exam.value });
        message.textContent = done.examTitle + ' — ' + done.targets + '명에게 배정했습니다(새로 ' + done.added
          + '명). 학생 앱·학생 코디 목록에 보이고, 제출하면 응시 기록에 들어옵니다.';
      } catch (error) {
        message.textContent = error.message;
      } finally {
        saving = false;
        find('exam-assign-submit').disabled = false;
      }
      return;
    }
    const details = { ...target, examCode: exam.value, opensAt: start, closesAt: close, versionHash: revision.versionHash };
    const key = JSON.stringify(details);
    if (pendingAssignment?.key !== key) {
      pendingAssignment = {
        key,
        payload: { ...details, opensAt: start || kst(Date.now()), requestId: crypto.randomUUID() }
      };
    }
    const button = find('exam-assign-submit');
    saving = true;
    button.disabled = true;
    try {
      const assignment = await request('', params, 'POST', pendingAssignment.payload);
      location.href = '/dashboard/exam-assignments?' + new URLSearchParams({ ...params, assignmentId: assignment.assignmentId });
    } catch (error) {
      if (error.status === 409) await version();
      message.textContent = error.message;
      button.disabled = !revision;
      saving = false;
    }
  });
}

const report = document.querySelector('[data-report-id]');
if (report) {
  const base = '/' + report.dataset.reportId;
  const params = { businessId: report.dataset.reportBusiness };

  report.querySelectorAll('[data-roster]').forEach(button => button.addEventListener('click', async () => {
    const started = button.dataset.state === 'IN_PROGRESS';
    const hide = button.dataset.state === 'GRADED' || button.dataset.state === 'SUBMITTED';
    if (!window.confirm(started ? '응시 기록이 남습니다. 이 학생을 배정에서 뺄까요?'
      : hide ? '제출 기록을 보존하고 목록에서 숨길까요?' : '이 학생을 배정에서 뺄까요?')) return;
    try {
      await request(base + '/students/' + button.dataset.roster + '/visibility', params, 'PUT',
        { acknowledgeStarted: started, hide });
      location.reload();
    } catch (error) {
      window.alert(error.message);
    }
  }));

  async function mark(attemptId, values, panel) {
    const reason = window.prompt('채점 변경 이유');
    if (!reason?.trim()) return;
    try {
      await request(base + '/attempts/' + attemptId + '/marks', params, 'PUT', { ...values, reason });
      await grid(panel);
    } catch (error) {
      window.alert(error.message);
    }
  }

  async function grid(panel) {
    const view = panel.querySelector('[data-grid]');
    view.textContent = '채점표를 불러오는 중입니다.';
    const attemptId = panel.dataset.attempt;
    try {
      const data = await request(base + '/marks', attemptId ? { ...params, attemptId } : params);
      if (!data.columns.length) {
        view.textContent = '아직 제출한 학생이 없습니다.';
        return;
      }
      const table = node('table');
      table.setAttribute('aria-label', attemptId ? '학생별 문항 채점' : '그룹 문항별 채점');
      const header = table.createTHead().insertRow();
      header.append(node('th', attemptId ? '문항' : '문항 · 오답률'));
      data.columns.forEach(column => {
        const title = node('th', column.name + (column.score == null ? '' : ' · ' + column.score + '점'));
        [['전체 정답', 'ALL_CORRECT'], ['전체 오답', 'ALL_WRONG'], ['취소', 'RESET']].forEach(([label, bulk]) =>
          title.append(actionButton(label, () => mark(column.attemptId, { bulk }, panel))));
        header.append(title);
      });
      const body = table.createTBody();
      data.columns[0].cells.forEach((question, i) => {
        const row = body.insertRow();
        const graded = data.columns.filter(c => c.status === 'GRADED' && c.cells[i].points != null);
        const rate = graded.length ? Math.round(100 * graded.filter(c => c.cells[i].points < question.maxPoints).length / graded.length) : null;
        const label = node('th', question.number + '번' + (attemptId || rate == null ? '' : ' · ' + rate + '%'));
        if (!attemptId && rate >= 50) label.className = 'exam-rate';
        row.append(label);
        data.columns.forEach(column => {
          const cell = column.cells[i];
          const td = row.insertCell();
          if (cell.objective) {
            const correct = cell.points === cell.maxPoints && cell.points > 0;
            const button = actionButton(correct ? 'O' : 'X', () =>
              mark(column.attemptId, { questionId: cell.questionId, points: correct ? 0 : cell.maxPoints }, panel));
            button.setAttribute('aria-label', column.name + ' ' + question.number + '번 ' + (correct ? '정답' : '오답'));
            td.append(button);
          } else {
            td.textContent = cell.points == null ? '채점 전' : cell.points + '점';
            td.append(actionButton('점수 확정', () => {
              const value = window.prompt('점수(0~' + cell.maxPoints + ')', String(cell.points ?? ''));
              if (value?.trim() && /^\d+$/.test(value)) mark(column.attemptId, {
                questionId: cell.questionId, points: Number(value)
              }, panel);
            }));
          }
        });
      });
      view.replaceChildren(table);
    } catch (error) {
      view.textContent = error.message;
    }
  }

  report.querySelectorAll('#exam-grid-panel, details[data-attempt]').forEach(panel => {
    panel.addEventListener('toggle', () => { if (panel.open) grid(panel); });
  });
}
