/* 「코디와 연습」 보내기(/dashboard/practice): 원장·강사가 문제를 보고, 어느 학생의 앱에 보낼지 정한다. */
(function () {
  'use strict';
  const API = '/api/tutor/easy/practice';
  const PS = {
    /** 처음 체크와 지금 체크를 견주어 보낼 학생과 거둘 학생을 나눈다. */
    changes(before, now) {
      return { add: now.filter(id => !before.includes(id)), remove: before.filter(id => !now.includes(id)) };
    },
    saveText(c) {
      const parts = [];
      if (c.add.length) parts.push(c.add.length + '명에게 보내기');
      if (c.remove.length) parts.push(c.remove.length + '명 거두기');
      return parts.join(' · ') || '보내기';
    },
    inClass(students, classId) {
      return classId ? students.filter(s => s.classIds.includes(Number(classId))) : students;
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = PS; return; }

  const $ = id => document.getElementById(id);
  let data = null;
  let unit = null;
  let checked = [];

  function make(tag, text, props) {
    const el = Object.assign(document.createElement(tag), props || {});
    if (text != null) el.textContent = text;
    return el;
  }

  /** 수식은 $...$, 핵심어는 [[...]]. */
  function put(el, text) {
    let into = el;
    String(text).split(/(\$[^$]+\$|\[\[|\]\]|\n)/).filter(Boolean).forEach(s => {
      if (s === '[[') into = el.appendChild(document.createElement('strong'));
      else if (s === ']]') into = el;
      else if (s === '\n') into.append(document.createElement('br'));
      else if (/^\$.+\$$/.test(s)) window.katex.render(s.slice(1, -1), into.appendChild(document.createElement('span')), { throwOnError: false });
      else into.append(s);
    });
    return el;
  }

  async function call(path, body) {
    const res = await fetch(API + path + '?businessId=' + encodeURIComponent($('psBusiness').value), { cache: 'no-store', method: body ? 'PUT' : 'GET',
      headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined });
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch (e) { /* 글로 온 안내 */ }
    if (!res.ok) throw new Error((json && json.message) || (res.status < 500 && !json && text) || '잠시 뒤에 다시 해 주세요.');
    return json;
  }

  async function run(work) {
    $('psStatus').textContent = '';
    try { await work(); } catch (e) { $('psStatus').textContent = e.message; }
  }

  function showUnits() {
    $('psUnits').replaceChildren(...data.units.map(u => {
      const b = make('button', u.unit, { type: 'button' });
      b.setAttribute('aria-pressed', String(!!unit && u.unit === unit.unit));
      b.append(make('small', u.questions + '문제' + (u.studentIds.length ? ' · ' + u.studentIds.length + '명 받음' : '')));
      b.addEventListener('click', () => pick(u));
      return b;
    }));
  }

  function pick(u) {
    unit = u;
    checked = u.studentIds.slice();
    showUnits();
    $('psRound').replaceChildren(...u.topics.map(t => new Option(t.title, t.id)));
    $('psPreview').hidden = false;
    $('psTargets').hidden = false;
    $('psItems').replaceChildren();
    if ($('psPreview').open) run(preview);
    showStudents();
  }

  async function preview() {
    const id = $('psRound').value;
    const items = await call('/topics/' + encodeURIComponent(id));
    if (id !== $('psRound').value) return; // 그사이 다른 단원을 골랐다
    $('psItems').replaceChildren(...items.map((q, i) => {
      const div = make('div', null, { className: 'ps-item' });
      div.append(make('span', (i + 1) + '번 · ' + q.level, { className: 'ps-level' }), put(make('div', null, { className: 'ps-ask' }), q.ask));
      if (q.figure) div.append(make('div', null, { className: 'ps-figure', innerHTML: q.figure })); // 서버가 허용한 태그만 남긴 그림·표
      (q.view || []).forEach((v, n) => div.append(put(make('p'), 'ㄱㄴㄷㄹㅁ'.charAt(n) + '. ' + v)));
      if (q.choices) {
        const ol = make('ol');
        q.choices.forEach((c, n) => {
          const li = make('li', null, { className: n + 1 === q.answer ? 'is-right' : '' });
          if (q.math) put(li, c); else li.append(c);
          if (n + 1 === q.answer) li.append(' (정답)');
          ol.append(li);
        });
        div.append(ol);
      } else div.append(make('p', '정답 ' + q.answer));
      const why = make('details');
      why.append(make('summary', '풀이'), put(make('div'), q.solution));
      div.append(why);
      return div;
    }));
  }

  function showStudents() {
    const rows = PS.inClass(data.students, $('psClass').value);
    $('psStudents').replaceChildren(...rows.map(s => {
      const box = make('input', null, { type: 'checkbox', checked: checked.includes(s.studentId) });
      box.addEventListener('change', () => { checked = box.checked ? checked.concat(s.studentId) : checked.filter(id => id !== s.studentId); showSave(); });
      const label = make('label');
      label.append(box, s.name + (s.grade ? ' · ' + StudentGrade.label(s.school, s.grade) : ''));
      const li = make('li');
      li.append(label);
      return li;
    }));
    if (!rows.length) $('psStudents').append(make('li', '학생이 없습니다.'));
    showSave();
  }

  function showSave() {
    const c = PS.changes(unit.studentIds, checked);
    $('psSave').textContent = PS.saveText(c);
    $('psSave').disabled = !c.add.length && !c.remove.length;
  }

  async function save() {
    const c = PS.changes(unit.studentIds, checked);
    const done = PS.saveText(c).replace(/보내기/, '보냄').replace(/거두기/, '거둠');
    $('psSave').disabled = true;
    try {
      data.units = await call('', { unit: unit.unit, add: c.add, remove: c.remove });
      pick(data.units.find(u => u.unit === unit.unit));
      $('psStatus').textContent = done;
    } finally { showSave(); }
  }

  async function load() {
    if (!$('psBusiness').value) return;
    data = await call('');
    unit = null;
    $('psPreview').hidden = true;
    $('psTargets').hidden = true;
    $('psClass').replaceChildren(new Option('모든 학생', ''), ...data.classes.map(c => new Option(c.name, c.classId)));
    showUnits();
  }

  $('psBusiness').addEventListener('change', () => run(load));
  $('psRound').addEventListener('change', () => run(preview));
  $('psPreview').addEventListener('toggle', () => { if ($('psPreview').open) run(preview); });
  $('psClass').addEventListener('change', showStudents);
  $('psAll').addEventListener('click', () => { checked = Array.from(new Set(checked.concat(PS.inClass(data.students, $('psClass').value).map(s => s.studentId)))); showStudents(); });
  $('psSave').addEventListener('click', () => run(save));
  run(load);
})();
