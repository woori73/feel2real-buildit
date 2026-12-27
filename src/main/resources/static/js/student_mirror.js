/**
 * 학생 앱 「내 거울」(원장 결정 2026-12-27): 내가 정한 목표까지 얼마나 남았는지, 점수 흐름, 다시 틀리는 유형, 공부 습관.
 * 숫자는 서버(StudentMirror)가 계산하고, 다시 볼 날은 FSRS(ts-fsrs, MIT)로 여기서 정한다. 그래프는 Chart.js(MIT). AI를 부르지 않는다.
 */
(function (root) {
  const X = {
    /** 유형 하나를 FSRS 카드 하나로 본다. days는 본 날과 그날 다 맞았는지. 다시 볼 날(YYYY-MM-DD)을 준다. */
    dueOn(days, F) {
      const scheduler = F.fsrs({ enable_short_term: false, enable_fuzz: false });
      let card = F.createEmptyCard(new Date(days[0].on + 'T00:00:00Z'));
      days.forEach(d => { card = scheduler.next(card, new Date(d.on + 'T00:00:00Z'), d.ok ? F.Rating.Good : F.Rating.Again).card; });
      return card.due.toISOString().slice(0, 10);
    },
    /** 오늘까지 다시 볼 날이 된 유형. */
    dueNow(repeats, today, F) {
      return (repeats || []).filter(r => X.dueOn(r.days, F) <= today);
    },
    today(now) {
      return new Date((now || new Date()).getTime() + 9 * 3600000).toISOString().slice(0, 10);
    },
    examName(g) { return g.examTitle || (g.kind === 'MOCK' ? '모의고사' : '내신'); },
    whenText(g) {
      return X.examName(g) + (g.daysLeft === null || g.daysLeft === undefined ? '' : g.daysLeft === 0 ? ' · 오늘' : ' · D-' + g.daysLeft);
    },
    targetText(g) { return g.targetGrade ? g.targetGrade + '등급(' + g.targetScore + '점)' : g.targetScore + '점'; },
    gapText(g) {
      if (g.recent === null || g.recent === undefined) return '시험을 풀면 여기서 얼마나 남았는지 보여 줄게.';
      const gap = g.targetScore - g.recent;
      return (g.basis > 1 ? '최근 ' + g.basis + '번 평균 ' : '최근 ') + g.recent + '점' + (g.recentGrade ? '(예상 ' + g.recentGrade + '등급)' : '')
        + (gap > 0 ? ' · ' + gap + '점 남음' : ' · 목표를 넘었어');
    },
    dueText(due) {
      return due.length === 1 ? '「' + due[0].tag + '」 다시 볼 날이야' : '다시 볼 유형 ' + due.length + '개';
    },
    HABIT: { GOOD: '잘 지키는 중', LOOK: '살펴볼 만함', CHANGE: '이번 주 하나만 바꿔 보기', NONE: '기록 모으는 중' },
    /** 비슷한 문제를 만들 때 넘기는 앞 이야기. 시험 문제 원문 대신 유형 이름만 보낸다. */
    practiceTurns(r, gradeName) {
      return [{ q: '내가 시험에서 자주 틀리는 유형: ' + r.subject + ' 「' + r.tag + '」' + (gradeName ? ' (' + gradeName + ')' : ''),
        a: '이 유형의 핵심을 먼저 확인하고, ' + (gradeName || '학생') + ' 수준에 맞는 「' + r.tag + '」 문제로 연습하자.' }];
    },
    /** 그래프에 넣을 점. 추정 점은 마지막 실제 점과 점선으로 잇는다. */
    series(points, goal) {
      const labels = points.map(p => p.on.slice(5).replace('-', '/')), scores = points.map(p => p.score);
      const guess = goal && goal.forecast !== null && goal.forecast !== undefined && goal.examDate;
      if (guess) labels.push(goal.examDate.slice(5).replace('-', '/'));
      return { labels, scores: guess ? scores.concat(null) : scores,
        guess: guess ? scores.map((s, i) => (i === scores.length - 1 ? s : null)).concat(goal.forecast) : null,
        target: goal ? labels.map(() => goal.targetScore) : null };
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = X; return; }

  const $ = id => document.getElementById(id);
  const API = '/api/naesintest/app/codi/mirror';
  let data = null, due = [], chart = null, subject = null, opts = {};
  root.StudentMirror = X;

  const loads = {};
  function script(src) {
    if (!loads[src]) {
      loads[src] = new Promise((ok, no) => {
        const s = document.createElement('script');
        s.src = src; s.onload = ok; s.onerror = () => { delete loads[src]; no(new Error('불러오지 못했어. 다시 눌러 줘.')); };
        document.head.appendChild(s);
      });
    }
    return loads[src];
  }

  function el(tag, cls, text) {
    const n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text !== undefined) n.textContent = text;
    return n;
  }

  async function call(path, method, body) {
    let res;
    try {
      res = await fetch(API + path, { method: method || 'GET', credentials: 'same-origin',
        headers: body ? { 'Content-Type': 'application/json' } : {}, body: body ? JSON.stringify(body) : undefined });
    } catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 줘.'); }
    const json = await res.json().catch(() => null);
    if (!res.ok) throw new Error(json && json.message || '지금은 할 수 없어. 잠시 뒤 다시 눌러 줘.');
    return json;
  }

  /** o: {price(비슷한 문제 값, 없으면 0), gradeName, practice(turns), onDue(유형들)} */
  X.load = async function (o) {
    opts = o || opts;
    await take(await call(''));
  };

  async function take(fresh) {
    data = fresh;
    due = [];
    if (data.repeats.length) {
      try { await script('/vendor/ts-fsrs-6.0.1/fsrs.umd.js'); due = X.dueNow(data.repeats, X.today(), root.FSRS); } catch (e) { /* 다시 볼 날만 빠진다 */ }
    }
    if (opts.onDue) opts.onDue(due);
    card();
    if ($('scHome').dataset.on === 'mirror') X.open();
  }

  /** 공부 탭 맨 위 카드. */
  function card() {
    const box = $('scMirrorCard');
    const goal = data.goals[0];
    box.replaceChildren();
    if (goal) {
      box.append(el('p', 'na-muted', goal.subject + ' · ' + X.whenText(goal)), el('p', 'sc-mirror-goal', '목표 ' + X.targetText(goal)), meter(goal), el('p', 'sc-mirror-gap', X.gapText(goal)));
    } else {
      box.append(el('p', 'sc-now-main', '이번 시험, 몇 점을 목표로 할까?'));
    }
    if (due.length) box.append(el('p', 'sc-mirror-due', '오늘 ' + X.dueText(due)));
    const acts = el('div', 'sc-now-acts');
    const go = el('button', 'na-btn', goal ? '내 거울 보기' : '목표 정하기');
    go.type = 'button';
    go.addEventListener('click', () => { opts.show(); if (!goal) form(); });
    acts.append(go);
    if (!goal && (data.subjects.length || data.repeats.length)) {
      const see = el('button', 'na-btn is-line', '내 거울 보기');
      see.type = 'button';
      see.addEventListener('click', () => opts.show());
      acts.append(see);
    }
    box.append(acts);
    $('scMirror').hidden = false;
  }

  function meter(goal) {
    const bar = el('div', 'sc-mirror-meter');
    const fill = el('span');
    fill.style.width = Math.min(100, goal.recent || 0) + '%';
    const mark = el('i');
    mark.style.left = goal.targetScore + '%';
    bar.append(fill, mark);
    bar.setAttribute('aria-hidden', 'true');
    return bar;
  }

  X.open = function () {
    if (!data) return;
    goals();
    const names = data.subjects.map(s => s.subject);
    if (!names.includes(subject)) subject = data.goals.map(g => g.subject).find(s => names.includes(s)) || names[0] || null;
    $('scMirrorScores').hidden = !names.length;
    $('scMirrorSubjects').replaceChildren(...(names.length > 1 ? names : []).map(n => {
      const b = el('button', 'sc-chip', n);
      b.type = 'button';
      b.setAttribute('aria-pressed', String(n === subject));
      b.addEventListener('click', () => { subject = n; X.open(); });
      return b;
    }));
    if (subject) draw();
    repeats();
    $('scMirrorHabits').replaceChildren(...data.habits.map(h => {
      const li = el('li');
      const head = el('div', 'sc-row');
      head.append(el('b', '', h.name), el('span', 'sc-mirror-state is-' + h.state.toLowerCase(), X.HABIT[h.state]));
      li.append(head, el('p', 'na-muted', h.line));
      return li;
    }));
  };

  function goals() {
    $('scMirrorGoals').replaceChildren(...data.goals.map(g => {
      const li = el('li');
      const head = el('div', 'sc-row');
      head.append(el('b', '', g.subject + ' 목표 ' + X.targetText(g)), el('span', 'na-muted', X.whenText(g)));
      li.append(head, meter(g), el('p', '', X.gapText(g)));
      if (g.forecast !== null && g.forecast !== undefined) li.append(el('p', 'na-muted', '지금 흐름대로면 시험날 약 ' + g.forecast + '점 (추정)'));
      const row = el('div', 'sc-now-acts');
      const edit = el('button', 'na-link', '고치기');
      edit.type = 'button';
      edit.addEventListener('click', () => form(g));
      const drop = el('button', 'na-link', '지우기');
      drop.type = 'button';
      drop.addEventListener('click', async () => {
        if (!window.confirm(g.subject + ' 목표를 지울까?')) return;
        try { await take(await call('/goals/' + g.goalId, 'DELETE')); } catch (e) { $('scMirrorState').textContent = e.message; }
      });
      row.append(edit, drop);
      li.append(row);
      return li;
    }));
    $('scMirrorNoGoal').hidden = data.goals.length > 0;
    $('scMirrorNew').textContent = data.goals.length ? '다른 목표 더하기' : '목표 정하기';
  }

  function form(g) {
    const f = $('scMirrorForm');
    f.hidden = false;
    f.elements.kind.value = g ? g.kind : 'NAESIN';
    f.elements.subject.value = g ? g.subject : (subject || '영어');
    f.elements.examTitle.value = g ? g.examTitle || '' : '';
    f.elements.examDate.value = g ? g.examDate || '' : '';
    f.elements.examDate.min = X.today();
    f.elements.targetScore.value = g ? g.targetScore : '';
    f.elements.targetGrade.value = g && g.targetGrade ? g.targetGrade : '';
    $('scMirrorState').textContent = '';
    byGrade();
    f.scrollIntoView({ block: 'center' });
  }

  /** 등급으로 정하는 칸은 점수만으로 등급이 정해지는 영어 모의고사에서만 보인다. */
  function byGrade() {
    const f = $('scMirrorForm').elements;
    const on = f.kind.value === 'MOCK' && f.subject.value === '영어';
    $('scMirrorGradeBox').hidden = !on;
    if (!on) f.targetGrade.value = '';
    $('scMirrorScoreBox').hidden = !!f.targetGrade.value;
    f.targetScore.required = !f.targetGrade.value;
  }

  async function save(ev) {
    ev.preventDefault();
    const f = ev.target.elements;
    try {
      const fresh = await call('/goals', 'PUT', { kind: f.kind.value, subject: f.subject.value, examTitle: f.examTitle.value || null,
        examDate: f.examDate.value || null, targetScore: f.targetGrade.value ? null : Number(f.targetScore.value), targetGrade: Number(f.targetGrade.value) || null });
      ev.target.hidden = true;
      subject = f.subject.value;
      $('scMirrorState').textContent = '';
      await take(fresh);
      window.scrollTo(0, 0);
    } catch (e) { $('scMirrorState').textContent = e.message; }
  }

  async function draw() {
    const points = data.subjects.find(s => s.subject === subject).points;
    const goal = data.goals.find(g => g.subject === subject);
    const s = X.series(points, goal);
    $('scMirrorChartText').textContent = subject + ' 최근 ' + points.length + '번' + (goal ? ' · 점선은 목표 ' + goal.targetScore + '점' : '') + (s.guess ? ' · 빈 점은 시험날 추정' : '');
    $('scMirrorTable').replaceChildren(...points.slice().reverse().map(p => {
      const li = el('li', 'sc-row');
      li.append(el('span', '', p.on.slice(5).replace('-', '/') + ' ' + p.title), el('b', '', p.score + '점'));
      return li;
    }));
    try { await script('/js/chart.umd.min.js'); } catch (e) { return; }
    const css = getComputedStyle(document.body), color = n => css.getPropertyValue(n).trim();
    const line = { borderColor: color('--na-accent'), backgroundColor: color('--na-accent'), borderWidth: 2, pointBorderColor: color('--na-surface'),
      pointBorderWidth: 2, pointRadius: 6, pointHoverRadius: 7, tension: 0 };
    const sets = [Object.assign({ label: '점수', data: s.scores }, line)];
    if (s.guess) sets.push(Object.assign({ label: '시험날 추정', data: s.guess }, line, { borderDash: [3, 4], spanGaps: true,
      pointRadius: s.guess.map((v, i) => (i === s.guess.length - 1 ? 6 : 0)), pointBackgroundColor: color('--na-surface'), pointBorderColor: color('--na-accent') }));
    if (s.target) sets.push({ label: '목표', data: s.target, borderColor: color('--na-sub'), borderWidth: 1.5, borderDash: [6, 4], pointRadius: 0, pointHoverRadius: 0 });
    if (chart) chart.destroy();
    const low = Math.min(...s.scores.filter(v => v !== null), goal ? goal.targetScore : 100, s.guess ? goal.forecast : 100);
    chart = new root.Chart($('scMirrorChart'), { type: 'line', data: { labels: s.labels, datasets: sets },
      options: { animation: false, maintainAspectRatio: false, interaction: { mode: 'index', intersect: false },
        plugins: { legend: { display: false }, tooltip: { displayColors: false, callbacks: { label: c => c.dataset.label + ' ' + c.parsed.y + '점' },
          filter: c => c.parsed.y !== null && !(c.datasetIndex === 1 && s.guess && c.dataIndex < s.guess.length - 1) } },
        scales: { y: { min: Math.max(0, Math.floor((low - 10) / 20) * 20), max: 100, ticks: { stepSize: 20, color: color('--na-sub') }, grid: { color: color('--na-line') }, border: { display: false } },
          x: { ticks: { color: color('--na-sub'), maxRotation: 0, autoSkipPadding: 12 }, grid: { display: false } } } } });
  }

  function repeats() {
    $('scMirrorNoRepeat').hidden = data.repeats.length > 0;
    $('scMirrorRepeats').replaceChildren(...data.repeats.map(r => {
      const li = el('li');
      const head = el('div', 'sc-row');
      head.append(el('b', '', r.tag), due.includes(r) ? el('span', 'sc-mirror-state is-look', '오늘 다시 보기') : el('span', 'na-muted', r.subject));
      li.append(head, el('p', 'na-muted', (r.level ? r.seen + '문항 중 ' : '') + r.wrong + '번 틀림' + (r.level ? ' · 익힘 ' + r.level : '')));
      if (opts.practice) {
        const b = el('button', 'na-btn is-line sc-small', '비슷한 문제 3개' + (opts.price ? ' · ' + opts.price + '포인트' : ''));
        b.type = 'button';
        b.addEventListener('click', () => opts.practice(X.practiceTurns(r, opts.gradeName)));
        li.append(b);
      }
      return li;
    }));
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('scMirrorForm').addEventListener('submit', save);
    $('scMirrorForm').addEventListener('change', byGrade);
    $('scMirrorNew').addEventListener('click', () => form());
    $('scMirrorCancel').addEventListener('click', () => { $('scMirrorForm').hidden = true; $('scMirrorState').textContent = ''; });
  });
})(typeof window === 'undefined' ? globalThis : window);
