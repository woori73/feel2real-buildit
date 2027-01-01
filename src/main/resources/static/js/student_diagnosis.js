/**
 * 학생 앱 「진학 진단」(원장 승인 2027-01-01): 모의고사 등급으로 수능 최저를 맞추는 전형을 세고, 한 등급 올리면 몇 개가 더 열리는지 보여 준다.
 * 계산은 모두 이 기기에서 한다. AI를 부르지 않고, 등급도 이 기기에만 저장한다(서버로 보내지 않음).
 */
(function (root) {
  const X = {
    NAMES: { k: '국어', m: '수학', e: '영어', s: '통합사회', c: '통합과학', h: '한국사' },
    SUBJECTS: ['k', 'm', 'e', 's', 'c', 'h'],
    /** 영어는 점수로 등급이 정해진다(절대평가). 그 등급이 되는 가장 낮은 점수. */
    ENGLISH: { 1: 90, 2: 80, 3: 70, 4: 60, 5: 50, 6: 40, 7: 30, 8: 20 },
    /** 기록에 다시 틀리는 유형이 없을 때 시작할 유형. */
    START: { k: '독서 추론', m: '지수함수와 로그함수', e: '빈칸 추론', s: '자료 해석', c: '자료 해석', h: '자료로 시대 찾기' },

    /** 기준 하나를 맞추는지. g는 과목별 등급 {k,m,e,s,c,h}. */
    meets(r, g) {
      if (r.hist && g.h > r.hist || r.eng && g.e > r.eng) return false;
      const grade = a => {
        const v = a === 't' ? Math.min(g.s, g.c) : g[a];
        return r.lift && r.lift[a] >= v ? 1 : v;
      };
      const walk = (left, picked) => {
        if (picked.length === r.n) {
          if ([...(r.must || '')].some(a => !picked.includes(a))) return false;
          if (r.one && ![...r.one].some(a => picked.includes(a))) return false;
          if (r.each) return picked.every(a => grade(a) <= r.each);
          const bonus = r.bonus && picked.some(a => a === 'k' || a === 'm') ? r.bonus : 0;
          return picked.reduce((t, a) => t + grade(a), 0) - bonus <= r.sum;
        }
        return left.some((a, i) => walk(left.slice(i + 1), picked.concat(a)));
      };
      return walk([...r.from], []);
    },

    /** 받침에 맞는 말: 국어와·수학과, 국어를·수학을. */
    join(word, open, closed) { return word + ((word.charCodeAt(word.length - 1) - 0xAC00) % 28 ? closed : open); },

    /** 기준을 사람이 읽는 말로. */
    ruleText(r) {
      const inside = (r.must ? [...r.must].map(a => X.NAMES[a]).join('·') + ' 포함 ' : '') + (r.from.includes('h') ? '한국사도 넣어 ' : '');
      const body = r.each ? r.n + '개 영역 각 ' + r.each + '등급' : r.n + '개 영역 합 ' + r.sum;
      return [inside + body + (r.from.includes('e') ? '' : '(영어 빼고)') + (r.one ? '(국어나 수학 포함)' : ''),
        r.eng && '영어 ' + r.eng, r.hist && '한국사 ' + r.hist].filter(Boolean).join(' · ');
    },

    /** 내 계열에 맞는 전형 목록. 계열마다 기준이 다르면 한 전형으로 묶는다. o: {field: 'A'|'H'|'S', women, essay} */
    tracks(rules, o) {
      const out = [];
      rules.schools.filter(s => o.women || !s.w).forEach(s => s.list.forEach(([type, name, field, rule, page, note]) => {
        if (!o.essay && type === '논술' || o.field !== 'A' && field !== 'A' && field !== o.field) return;
        const school = s.u + (s.c ? '(' + s.c + ')' : ''), key = school + '|' + type + '|' + name;
        let t = out.find(v => v.key === key);
        if (!t) out.push(t = { key, school, type, name, note, rules: [] });
        t.rules.push({ field, rule, page });
      }));
      return out;
    },
    isMet(track, g) { return track.rules.some(r => X.meets(r.rule, g)); },
    met(tracks, g) { return tracks.filter(t => X.isMet(t, g)); },
    up(g, ...subjects) { const n = Object.assign({}, g); subjects.forEach(s => { n[s] = Math.max(1, n[s] - 1); }); return n; },

    /** 과목마다 한 등급 올리면 늘어나는 전형 수. 많이 느는 순서, 같으면 영어 먼저(점수만 넘으면 등급이 오르므로). */
    gains(tracks, g) {
      const base = X.met(tracks, g).length;
      return X.SUBJECTS.filter(s => g[s] > 1).map(s => ({ s, n: X.met(tracks, X.up(g, s)).length - base }))
        .sort((a, b) => b.n - a.n || (b.s === 'e') - (a.s === 'e'));
    },
    /** 한 과목으로 늘지 않을 때: 두 과목을 한 등급씩 올리는 가장 좋은 짝. 없으면 null. */
    pair(tracks, g) {
      const base = X.met(tracks, g).length, can = X.SUBJECTS.filter(s => g[s] > 1);
      let best = null;
      can.forEach((a, i) => can.slice(i + 1).forEach(b => {
        const n = X.met(tracks, X.up(g, a, b)).length - base;
        if (n > 0 && (!best || n > best.n)) best = { a, b, n };
      }));
      return best;
    },

    /** 제목과 까닭. recent는 영어 모의고사 최근 평균(없으면 null). */
    advice(tracks, g, recent) {
      const a = X.gains(tracks, g), top = a[0];
      if (X.met(tracks, g).length === tracks.length) return { s: null, title: '최저는 모두 맞췄어', why: '이제 내신과 학교생활에 힘을 쓰자.' };
      if (!top || !top.n) {
        const p = X.pair(tracks, g);
        return p ? { s: p.a, title: X.join(X.NAMES[p.a], '와 ', '과 ') + X.join(X.NAMES[p.b], '를', '을') + ' 같이 올리자', why: '한 과목만으로는 그대로지만, 둘 다 한 등급씩 올리면 ' + p.n + '개가 늘어.', pair: p }
          : { s: a.length ? a.slice().sort((x, y) => g[x.s] - g[y.s])[0].s : null, title: '가장 자신 있는 과목부터', why: '최저는 잘하는 과목 두세 개로 맞춰. 한 과목을 두 등급 올리는 걸 목표로 하자.' };
      }
      const same = a.filter(x => x.n === top.n && x.s !== top.s).map(x => X.NAMES[x.s]);
      let why = top.n + '개로 가장 많이 늘어.';
      if (top.s === 'e') {
        const line = X.ENGLISH[g.e - 1];
        why = (same.length ? same.join('·') + '도 똑같이 ' + top.n + '개 늘지만, ' : '') + '영어는 ' + line + '점만 넘으면 ' + (g.e - 1) + '등급이야.'
          + (recent !== null && recent !== undefined && recent < line ? ' 최근 평균 ' + recent + '점, ' + (line - recent) + '점 남았어.' : '');
      } else if (same.length) why = same.join('·') + '도 똑같이 ' + top.n + '개 늘어. 더 자신 있는 쪽으로 골라도 돼.';
      return { s: top.s, title: X.NAMES[top.s] + '부터 하자', why };
    },

    NAESIN: ['k', 'm', 'e', 's', 'c'],
    /** 넣은 내신(과목 → 평균 등급). 모두 비우면 null, 하나라도 빠지거나 1~5가 아니면 false. */
    naesin(values) {
      const texts = X.NAESIN.map(s => String(values[s] === undefined || values[s] === null ? '' : values[s]).trim().replace(',', '.'));
      if (texts.every(v => !v)) return null;
      const n = {};
      X.NAESIN.forEach((s, i) => { n[s] = /^[1-5](\.\d{1,2})?$/.test(texts[i]) && Number(texts[i]) <= 5 ? Number(texts[i]) : null; });
      return X.NAESIN.every(s => n[s]) ? n : false;
    },
    /** 한 교과의 평균 등급을 그 대학 점수표로 바꾼 점수(100점 만점). 표의 등급 사이는 곧게 잇는다. */
    naesinPoint(rule, grade) {
      if (rule.steps) return rule.steps.filter(v => v[0] <= grade + 1e-9).pop()[1] / rule.of * 100;
      const low = Math.min(4, Math.floor(grade)), a = rule.table[low - 1];
      return a + (rule.table[low] - a) * (grade - low);
    },
    /** 이 전형의 내신 점수. 계열을 정하지 않았으면 더 높은 쪽. 점수표가 없으면 null. */
    naesinScore(rules, track, n, field) {
      const rule = track.type === '교과' && rules.naesin[track.school + '|' + track.name];
      if (!rule || !n) return null;
      const one = use => {
        const part = typeof use === 'string' ? Object.fromEntries([...use].map(s => [s, 1])) : use;
        let sum = 0, all = 0;
        Object.entries(part).forEach(([s, w]) => { sum += w * X.naesinPoint(rule, s === 't' ? Math.min(n.s, n.c) : n[s]); all += w; });
        return sum / all;
      };
      return Math.max(...(field === 'A' ? ['H', 'S'] : [field]).map(f => one(rule.use[f])));
    },
    /** 교과전형을 내신 점수가 높은 순서로. 점수표가 없는 곳은 unknown에 대학 이름만. */
    byNaesin(rules, tracks, n, field) {
      const kyogwa = tracks.filter(t => t.type === '교과'), rows = [], unknown = [];
      kyogwa.forEach(track => {
        const score = X.naesinScore(rules, track, n, field);
        if (score === null) unknown.push(track.school); else rows.push({ track, score, note: rules.naesin[track.school + '|' + track.name].note });
      });
      return { rows: rows.sort((a, b) => b.score - a.score), unknown };
    },

    /** 상대평가 9등급이 뜻하는 백분위의 아래 끝과 위 끝. */
    PERCENTILE: [[96, 100], [89, 96], [77, 89], [60, 77], [40, 60], [23, 40], [11, 23], [4, 11], [0, 4]],
    /** 국어·수학·탐구(두 과목 평균)의 백분위 평균이 있을 만한 폭. 영어는 절대평가라 넣지 않는다. 확인 시험으로 넣은 과목은 등급 폭까지 넓힌다. */
    place(g, used, est) {
      return ['high', 'low'].map((side, i) => {
        const n = X.edge(g, used, est, side), v = s => X.PERCENTILE[n[s] - 1][i];
        return Math.round((v('k') + v('m') + (v('s') + v('c')) / 2) / 3);
      });
    },
    /** 지난 정시 결과를 내 위치와 견준다: under 내 위치보다 낮은 곳, same 폭 안, over 더 높은 곳. */
    jeongsi(rules, at, women) {
      const open = name => women || !/여대$/.test(name), ready = rules.jeongsi.ready.filter(r => open(r[0]));
      return { under: ready.filter(r => r[1] < at[0]), same: ready.filter(r => r[1] >= at[0] && r[1] <= at[1]), over: ready.filter(r => r[1] > at[1]),
        waiting: rules.jeongsi.waiting.filter(open) };
    },

    /** 내 거울에서 영어 모의고사 등급과 평균을 가져온다. 내신 점수로는 등급을 짐작하지 않는다. */
    english(mirror) {
      const goal = ((mirror && mirror.goals) || []).find(v => v.subject === '영어' && v.kind === 'MOCK' && v.recentGrade);
      return goal ? { grade: goal.recentGrade, recent: goal.recent } : null;
    },
    /** 그 과목에서 가장 많이 다시 틀리는 유형. 없으면 시작하기 좋은 유형. */
    practice(mirror, s, sheets) {
      const name = X.NAMES[s], same = { s: ['통합사회', '사회'], c: ['통합과학', '과학'] }[s] || [name];
      const k = ((sheets && sheets.skills) || []).find(v => same.includes(v.subject));
      if (k) return { subject: k.subject, tag: k.first || k.tag };
      const r = ((mirror && mirror.repeats) || []).filter(v => same.includes(v.subject)).sort((a, b) => b.wrong - a.wrong)[0];
      return r ? { subject: r.subject, tag: r.tag } : { subject: name, tag: X.START[s] };
    },
    /** 확인 시험 결과(서버 /sheets의 grades)를 과목 기호로 바꾼다: {m: {right, table}}. */
    estimates(sheets) {
      const out = {}, grades = (sheets && sheets.grades) || {};
      X.NAESIN.forEach(s => { if (grades[X.NAMES[s]]) out[s] = grades[X.NAMES[s]]; });
      return out;
    },
    /** 확인 시험으로 넣은 과목을 폭의 한쪽 끝(low·high)으로 바꾼 등급. more는 한 문항 더 맞혔다고 볼 과목. */
    edge(g, used, est, side, more) {
      const n = Object.assign({}, g);
      used.forEach(s => { n[s] = est[s].table[Math.min(est[s].table.length - 1, est[s].right + (s === more ? 1 : 0))][side]; });
      return n;
    },
    /** 최저를 맞추는 전형 수의 폭 [적을 때, 많을 때]. 등급은 낮은 숫자가 좋으므로 high가 적은 쪽이다. */
    span(tracks, g, used, est, more) { return ['high', 'low'].map(side => X.met(tracks, X.edge(g, used, est, side, more)).length); },
    spanText(v) { return v[0] === v[1] ? v[0] + '개' : v[0] + '~' + v[1] + '개'; },

    /** 저장해 둔 값이 쓸 만한지 확인한다. 아니면 null(아직 넣지 않음). */
    saved(text) {
      try {
        const v = JSON.parse(text);
        if (!v || !X.SUBJECTS.every(s => Number.isInteger(v.g[s]) && v.g[s] >= 1 && v.g[s] <= 9)) return null;
        return { g: v.g, est: Array.isArray(v.est) ? v.est.filter(s => X.NAESIN.includes(s)) : [], n: X.naesin(v.n || {}) || null, field: ['A', 'H', 'S'].includes(v.field) ? v.field : 'A', women: v.women !== false, essay: v.essay !== false };
      } catch (e) { return null; }
    },
    /** 학년에 맞는 안내. 시행계획은 지금 2028학년도 것까지 나와 있다. */
    yearText(gradeName) {
      return gradeName === '고1' || /^중/.test(gradeName || '') ? '너희 학년 기준은 아직 나오지 않아서 2028학년도 기준으로 미리 본 거야. ' : '';
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = X; return; }

  const $ = id => document.getElementById(id);
  const KEY = 'scDiagnosis';
  let opts = {}, mirror = null, sheets = null, est = {}, mine = null, draft = null, pick = null, typed = {};
  root.StudentDiagnosis = X;

  function el(tag, cls, text) {
    const n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text !== undefined) n.textContent = text;
    return n;
  }
  function button(cls, text, act) {
    const b = el('button', cls, text);
    b.type = 'button';
    b.addEventListener('click', act);
    return b;
  }
  const tracks = () => X.tracks(root.StudentDiagnosisRules, mine);

  /** o: {owner(학생을 가르는 값), gradeName, price, show(화면 열기), practice(유형 이름), suggest(공부 탭에 카드를 둘지)} */
  X.load = function (o) {
    opts = o;
    try { mine = X.saved(localStorage.getItem(KEY + ':' + opts.owner)); } catch (e) { mine = null; }
    if (mine && sheets) fresh();
    card();
  };
  /** 내 거울을 읽은 뒤: 영어 등급과 다시 틀리는 유형을 쓴다. */
  X.useMirror = function (data) { mirror = data; if (opts.show) { card(); if ($('scHome').dataset.on === 'diagnosis' && mine && !draft) result(); } };

  /** 채점·확인 시험을 읽은 뒤: 확인 시험으로 넣은 과목은 새 결과로 바꾼다. 직접 넣은 모의고사 등급은 건드리지 않는다. */
  X.useSheets = function (data) {
    sheets = data;
    est = X.estimates(data);
    if (mine) fresh();
    if (!opts.show) return;
    card();
    if ($('scHome').dataset.on === 'diagnosis' && !draft) X.open();
  };
  /** 확인 시험에서 「이 등급으로 대학 찾기」를 눌렀을 때. 방금 본 과목(있으면)을 그 등급으로 바꾼다. */
  X.fromCheck = function (subject) {
    const s = Object.keys(est).find(v => X.NAMES[v] === subject);
    draft = null;
    typed = {};
    if (!mine) edit();
    const to = mine || draft;
    if (s) { to.est = to.est.filter(v => v !== s).concat(s); to.g[s] = est[s].table[est[s].right].grade; }
    if (mine) { keep(); card(); } else edit();
    opts.show();
  };
  function fresh() {
    mine.est = mine.est.filter(s => est[s]);
    mine.est.forEach(s => { mine.g[s] = est[s].table[est[s].right].grade; });
  }

  function keep() {
    try { localStorage.setItem(KEY + ':' + opts.owner, JSON.stringify(mine)); } catch (e) { /* 저장이 막힌 기기에서는 이번에만 쓴다 */ }
  }

  /** 공부 탭 카드. */
  function card() {
    const box = $('scDiagCard');
    if (!mine) {
      box.replaceChildren(el('p', 'sc-now-main', '한 등급 올리면 갈 수 있는 전형이 몇 개 늘까?'), button('na-btn', '모의고사 등급 넣기', () => { edit(); opts.show(); }));
    } else {
      const t = tracks(), top = X.gains(t, mine.g)[0], line = el('p', 'sc-diag-big');
      if (top && top.n) line.append(X.NAMES[top.s] + ' 한 등급이면 최저 맞추는 전형 ', el('em', '', '+' + top.n + '개'));
      else line.append('지금 최저를 맞추는 전형 ', el('em', '', X.met(t, mine.g).length + '개'));
      box.replaceChildren(line, button('na-btn', '자세히 보기', () => { draft = null; opts.show(); }));
    }
    $('scDiag').hidden = !opts.suggest;
  }

  X.open = function () { if (mine && !draft) result(); else edit(); };

  /** 등급 넣기. 저장하기 전에는 draft에만 둔다. */
  function edit() {
    if (!draft) {
      const en = X.english(mirror);
      draft = mine ? JSON.parse(JSON.stringify(mine)) : { est: Object.keys(est).filter(s => s !== 'e' || !en), n: null, g: { k: 4, m: 4, e: en ? en.grade : 4, s: 4, c: 4, h: 3 }, field: 'A', women: true, essay: true };
      if (!mine) draft.est.forEach(s => { draft.g[s] = est[s].table[est[s].right].grade; });
    }
    const en = X.english(mirror);
    $('scDiagEdit').hidden = false;
    $('scDiagResult').hidden = true;
    $('scDiagGrades').replaceChildren(...X.SUBJECTS.map(s => {
      const li = el('li'), name = el('span', 'sc-diag-name', X.NAMES[s]), out = el('output', '', draft.g[s] + '등급');
      if (s === 'e' && en && draft.g.e === en.grade) name.append(el('small', '', '내 거울에서'));
      if (est[s]) {
        const e = est[s].table[est[s].right], text = '확인 시험 ' + e.grade + '등급 (' + e.low + '~' + e.high + ')';
        if (draft.est.includes(s)) name.append(el('small', '', text));
        else name.append(button('na-link', text + ' 쓰기', () => { draft.est.push(s); draft.g[s] = e.grade; edit(); }));
      }
      const step = (d, sign, word) => {
        const b = button('sc-diag-step', sign, () => {
          const v = draft.g[s] + d;
          if (v < 1 || v > 9) return;
          draft.g[s] = v;
          draft.est = draft.est.filter(x => x !== s); // 직접 고친 등급이 먼저
          edit();
          $('scDiagGrades').querySelector('[data-step="' + s + d + '"]').focus();
        });
        b.dataset.step = s + d;
        b.setAttribute('aria-label', X.NAMES[s] + ' 등급 ' + word);
        return b;
      };
      out.setAttribute('aria-live', 'polite');
      const row = el('span', 'sc-diag-steps');
      row.append(step(-1, '−', '올리기'), out, step(1, '+', '내리기'));
      li.append(name, row);
      return li;
    }));
    $('scDiagFields').replaceChildren(...[['A', '둘 다'], ['H', '인문'], ['S', '자연']].map(([v, text]) => {
      const b = button('sc-chip', text, () => { draft.field = v; edit(); });
      b.setAttribute('aria-pressed', String(draft.field === v));
      return b;
    }));
    X.NAESIN.forEach(s => { $('scDiagN_' + s).value = typed[s] !== undefined ? typed[s] : draft.n ? draft.n[s] : ''; });
    $('scDiagWomen').checked = draft.women;
    $('scDiagEssay').checked = draft.essay;
  }

  function result() {
    const t = tracks(), g = mine.g, now = X.met(t, g), all = X.gains(t, g), most = Math.max(1, ...all.map(x => x.n));
    const en = X.english(mirror), tip = X.advice(t, g, en && en.grade === g.e ? en.recent : null);
    if (!pick || !all.some(x => x.s === pick)) pick = tip.s;
    $('scDiagEdit').hidden = true;
    $('scDiagResult').hidden = false;
    $('scDiagMine').textContent = X.SUBJECTS.map(s => X.NAMES[s] + '\u00a0' + g[s]).join(' · ');
    $('scDiagNow').textContent = X.spanText(mine.est.length ? X.span(t, g, mine.est, est) : [now.length, now.length]);
    one(t);
    $('scDiagAll').textContent = '/ ' + t.length + '개';
    $('scDiagUps').replaceChildren(...all.map(x => {
      const b = button('sc-diag-up' + (x.n ? '' : ' is-zero'), '', () => {
        pick = x.s;
        result();
        $('scDiagUps').querySelector('[data-up="' + x.s + '"]').focus();
      });
      b.dataset.up = x.s;
      b.setAttribute('aria-pressed', String(pick === x.s));
      const row = el('span', 'sc-row');
      row.append(el('b', '', X.NAMES[x.s] + ' ' + g[x.s] + ' → ' + (g[x.s] - 1) + '등급'), el('b', 'sc-diag-n', x.n ? '+' + x.n + '개' : '그대로'));
      b.append(row);
      if (x.n) {
        const bar = el('span', 'sc-diag-bar'), fill = el('i');
        fill.style.width = x.n / most * 100 + '%';
        bar.append(fill);
        b.append(bar);
      }
      return b;
    }));
    $('scDiagUpBox').hidden = !all.length;
    advise(tip);
    naesin(t, now);
    list(t, now);
    jeongsi();
    $('scDiagYear').textContent = X.yearText(opts.gradeName);
  }

  /** 확인 시험으로 넣은 과목마다 한 문항 더 맞혔을 때의 등급과 전형 수 폭. */
  function one(t) {
    const here = X.spanText(X.span(t, mine.g, mine.est, est));
    const list = mine.est.filter(s => est[s].right < est[s].table.length - 1);
    $('scDiagOneBox').hidden = !list.length;
    $('scDiagOne').replaceChildren(...list.map(s => {
      const li = el('li'), head = el('div', 'sc-row'), v = est[s], to = v.table[v.right + 1], then = X.spanText(X.span(t, mine.g, mine.est, est, s));
      head.append(el('b', '', X.NAMES[s] + ' ' + v.right + ' → ' + (v.right + 1) + '문항'), el('b', then === here ? 'na-muted' : 'sc-diag-n', then === here ? '그대로' : then));
      li.append(head, el('p', 'na-muted', '예상 ' + to.grade + '등급' + (to.low === to.high ? '' : ' (' + to.low + '~' + to.high + ')') + ' · 지금 ' + here));
      return li;
    }));
  }

  function advise(tip) {
    $('scDiagSay').textContent = tip.title;
    $('scDiagWhy').textContent = tip.why;
    const go = $('scDiagGo');
    go.hidden = !tip.s || !opts.practice;
    if (go.hidden) return;
    const p = X.practice(mirror, tip.s, sheets);
    go.textContent = p.tag + ' 3문제 풀기' + (opts.price ? ' · ' + opts.price + '포인트' : '');
    go.onclick = () => opts.practice(root.StudentMirror.practiceType(p, opts.gradeName));
  }

  /** 내신까지 보면: 최저를 맞추는(고른 과목을 올리면 맞추는 곳까지) 교과전형을 내신 점수 순서로. */
  function naesin(t, now) {
    const has = !!mine.n, after = pick ? X.met(t, X.up(mine.g, pick)) : now;
    const open = t.filter(v => now.includes(v) || after.includes(v));
    const found = has ? X.byNaesin(root.StudentDiagnosisRules, open, mine.n, mine.field) : { rows: [], unknown: [] };
    const row = v => {
      const li = el('li'), head = el('div', 'sc-row'), fresh = !now.includes(v.track);
      head.append(el('b', '', v.track.school), el('b', 'sc-diag-n', '약 ' + Math.round(v.score) + '점'));
      li.append(head, el('p', 'na-muted', v.track.name + ' · ' + (fresh ? X.NAMES[pick] + ' ' + (mine.g[pick] - 1) + '등급이면 최저 맞춤' : '최저 맞춤')));
      if (v.note) li.append(el('p', 'na-muted', v.note));
      return li;
    };
    $('scDiagNaesinNo').hidden = has;
    $('scDiagNaesinYes').hidden = !has;
    if (!has) return;
    $('scDiagNaesinLead').textContent = found.rows.length ? '최저를 맞추는 교과전형을 내 내신 점수가 높은 순서로 세웠어. 100점 만점이야.'
      : '지금 최저를 맞추면서 내신 점수표가 나온 교과전형이 없어. 최저부터 올리자.';
    $('scDiagNaesinTop').replaceChildren(...found.rows.slice(0, 5).map(row));
    $('scDiagNaesinMore').hidden = found.rows.length <= 5;
    $('scDiagNaesinMoreTitle').textContent = '나머지 ' + (found.rows.length - 5) + '개';
    $('scDiagNaesinRest').replaceChildren(...found.rows.slice(5).map(row));
    $('scDiagNaesinUnknown').textContent = found.unknown.length ? '내신 점수표가 아직 없거나 다르게 세는 곳: ' + found.unknown.join('·') : '';
  }

  function list(t, now) {
    const after = pick ? X.met(t, X.up(mine.g, pick)) : now;
    const fresh = after.filter(v => !now.includes(v)), rest = t.filter(v => !after.includes(v) && !now.includes(v));
    const row = (v, cls, word) => {
      const li = el('li'), head = el('div', 'sc-row'), field = { H: '인문 ', S: '자연 ', A: '' };
      head.append(el('b', '', v.school), el('span', 'sc-mirror-state ' + cls, word));
      li.append(head, el('p', 'na-muted', v.type + ' · ' + v.name));
      v.rules.forEach(r => li.append(el('p', 'na-muted', (v.rules.length > 1 || mine.field === 'A' ? field[r.field] : '') + X.ruleText(r.rule) + ' 이내')));
      if (v.note) li.append(el('p', 'na-muted', v.note));
      return li;
    };
    $('scDiagListTitle').textContent = fresh.length ? X.NAMES[pick] + ' ' + (mine.g[pick] - 1) + '등급이면 새로 맞추는 전형' : '전형별로 보기';
    $('scDiagList').replaceChildren(...fresh.map(v => row(v, 'is-look', '새로 맞춤')));
    $('scDiagMetBox').hidden = !now.length;
    $('scDiagMetTitle').textContent = '지금 맞추는 전형 ' + now.length + '개';
    $('scDiagMet').replaceChildren(...now.map(v => row(v, 'is-good', '지금 맞춤')));
    $('scDiagRestBox').hidden = !rest.length;
    $('scDiagRestTitle').textContent = '아직 못 맞추는 전형 ' + rest.length + '개';
    $('scDiagRest').replaceChildren(...rest.map(v => row(v, '', '아직')));
  }

  /** 정시로 보면: 지난 정시 결과와 내 위치. 대학마다 기준이 달라 가나다순으로 둔다. */
  function jeongsi() {
    const rules = root.StudentDiagnosisRules, at = X.place(mine.g, mine.est, est), v = X.jeongsi(rules, at, mine.women);
    const up = [...'kmsc'].some(s => mine.g[s] > 1);
    const next = X.place(X.up(mine.g, 'k', 'm', 's', 'c'), [], est), then = X.jeongsi(rules, next, mine.women);
    const row = r => {
      const li = el('li'), head = el('div', 'sc-row');
      head.append(el('b', '', r[0]), el('b', 'sc-diag-n', String(r[1])));
      li.append(head, el('p', 'na-muted', r[2]));
      return li;
    };
    $('scDiagJsAt').textContent = at[0] + '~' + at[1];
    $('scDiagJsUp').textContent = up && !mine.est.length ? '국어·수학·탐구를 한 등급씩 올리면 ' + next[0] + '~' + next[1] + '쯤이야.'
      + (then.over.length < v.over.length ? ' 지금보다 위에 있는 대학이 ' + v.over.length + '곳에서 ' + then.over.length + '곳으로 줄어.' : '') : '';
    [['Same', v.same, '내 위치와 겹치는 대학'], ['Over', v.over, '내 위치보다 높은 대학'], ['Under', v.under, '내 위치보다 낮은 대학']].forEach(([id, rows, name]) => {
      $('scDiagJs' + id + 'Box').hidden = !rows.length;
      $('scDiagJs' + id + 'Title').textContent = name + ' ' + rows.length + '곳';
      $('scDiagJs' + id).replaceChildren(...rows.map(row));
    });
    $('scDiagJsWait').textContent = '준비 중: ' + v.waiting.join('·');
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('scDiagEdit').addEventListener('submit', ev => {
      ev.preventDefault();
      const n = X.naesin(Object.fromEntries(X.NAESIN.map(s => [s, $('scDiagN_' + s).value])));
      $('scDiagNaesinBad').hidden = n !== false;
      if (n === false) { $('scDiagN_k').focus(); return; }
      draft.n = n;
      typed = {};
      draft.women = $('scDiagWomen').checked;
      draft.essay = $('scDiagEssay').checked;
      mine = draft;
      draft = pick = null;
      keep();
      card();
      result();
      window.scrollTo(0, 0);
    });
    $('scDiagWomen').addEventListener('change', e => { draft.women = e.target.checked; });
    $('scDiagEssay').addEventListener('change', e => { draft.essay = e.target.checked; });
    X.NAESIN.forEach(s => $('scDiagN_' + s).addEventListener('input', e => { typed[s] = e.target.value; }));
    $('scDiagFix').addEventListener('click', () => { draft = null; typed = {}; edit(); window.scrollTo(0, 0); });
    $('scDiagNaesinAdd').addEventListener('click', () => { draft = null; typed = {}; edit(); $('scDiagN_k').scrollIntoView({ block: 'center' }); $('scDiagN_k').focus({ preventScroll: true }); });
    const rules = root.StudentDiagnosisRules;
    $('scDiagNone').textContent = '최저 없이 뽑는 곳: ' + rules.none.join('·') + ' 수시 전체. 다른 대학에도 최저 없는 전형이 따로 있어.';
  });
})(typeof window === 'undefined' ? globalThis : window);
