/**
 * 학생 앱 「채점·확인 시험」(원장 승인 2027-01-01): 종이 주간지·변형문제는 틀린 번호만 눌러 채점하고, 확인 시험은 시간을 재고 푼다.
 * 등급은 확인 시험에만, 폭으로 보여 준다. 셈은 모두 서버(StudentSheets)가 한다.
 */
(function (root) {
  const X = {
    /** QR 쪽에서 온 주소(?sheet=1-1-ma1). 이상한 값이면 빈 글. */
    fromLink(search) {
      const v = new URLSearchParams(search || '').get('sheet') || '';
      return /^[a-z0-9]+(-[a-z0-9]+){1,4}$/.test(v) && !v.startsWith('check-') ? v : '';
    },
    /** 번호를 누를 때마다 맞음 → 틀림 → 못 풂. */
    next(result) { return { O: 'X', X: 'BLANK', BLANK: 'O' }[result] || 'X'; },
    WORD: { O: '맞음', X: '틀림', BLANK: '못 풂' },
    /** 번호별 결과를 서버에 보낼 모양으로. */
    form(results) {
      const pick = r => Object.keys(results).filter(no => results[no] === r);
      return { wrong: pick('X'), blank: pick('BLANK') };
    },
    gradeText(g) { return '예상 ' + g.grade + '등급' + (g.low === g.high ? '' : ' (' + g.low + '~' + g.high + ')'); },
    clock(seconds) { const s = Math.max(0, Math.ceil(seconds)); return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); },
    /** 한 유형을 어떻게 할지 한 줄로. */
    skillText(s) {
      const seen = s.seen + '문항 가운데 ' + s.wrong + '문항 틀렸어.';
      return seen + (s.level ? ' 익힘 ' + s.level + '.' : ' 아직 기록이 부족해.') + (s.first ? ' 먼저 「' + s.first + '」부터 하면 쉬워져.' : '');
    },
    /** 풀던 확인 시험. 시간이 지났거나 이상하면 null. */
    resumed(text, now) {
      try {
        const v = JSON.parse(text);
        return v && v.end > now && v.answers && typeof v.answers === 'object' ? { end: v.end, answers: v.answers, at: v.at || 0 } : null;
      } catch (e) { return null; }
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = X; return; }

  const $ = id => document.getElementById(id);
  let opts = {}, last = '', data = null, paper = null, exam = null, timer = 0;
  root.StudentSheets = X;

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
  /** 문항의 글과 식. 우리 저장소의 문항표(resources/sheets)에서만 온다. */
  function rich(tag, cls, html) { const n = el(tag, cls); n.innerHTML = html; return n; }
  function show(part) {
    ['scSheetHome', 'scSheetPaper', 'scSheetExam', 'scSheetDone'].forEach(id => { $(id).hidden = id !== part; });
    window.scrollTo(0, 0);
  }
  function fail(e) { opts.status(e.message); }

  /** o: {owner, price, call, json, status, show(화면 열기), practice(유형), grades(확인 시험 등급을 쓸 곳), college(대학 찾기), link(QR에서 온 쪽)} */
  X.load = async function (o) {
    opts = o;
    data = await opts.call('/sheets');
    used();
    if (opts.link) { const sheet = opts.link; opts.link = ''; await openPaper(sheet); }
  };
  function used() {
    opts.grades(data);
    $('scTabSheets').hidden = !data.checks.length && !data.skills.length; // 진학 진단 안의 입구
    $('scSheetEntry').textContent = data.checks.length ? '모의고사 등급을 모르면 확인 시험으로 알아봐.' : '채점한 것에서 다시 볼 유형을 골라 뒀어.';
  }

  X.open = function () { if (!paper && !exam && data) home(); };

  function skills(list) {
    return list.map(s => {
      const li = el('li'), head = el('div', 'sc-row');
      head.append(el('b', '', s.tag), el('span', 'sc-mirror-state is-look', s.subject));
      li.append(head, el('p', 'na-muted', X.skillText(s)));
      if (opts.practice) li.append(button('na-btn is-line sc-small', (s.first || s.tag) + ' 3문제 풀기' + (opts.price ? ' · ' + opts.price + '포인트' : ''), () => opts.practice({ subject: s.subject, tag: s.first || s.tag })));
      return li;
    });
  }

  function home() {
    $('scSheetChecks').replaceChildren(...data.checks.map(c => {
      const li = el('li'), head = el('div', 'sc-row');
      head.append(el('b', '', c.subject), el('span', c.grade ? 'sc-diag-n' : 'na-muted', c.grade ? X.gradeText(c.grade) : c.count + '문항 · ' + c.minutes + '분'));
      li.append(head);
      if (c.on) li.append(el('p', 'na-muted', c.count + '문항 가운데 ' + c.right + '문항 맞힘 · ' + c.on.slice(5).replace('-', '월 ') + '일'));
      li.append(button('na-btn sc-small' + (c.on ? ' is-line' : ''), c.subject + (c.on ? ' 다시 풀기' : ' 시작'), () => openExam(c)));
      return li;
    }));
    $('scSheetChecksBox').hidden = !data.checks.length;
    $('scSheetCollege').hidden = !opts.college || !Object.keys(data.grades).length;
    $('scSheetSkills').replaceChildren(...skills(data.skills));
    $('scSheetSkillsBox').hidden = !data.skills.length;
    show('scSheetHome');
  }

  /* 종이 채점 */
  async function openPaper(sheet) {
    opts.show();
    try {
      const s = await opts.call('/sheets/' + sheet);
      paper = { sheet, subject: s.subject, results: Object.fromEntries(s.items.map(i => [i.no, i.result || 'O'])) };
      $('scSheetPaperTitle').textContent = s.subject + ' 채점';
      numbers();
      show('scSheetPaper');
    } catch (e) { paper = null; home(); fail(e); }
  }
  function numbers() {
    $('scSheetNumbers').replaceChildren(...Object.keys(paper.results).map(no => {
      const r = paper.results[no], b = button('sc-sheet-no', '', () => {
        paper.results[no] = X.next(r);
        numbers();
        $('scSheetNumbers').querySelector('[data-no="' + no + '"]').focus();
      });
      b.dataset.no = no;
      b.dataset.result = r;
      b.append(el('b', '', no + '번'), el('span', '', X.WORD[r]));
      return b;
    }));
  }
  async function savePaper() {
    const b = $('scSheetSave');
    b.disabled = true;
    try {
      const out = await opts.call('/sheets/' + paper.sheet, opts.json('POST', X.form(paper.results)));
      paper = null;
      done(out);
    } catch (e) { fail(e); } finally { b.disabled = false; }
  }

  /* 확인 시험 */
  const saveKey = () => 'scCheck:' + opts.owner + ':' + exam.sheet;
  function keep() { try { localStorage.setItem(saveKey(), JSON.stringify({ end: exam.end, answers: exam.answers, at: exam.at })); } catch (e) { /* 저장이 막힌 기기에서는 이번에만 쓴다 */ } }
  async function openExam(c) {
    try {
      const s = await opts.call('/sheets/' + c.sheet);
      exam = { sheet: c.sheet, subject: s.subject, items: s.items, answers: {}, at: 0, end: Date.now() + s.minutes * 60000 };
      let old = null;
      try { old = X.resumed(localStorage.getItem(saveKey()), Date.now()); } catch (e) { /* 새로 시작 */ }
      Object.assign(exam, old || {});
      if (!exam.items[exam.at]) exam.at = 0;
      keep();
      clearInterval(timer);
      timer = setInterval(tick, 1000);
      question();
      tick();
      show('scSheetExam');
    } catch (e) { exam = null; fail(e); }
  }
  function tick() {
    if (!exam) return;
    const left = (exam.end - Date.now()) / 1000;
    $('scSheetClock').textContent = X.clock(left);
    if (left <= 0) submit();
  }
  function question() {
    const q = exam.items[exam.at], n = exam.items.length;
    $('scSheetExamTitle').textContent = exam.subject + ' ' + (exam.at + 1) + ' / ' + n;
    $('scSheetQuestion').innerHTML = q.html;
    $('scSheetChoices').replaceChildren(...q.choices.map((c, i) => {
      const b = button('sc-sheet-choice', '', () => {
        if (exam.answers[q.no] === i + 1) delete exam.answers[q.no]; else exam.answers[q.no] = i + 1;
        keep();
        question();
        $('scSheetChoices').children[i].focus();
      });
      b.setAttribute('aria-pressed', String(exam.answers[q.no] === i + 1));
      b.append(el('b', '', '①②③④⑤'[i]), rich('span', '', c));
      return b;
    }));
    $('scSheetPrev').disabled = exam.at === 0;
    const last = exam.at === n - 1, blank = n - Object.keys(exam.answers).length;
    $('scSheetNext').textContent = last ? '채점하기' : '다음';
    $('scSheetLeft').textContent = last && blank ? '아직 안 고른 문항이 ' + blank + '개 있어.' : '';
  }
  function move(d) {
    exam.at += d;
    keep();
    question();
    window.scrollTo(0, 0);
  }
  async function submit() {
    if (!exam || exam.sending) return;
    exam.sending = true;
    clearInterval(timer);
    try {
      const out = await opts.call('/sheets/' + exam.sheet, opts.json('POST', { answers: exam.answers }));
      try { localStorage.removeItem(saveKey()); } catch (e) { /* 그대로 둬도 된다 */ }
      const was = exam;
      exam = null;
      last = was.subject;
      done(out, was);
    } catch (e) { exam.sending = false; fail(e); }
  }

  /* 결과 */
  function done(out, was) {
    data = { checks: out.checks, grades: out.grades, skills: out.skills };
    used();
    $('scSheetScore').textContent = out.total + '문항 가운데 ' + out.right + '문항 맞혔어';
    const check = !!out.items;
    $('scSheetGrade').hidden = !out.grade;
    if (out.grade) $('scSheetGrade').textContent = '확인 시험으로 본 ' + X.gradeText(out.grade);
    $('scSheetGradeNote').hidden = !check;
    $('scSheetGradeNote').textContent = out.grade ? out.total + '문항으로 본 거라 폭이 넓어. 모의고사를 보면 그 등급을 먼저 써.' : '등급은 처음 푼 결과로만 봐. 다시 푼 건 익힘에 더했어.';
    $('scSheetToCollege').hidden = !out.grade || !opts.college;
    $('scSheetWrong').replaceChildren(...skills(out.wrongTags));
    $('scSheetWrongBox').hidden = !out.wrongTags.length;
    $('scSheetItemsBox').hidden = !check;
    if (check) $('scSheetItems').replaceChildren(...out.items.map((i, at) => {
      const d = el('details'), s = el('summary', '', i.no + '번 ' + X.WORD[i.result]), q = was.items[at], mine = was.answers[i.no];
      d.append(s, rich('div', 'sc-sheet-q', q.html), ...q.choices.map((c, n) => {
        const p = rich('p', n + 1 === i.answer ? 'sc-sheet-answer' : '', c);
        p.prepend('①②③④⑤'[n] + ' ');
        return p;
      }), el('p', 'na-muted', '정답 ' + '①②③④⑤'[i.answer - 1] + (mine ? ' · 내 답 ' + '①②③④⑤'[mine - 1] : '') + ' · ' + i.tag), rich('p', '', i.solution));
      d.dataset.result = i.result;
      return d;
    }));
    show('scSheetDone');
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('scSheetSave').addEventListener('click', savePaper);
    $('scSheetPaperBack').addEventListener('click', () => { paper = null; home(); });
    $('scSheetPrev').addEventListener('click', () => move(-1));
    $('scSheetNext').addEventListener('click', () => { if (exam.at === exam.items.length - 1) submit(); else move(1); });
    $('scSheetQuit').addEventListener('click', () => { clearInterval(timer); exam = null; home(); });
    $('scSheetDoneBack').addEventListener('click', home);
    $('scSheetCollege').addEventListener('click', () => opts.college(''));
    $('scSheetToCollege').addEventListener('click', () => opts.college(last));
  });
})(typeof window === 'undefined' ? globalThis : window);
