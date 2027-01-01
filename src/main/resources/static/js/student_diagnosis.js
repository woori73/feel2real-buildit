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

    /** 내 거울에서 영어 모의고사 등급과 평균을 가져온다. 내신 점수로는 등급을 짐작하지 않는다. */
    english(mirror) {
      const goal = ((mirror && mirror.goals) || []).find(v => v.subject === '영어' && v.kind === 'MOCK' && v.recentGrade);
      return goal ? { grade: goal.recentGrade, recent: goal.recent } : null;
    },
    /** 그 과목에서 가장 많이 다시 틀리는 유형. 없으면 시작하기 좋은 유형. */
    practice(mirror, s) {
      const name = X.NAMES[s], same = { s: ['통합사회', '사회'], c: ['통합과학', '과학'] }[s] || [name];
      const r = ((mirror && mirror.repeats) || []).filter(v => same.includes(v.subject)).sort((a, b) => b.wrong - a.wrong)[0];
      return r ? { subject: r.subject, tag: r.tag } : { subject: name, tag: X.START[s] };
    },
    /** 저장해 둔 값이 쓸 만한지 확인한다. 아니면 null(아직 넣지 않음). */
    saved(text) {
      try {
        const v = JSON.parse(text);
        if (!v || !X.SUBJECTS.every(s => Number.isInteger(v.g[s]) && v.g[s] >= 1 && v.g[s] <= 9)) return null;
        return { g: v.g, field: ['A', 'H', 'S'].includes(v.field) ? v.field : 'A', women: v.women !== false, essay: v.essay !== false };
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
  let opts = {}, mirror = null, mine = null, draft = null, pick = null;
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
    card();
  };
  /** 내 거울을 읽은 뒤: 영어 등급과 다시 틀리는 유형을 쓴다. */
  X.useMirror = function (data) { mirror = data; if (opts.show) { card(); if ($('scHome').dataset.on === 'diagnosis' && mine && !draft) result(); } };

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
      draft = mine ? JSON.parse(JSON.stringify(mine)) : { g: { k: 4, m: 4, e: en ? en.grade : 4, s: 4, c: 4, h: 3 }, field: 'A', women: true, essay: true };
    }
    const en = X.english(mirror);
    $('scDiagEdit').hidden = false;
    $('scDiagResult').hidden = true;
    $('scDiagGrades').replaceChildren(...X.SUBJECTS.map(s => {
      const li = el('li'), name = el('span', 'sc-diag-name', X.NAMES[s]), out = el('output', '', draft.g[s] + '등급');
      if (s === 'e' && en && draft.g.e === en.grade) name.append(el('small', '', '내 거울에서'));
      const step = (d, sign, word) => {
        const b = button('sc-diag-step', sign, () => {
          const v = draft.g[s] + d;
          if (v < 1 || v > 9) return;
          draft.g[s] = v;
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
    $('scDiagNow').textContent = now.length + '개';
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
    list(t, now);
    $('scDiagYear').textContent = X.yearText(opts.gradeName);
  }

  function advise(tip) {
    $('scDiagSay').textContent = tip.title;
    $('scDiagWhy').textContent = tip.why;
    const go = $('scDiagGo');
    go.hidden = !tip.s || !opts.practice;
    if (go.hidden) return;
    const p = X.practice(mirror, tip.s);
    go.textContent = p.tag + ' 3문제 풀기' + (opts.price ? ' · ' + opts.price + '포인트' : '');
    go.onclick = () => opts.practice(root.StudentMirror.practiceType(p, opts.gradeName));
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

  document.addEventListener('DOMContentLoaded', () => {
    $('scDiagEdit').addEventListener('submit', ev => {
      ev.preventDefault();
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
    $('scDiagFix').addEventListener('click', () => { draft = null; edit(); window.scrollTo(0, 0); });
    const rules = root.StudentDiagnosisRules;
    $('scDiagNone').textContent = '최저 없이 뽑는 곳: ' + rules.none.join('·') + ' 수시 전체. 다른 대학에도 최저 없는 전형이 따로 있어.';
  });
})(typeof window === 'undefined' ? globalThis : window);
