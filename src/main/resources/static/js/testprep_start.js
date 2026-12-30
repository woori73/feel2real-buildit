/* SAT·AP 「처음부터」: 단계 찾기 15문항, 1단계 24차시, 중1 수학 용어 70개.
   자료는 window.TP_START(testprep_start_data.js). 푼 기록은 회원은 계정에(/api/testprep/start-record), 비회원은 이 기기에 남는다. */
(function (root) {
  'use strict';
  var PASS = 4; // 한 단계 5문항 가운데 4문항 이상이면 다음 단계
  var DAY = 86400000;
  var REVIEW_DAYS = [1, 7, 14];

  // ── 화면과 관계없는 셈(src/test/js/testprep_start.test.js) ──
  /** marks = 단계마다 맞고 틀림의 배열. 막힌 단계(1~3)를 돌려주고, 모두 넘으면 4, 아직 다 안 풀었으면 0. */
  function placement(marks) {
    for (var i = 0; i < marks.length; i++) {
      if (marks[i].length < 5) return 0;
      if (marks[i].filter(Boolean).length < PASS) return i + 1;
    }
    return marks.length === 3 ? 4 : 0;
  }
  /** 다음 날, 1주 뒤, 2주 뒤에 용어를 다시 본다. rec = {at: 마친 때, seen: 다시 본 횟수} */
  function due(rec, now) {
    if (!rec || !rec.at || (rec.seen || 0) >= REVIEW_DAYS.length) return false;
    var a = new Date(rec.at), b = new Date(now);
    var days = Math.round((Date.UTC(b.getFullYear(), b.getMonth(), b.getDate()) - Date.UTC(a.getFullYear(), a.getMonth(), a.getDate())) / DAY);
    return days >= REVIEW_DAYS[rec.seen || 0];
  }
  function shuffle(list, rnd) {
    var a = list.slice();
    for (var i = a.length - 1; i > 0; i--) { var j = Math.floor((rnd || Math.random)() * (i + 1)), t = a[i]; a[i] = a[j]; a[j] = t; }
    return a;
  }
  /** 첫 보기가 정답인 목록을 섞는다. */
  function mix(stem, choices, why, rnd) {
    var ch = shuffle(choices, rnd);
    return { stem: stem, ch: ch, ans: ch.indexOf(choices[0]), why: why };
  }
  // 서로의 예도 될 수 있는 용어는 「예 고르기」에서 함께 내지 않는다(예: +4는 정수이면서 양수이다).
  var OVERLAP = [
    ['prime number', 'decimal', 'factor', 'multiple', 'integer', 'rational number', 'positive', 'negative', 'fraction', 'even number', 'odd number', 'absolute value', 'squared'],
    ['expression', 'variable', 'term', 'twice', 'equation', 'at least', 'at most', 'less than', 'more than', 'like terms', 'solution'],
    ['coordinate', 'ordered pair', 'origin'], ['ratio', 'rate'], ['graph', 'axis'], ['directly proportional', 'inversely proportional'],
    ['angle', 'right angle', 'vertical angles', 'corresponding angles', 'perpendicular', 'intersect'], ['triangle', 'polygon'], ['data', 'mode', 'in order', 'table'],
    ['area', 'volume', 'perimeter']
  ];
  function overlaps(a, b) { return OVERLAP.some(function (g) { return g.indexOf(a) >= 0 && g.indexOf(b) >= 0; }); }
  /** kind: 'en' 한국어 → 영어, 'eg' 영어 → 예나 뜻. t = [영어, 한국어, 예] */
  function termQuiz(terms, kind, rnd, pick) {
    var col = kind === 'eg' ? 2 : 0;
    return shuffle(pick || terms, rnd).map(function (t) {
      var near = shuffle(terms, rnd).filter(function (x) {
        return x[0] !== t[0] && x[1] !== t[1] && x[col] !== t[col] && !(kind === 'eg' && overlaps(x[0], t[0]));
      }).slice(0, 3);
      return mix(kind === 'eg' ? t[0] + '에 맞는 예나 뜻은?' : '「' + t[1] + '」' + '을 영어로 하면?', [t[col]].concat(near.map(function (x) { return x[col]; })),
        t[0] + ' ' + t[1] + ' · ' + t[2], rnd);
    });
  }
  /** 두 기기의 기록을 합친다. 차시와 단계마다 나중 것(up)을 남긴다. */
  function merge(a, b) {
    var out = { level: a.level, levelUp: a.levelUp, done: Object.assign({}, a.done) };
    if ((b.levelUp || 0) > (a.levelUp || 0)) { out.level = b.level; out.levelUp = b.levelUp; }
    Object.keys(b.done || {}).forEach(function (n) { if (!out.done[n] || b.done[n].up > out.done[n].up) out.done[n] = b.done[n]; });
    return out;
  }
  var api = { merge: merge, placement: placement, due: due, mix: mix, termQuiz: termQuiz, overlaps: overlaps };
  if (typeof module !== 'undefined' && module.exports) { module.exports = api; return; }

  // ── 화면 ──
  var D = root.TP_START, box, state = {}, unsaved = false, guest = false, URL = '/api/testprep/start-record', KEY = 'tpStart1';
  function guestState() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } }
  function save() {
    unsaved = false;
    if (guest) { try { localStorage.setItem(KEY, JSON.stringify(state)); } catch (e) { /* 저장이 막힌 브라우저에서도 풀기는 된다 */ } return Promise.resolve(); }
    return fetch(URL, { credentials: 'same-origin' }).then(function (r) { if (!r.ok) throw new Error(String(r.status)); return r.json(); })
      .then(function (s) { state = merge(state, s); return fetch(URL, { method: 'PUT', credentials: 'same-origin', keepalive: true, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(state) }); })
      .then(function (r) { if (!r.ok) throw new Error(String(r.status)); })
      .catch(function () { unsaved = true; note(); });
  }
  /** 저장이 안 되면 숨기지 않고 알리고, 누르면 다시 보낸다. */
  function note() {
    if (document.getElementById('st-unsaved')) return;
    var b = document.createElement('button');
    b.type = 'button'; b.id = 'st-unsaved'; b.className = 'st-act'; b.textContent = '기록을 저장하지 못했습니다. 다시 저장';
    b.onclick = function () { save().then(function () { if (!unsaved) b.remove(); }); };
    box.parentNode.insertBefore(b, box);
  }
  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  function table(rows) {
    if (!rows || !rows.length) return '';
    return '<div class="st-scroll"><table class="st-data">' + rows.map(function (r, i) {
      return '<tr>' + r.map(function (c) { return (i ? '<td>' : '<th>') + esc(c) + (i ? '</td>' : '</th>'); }).join('') + '</tr>';
    }).join('') + '</table></div>';
  }
  function speak(text, slow) {
    if (!root.speechSynthesis) return;
    root.speechSynthesis.cancel();
    var u = new SpeechSynthesisUtterance(text.replace(/−/g, 'minus ').replace(/×/g, 'times'));
    u.lang = 'en-US'; u.rate = slow ? 0.7 : 0.9;
    root.speechSynthesis.speak(u);
  }
  function put(html) { box.innerHTML = html; root.scrollTo(0, 0); }
  var back = '<p><a class="st-back" href="#home">처음부터 목록</a></p>';
  function lesson(n) { return D.lessons.filter(function (l) { return l.n === n; })[0]; }
  function rec(n) { return (state.done || {})[n]; }

  function home() {
    var now = Date.now(), dues = D.lessons.filter(function (l) { return due(rec(l.n), now); });
    var lv = state.level, h = '<h1>처음부터<span class="ko">학교에서 배운 내용을 쉬운 영어로 읽으며 SAT와 AP를 준비합니다</span></h1>';
    h += '<section><h2>내 단계 찾기</h2><p>영어 글과 수학 문제를 풀어 몇 단계에서 시작할지 정합니다. 한 단계에 5문항이고 많아야 15문항입니다.</p>' +
      (lv ? '<p class="st-strong">지난 결과: ' + levelName(lv) + '</p>' : '') +
      '<a class="btn btn-primary" href="#level">' + (lv ? '다시 풀기' : '풀기') + '</a></section>';
    if (dues.length) h += '<section><h2>오늘 다시 볼 용어</h2><div class="st-list">' + dues.map(function (l) {
      return '<a class="st-row" href="#review' + l.n + '"><b>' + l.n + '차시</b><span>' + esc(l.ko) + '</span><em>용어 다시 보기</em></a>';
    }).join('') + '</div></section>';
    h += '<section><h2>1단계 24차시</h2><p>중1 내용입니다. 한 차시는 30분쯤 걸립니다.</p>';
    ['수학', '과학', '사회', '읽기'].forEach(function (s) {
      h += '<h3>' + s + '</h3><div class="st-list">' + D.lessons.filter(function (l) { return l.subj === s; }).map(function (l) {
        var r = rec(l.n);
        return '<a class="st-row" href="#l' + l.n + '"><b>' + l.n + '</b><span>' + esc(l.ko) + '<small lang="en">' + esc(l.en) + '</small></span><em>' + (r ? r.right + ' / 8' : '') + '</em></a>';
      }).join('') + '</div>';
    });
    h += '</section><section><h2>중1 수학 용어 70개</h2><p>한국어와 영어를 짝지어 익힌 뒤, 영어 문장을 식으로 옮깁니다.</p><a class="btn btn-primary" href="#terms">용어 연습</a></section>' +
      '<p class="st-note">단계와 차시는 F2R의 공부 계획이며 시험 기관의 공식 기준이 아닙니다.' + (guest ? ' 로그인하지 않으면 기록은 이 기기에만 남고, 로그인하면 계정으로 옮겨집니다.' : '') + '</p>';
    put(h);
  }
  function levelName(lv) { return lv === 4 ? '3단계까지 넘었습니다' : lv + '단계에서 시작'; }

  // 단계 찾기: 도움말 없이 한 문항씩. 한 단계가 끝나면 이어 갈지 여기서 정한다.
  function level() {
    var marks = [], picks = [];
    function show(b, i) {
      var q = D.level[b].items[i], no = b * 5 + i + 1, sel = null;
      put('<p class="st-count">' + no + '번째 문항</p><section>' + (q.text ? '<p class="st-text" lang="en">' + esc(q.text) + '</p>' : '') + table(q.table) +
        '<p class="st-stem" lang="en">' + esc(q.stem) + '</p>' + q.ch.map(function (c, j) {
          return '<button type="button" class="st-c" data-j="' + j + '" aria-pressed="false"><b>' + 'ABCD'[j] + '</b><span lang="en">' + esc(c) + '</span></button>';
        }).join('') + '<button type="button" class="st-c st-idk" data-j="-1" aria-pressed="false">아직 모르겠습니다</button>' +
        '<button type="button" class="btn btn-primary st-next" disabled>다음</button></section>');
      var next = box.querySelector('.st-next');
      box.querySelectorAll('.st-c').forEach(function (e) {
        e.onclick = function () { sel = +e.dataset.j; box.querySelectorAll('.st-c').forEach(function (x) { x.setAttribute('aria-pressed', x === e); }); next.disabled = false; };
      });
      next.onclick = function () {
        (marks[b] = marks[b] || []).push(sel === q.ans); picks.push([b, i, sel]);
        if (i < 4) return show(b, i + 1);
        var at = placement(marks);
        if (!at) return show(b + 1, 0);
        state.level = at; state.levelUp = Date.now(); save(); result(at);
      };
    }
    function result(at) {
      var last = marks[marks.length - 1], read = last.slice(0, 3).filter(Boolean).length, math = last.slice(3).filter(Boolean).length;
      var h = '<section class="st-result"><h2>' + (at === 4 ? '3단계까지 넘었습니다' : at + '단계에서 시작하세요') + '</h2><p>마지막에 푼 단계에서 글 3문항 가운데 ' + read + '문항, 수학 2문항 가운데 ' + math + '문항을 맞혔습니다.</p>';
      if (at === 1) h += '<a class="btn btn-primary" href="#l1">1단계 1차시 열기</a>';
      else if (at === 4) h += '<p>SAT 실전 1회를 풀어 보세요. 해설을 누르면 한국어로 나옵니다.</p><a class="btn btn-primary" href="/testprep/sat">SAT 실전 보기</a>';
      else h += '<p>' + at + '단계 자료는 아직 만들고 있습니다. 그동안 1단계에서 모르는 용어가 있는지 확인해 보세요.</p><a class="btn btn-primary" href="#terms">용어 연습</a>';
      h += '</section><section><h2>푼 문항 다시 보기</h2>' + picks.map(function (p, k) {
        var q = D.level[p[0]].items[p[1]], ok = p[2] === q.ans;
        return '<details class="st-rev"><summary><b class="' + (ok ? 'ok' : 'no') + '">' + (ok ? '맞음' : '틀림') + '</b> ' + (k + 1) + '번 <span lang="en">' + esc(q.stem) + '</span></summary>' +
          (q.text ? '<p class="st-text" lang="en">' + esc(q.text) + '</p><p class="st-ko">' + esc(q.tko) + '</p>' : '') + table(q.table) + '<p class="st-ko">' + esc(q.sko) + '</p>' +
          q.ch.map(function (c, j) { return '<div class="st-c still' + (j === q.ans ? ' ok' : j === p[2] ? ' no' : '') + '"><b>' + 'ABCD'[j] + '</b><span lang="en">' + esc(c) + '</span></div><p class="st-w">' + esc(q.why[j]) + '</p>'; }).join('') + '</details>';
      }).join('') + '</section>' + back;
      put(h);
    }
    put(back + '<h1>내 단계 찾기</h1><section><ul class="st-ul"><li>영어 글 3문항과 수학 2문항이 한 단계입니다.</li><li>한 단계에서 4문항 넘게 맞히면 다음 단계로 이어지고, 그러지 못하면 그 단계에서 시작합니다.</li><li>모르는 문항은 찍지 말고 「아직 모르겠습니다」를 누르세요.</li><li>사전은 쓰지 않습니다. 시간은 재지 않습니다.</li></ul><button type="button" class="btn btn-primary" id="st-go">시작</button></section>');
    document.getElementById('st-go').onclick = function () { show(0, 0); };
  }

  function lessonPage(l) {
    var full = l.text.map(function (t) { return t[0]; }).join(' '), first = {};
    var h = back + '<h1>' + esc(l.ko) + '<span class="ko">1단계 ' + l.n + '차시 · <span lang="en">' + esc(l.en) + '</span></span></h1>';
    h += '<section><h2>1. 한국어로 떠올리기</h2>' + l.recall.map(function (r) { return '<p>' + esc(r) + '</p>'; }).join('') + '</section>';
    h += '<section><h2>2. 오늘의 용어</h2><table class="st-terms">' + l.terms.map(function (t) {
      return '<tr><td lang="en"><b>' + esc(t[0]) + '</b></td><td>' + esc(t[1]) + '<small>' + esc(t[2]) + '</small></td><td><button type="button" class="st-act" data-say="' + esc(t[0]) + '" aria-label="' + esc(t[0]) + ' 듣기">듣기</button></td></tr>';
    }).join('') + '</table></section>';
    h += '<section><h2>3. 쉬운 영어로 읽기</h2>' + (l.fig || '') + '<div class="st-text" lang="en">' + l.text.map(function (t) { return '<p>' + esc(t[0]) + '<span class="st-ko" lang="ko" hidden>' + esc(t[1]) + '</span></p>'; }).join('') + '</div>' +
      '<button type="button" class="st-act" data-ko>해석 보기</button> <button type="button" class="st-act" data-slow="1" data-say="' + esc(full) + '">천천히 듣기</button> <button type="button" class="st-act" data-say="' + esc(full) + '">보통으로 듣기</button></section>';
    h += '<section><h2>4. 문제 8개</h2><p>보기를 누르면 맞고 틀린 까닭이 나옵니다.</p>' + l.qs.map(function (q, i) {
      return '<div class="st-q" data-i="' + i + '"><p class="st-count">' + (i + 1) + ' · ' + q.kind + '</p>' + table(q.table) + '<p class="st-stem">' + esc(q.stem) + '</p>' +
        (q.ko ? '<button type="button" class="st-act" data-open>문제 해석</button><p class="st-ko" hidden>' + esc(q.ko) + '</p>' : '') +
        q.ch.map(function (c, j) { return '<button type="button" class="st-c" data-j="' + j + '"><b>' + 'ABCD'[j] + '</b><span>' + esc(c) + '</span></button><p class="st-w" hidden>' + esc(q.why[j]) + '</p>'; }).join('') + '</div>';
    }).join('') + '<p class="st-strong" id="st-score" role="status"></p></section>';
    h += '<section><h2>5. 영어 한 문장</h2><p>' + esc(l.say[0]) + '</p><p class="st-stem" lang="en">' + esc(l.say[1]) + '</p><button type="button" class="st-act" data-open>답 보기</button><p lang="en" hidden>' + esc(l.say[2]) + '</p></section>';
    h += '<section><h2>6. 다음에 이어지는 곳</h2><p>' + esc(l.link) + '</p></section>';
    var nx = lesson(l.n + 1);
    h += nx ? '<a class="btn btn-primary" href="#l' + nx.n + '">다음 차시: ' + esc(nx.ko) + '</a>' : '<a class="btn btn-primary" href="#level">내 단계 다시 찾기</a>';
    put(h);
    box.onclick = function (e) {
      var t = e.target.closest('button'); if (!t) return;
      if (t.dataset.say) speak(t.dataset.say, t.dataset.slow);
      if ('ko' in t.dataset) { var on = t.textContent === '해석 보기'; t.parentNode.querySelectorAll('.st-text .st-ko').forEach(function (x) { x.hidden = !on; }); t.textContent = on ? '해석 접기' : '해석 보기'; }
      if ('open' in t.dataset) t.nextElementSibling.hidden = !t.nextElementSibling.hidden;
      if (t.classList.contains('st-c')) {
        var i = +t.closest('.st-q').dataset.i, ok = +t.dataset.j === l.qs[i].ans;
        t.classList.add(ok ? 'ok' : 'no'); t.nextElementSibling.hidden = false;
        if (!(i in first)) {
          first[i] = ok;
          if (Object.keys(first).length === 8) {
            var right = Object.keys(first).filter(function (k) { return first[k]; }).length, old = rec(l.n);
            (state.done = state.done || {})[l.n] = { right: right, at: old ? old.at : Date.now(), seen: old ? old.seen : 0, up: Date.now() }; save();
            document.getElementById('st-score').textContent = '처음에 고른 답으로 8문항 가운데 ' + right + '문항을 맞혔습니다. 내일 이 차시의 용어가 다시 나옵니다.';
          }
        }
      }
    };
  }

  function quiz(title, list, done, home) {
    var right = 0;
    function show(i) {
      var q = list[i];
      put('<p><a class="st-back" href="' + home + '">그만하기</a></p><h1>' + esc(title) + '</h1><p class="st-count">' + (i + 1) + ' / ' + list.length + '</p><section><p class="st-stem">' + esc(q.stem) + '</p>' +
        q.ch.map(function (c, j) { return '<button type="button" class="st-c" data-j="' + j + '"><b>' + 'ABCD'[j] + '</b><span>' + esc(c) + '</span></button>'; }).join('') +
        '<p class="st-w" role="status" hidden></p><button type="button" class="btn btn-primary st-next" hidden>' + (i + 1 < list.length ? '다음' : '마치기') + '</button></section>');
      var bs = box.querySelectorAll('.st-c'), next = box.querySelector('.st-next'), w = box.querySelector('.st-w');
      bs.forEach(function (e) {
        e.onclick = function () {
          var j = +e.dataset.j; if (j === q.ans) right++;
          bs.forEach(function (x) { x.disabled = true; }); e.classList.add('no'); bs[q.ans].classList.remove('no'); bs[q.ans].classList.add('ok');
          w.textContent = q.why; w.hidden = false; next.hidden = false; next.focus();
        };
      });
      next.onclick = function () {
        if (i + 1 < list.length) return show(i + 1);
        if (done) done();
        put('<section class="st-result"><h2>' + list.length + '문항 가운데 ' + right + '문항을 맞혔습니다</h2><a class="btn btn-primary" href="' + home + '">돌아가기</a></section>');
      };
    }
    show(0);
  }
  function terms() {
    var names = Object.keys(D.terms.groups);
    put(back + '<h1>중1 수학 용어 70개</h1>' + names.map(function (g, k) {
      return '<section><h2>' + g + ' ' + D.terms.groups[g].length + '개</h2><details class="st-rev"><summary>용어 보기</summary><table class="st-terms">' + D.terms.groups[g].map(function (t) {
        return '<tr><td lang="en"><b>' + esc(t[0]) + '</b></td><td>' + esc(t[1]) + '<small>' + esc(t[2]) + '</small></td></tr>';
      }).join('') + '</table></details><div class="st-btns"><a class="btn btn-primary" href="#t' + k + 'en">한국어를 보고 영어 고르기</a><a class="btn btn-outline" href="#t' + k + 'eg">영어를 보고 예 고르기</a></div></section>';
    }).join('') + '<section><h2>영어 문장을 식으로</h2><p>14문항</p><a class="btn btn-primary" href="#twrite">풀기</a></section><section><h2>한국어 도움 없이 풀기</h2><p>14문항</p><a class="btn btn-primary" href="#tsolve">풀기</a></section>');
  }

  function route() {
    var h = root.location.hash.slice(1), m;
    box.onclick = null;
    if (root.speechSynthesis) root.speechSynthesis.cancel();
    if (h === 'level') return level();
    if (h === 'terms') return terms();
    if ((m = /^l(\d+)$/.exec(h)) && lesson(+m[1])) return lessonPage(lesson(+m[1]));
    if ((m = /^review(\d+)$/.exec(h)) && lesson(+m[1])) {
      var l = lesson(+m[1]);
      return quiz(l.ko + ' 용어 다시 보기', termQuiz(l.terms, 'en'), function () { var r = rec(l.n); if (due(r, Date.now())) { r.seen = (r.seen || 0) + 1; r.up = Date.now(); save(); } }, '#home');
    }
    if ((m = /^t(\d)(en|eg)$/.exec(h))) {
      var g = Object.keys(D.terms.groups)[+m[1]];
      if (g) return quiz(g, termQuiz(D.terms.groups[g], m[2]), null, '#terms');
    }
    if (h === 'twrite' || h === 'tsolve') {
      return quiz(h === 'twrite' ? '영어 문장을 식으로' : '한국어 도움 없이 풀기', shuffle(D.terms[h.slice(1)]).map(function (x) { return mix(x[0], x[1], x[2]); }), null, '#terms');
    }
    home();
  }
  document.addEventListener('DOMContentLoaded', function () { box = document.getElementById('st-app'); root.addEventListener('hashchange', route);
    fetch(URL, { credentials: 'same-origin' }).then(function (r) {
      if (r.status === 401) { guest = true; return {}; }
      if (!r.ok) throw new Error(String(r.status));
      return r.json();
    }).then(function (s) {
      var mine = guestState();
      state = merge(s, mine);
      if (!guest && (mine.level || mine.done)) save().then(function () { if (!unsaved) localStorage.removeItem(KEY); });
      route();
    })
      .catch(function () { box.innerHTML = '<p>기록을 불러오지 못했습니다.</p><button type="button" class="btn btn-primary" onclick="location.reload()">다시 열기</button>'; });
  });
})(typeof window !== 'undefined' ? window : globalThis);
