/* F2R 홈(2026-12-28 원장 승인 시안): 지도가 3D 마을로 솟는 첫 화면, 과목 별 모으기, 코디와 보내는 하루, 중등 수학 단원 지도.
   3D(js/home_town, three r170)는 화면을 다 연 뒤에 받는다. 3D를 못 쓰는 기기에서는 멈춘 그림과 단추로 같은 일을 한다. */
(function (root) {
  'use strict';

  var MENU = {
    study: ['학습 자료', '무료 주간지부터 과목별 문제까지', [['예비 고1 주간지', '/study/w/1-1'], ['과목별 문제', '/learn'], ['수능 영어 해설', '/csat/2027-english']]],
    parent: ['학부모', '수업과 상담 안내', [['상담 전화와 수업 안내', '#parent'], ['교습소 블로그', 'https://blog.naver.com/apgujungeduholic']]],
    lecture: ['중등·고등 강의', '중등은 단원 지도로, 고등은 커리큘럼으로 찾습니다', [['고3 EBS 수능특강 자료', '#high'], ['고등 커리큘럼', '#high-plan'], ['중등 수학 단원 지도', '#lecture'], ['중학교 교과과정과 iBT 토플', '#middle-ibt'], ['고등학교 교과과정과 SAT·AP', '#high-sat-ap'], ['중등 강의 유튜브 재생목록', 'https://www.youtube.com/playlist?list=PLMzmJektNgUI']]],
    student: ['학생', '등원, 질문, 우리 학교 시험', [['학생 앱 시작하기', '/student'], ['학교별 영어 모의고사', '/naesintest'], ['가격 보기', '#price']]],
    teacher: ['원장님·선생님', '채점, 시험지, 출결과 장부', [['선생님 앱 시작하기', '/teacher'], ['하는 일 보기', '#coordinator'], ['가격 보기', '#price']]]
  };

  // [과목, 이름, 물음, 보기, 정답 자리, 풀이]
  var QUIZ = [
    ['math', '수학', '격자 도시에서 (2, 1)에 서 있습니다. 오른쪽으로 3칸 가면 어디일까요?', ['(5, 1)', '(2, 4)'], 0, '오른쪽으로 가면 x좌표만 커집니다.'],
    ['science', '과학', '우주인이 달에 가면 달라지는 것은 무엇일까요?', ['질량', '무게'], 1, '무게는 줄고, 질량은 그대로입니다.'],
    ['social', '사회', '덥고 습한 곳에서 집 바닥을 땅에서 띄운 까닭은 무엇일까요?', ['습기를 피하려고', '눈을 피하려고'], 0, '바람도 잘 통하고 벌레도 덜 들어옵니다.'],
    ['korean', '국어', '「조용하다」와 「조용히」 가운데 모양이 바뀌며 쓰이는 말은 무엇일까요?', ['조용히', '조용하다'], 1, '「조용하고」, 「조용한」처럼 바뀌는 형용사입니다.'],
    ['english', '영어', 'We have been friends ____ 2020.', ['since', 'for'], 0, '시작한 때 앞에는 since를 씁니다.']
  ];

  // 단원: [이름, 칸, 줄, 강의[제목, 유튜브 번호], 강의가 없을 때 적을 말]
  var UNITS = {
    a: ['소인수분해', 1, 2, [['소수, 거듭제곱, 소인수분해', 'Vw5Vm4kyyp0'], ['약수 표와 제곱인 수', 'FqKK5q0khxE'], ['최대공약수와 최소공배수', '2PRvc5zAq8Q']]],
    b: ['정수와 유리수', 1, 3, [['수직선과 절댓값, 크기 비교', 'vKJ2NQRyFOc'], ['화살표로 하는 덧셈과 뺄셈', 'TZNqObLHtNc'], ['곱셈의 부호', 'xpVyW94Np8M'], ['역수와 나눗셈', 'PekSyqGfRHQ'], ['섞인 계산의 순서', 'HFBq6XnNNiE']]],
    c: ['문자와 식', 1, 4, []],
    d: ['좌표평면과 그래프', 1, 5, []],
    f: ['부등식과 연립방정식', 2, 2, [['부등식과 그 성질', 'QwvLjERu3VQ'], ['일차부등식의 풀이', 'ShRp8AHsPQk'], ['해의 조건과 활용', 'THDvUG9YDwQ'], ['미지수가 2개인 일차방정식', 'tN9SH75HLOI'], ['연립방정식의 풀이', 'NyzRv6gFXYY'], ['해가 무수히 많거나 없을 때', 'xcdn76U2qGU'], ['연립방정식의 활용', '4rn5PkqCiJs']]],
    g: ['일차함수와 그래프', 2, 3, [['함수와 일차함수의 뜻', 'i10AaZYhK7A'], ['평행이동과 절편', 'fwyhm7jTWkE'], ['기울기', '4wRE4Py4lLs'], ['식 구하기', 'Tec7Ue6pJ4U'], ['일차함수의 활용', 'iC1FXCqoqa4']]],
    h: ['일차함수와 일차방정식', 2, 4, []],
    i: ['이차방정식', 3, 2, [], '중3'],
    j: ['이차함수', 3, 3, [], '중3'],
    k: ['직선의 방정식', 3, 4, [], '고1']
  };
  var LINKS = [['a', 'b'], ['b', 'c'], ['c', 'f'], ['c', 'g'], ['d', 'g'], ['f', 'h'], ['g', 'h'], ['f', 'i'], ['g', 'j'], ['h', 'k']];

  /** 이 단원보다 먼저 볼 단원과 다음에 이어지는 단원 */
  function around(id) {
    return {
      before: LINKS.filter(function (e) { return e[1] === id; }).map(function (e) { return e[0]; }),
      next: LINKS.filter(function (e) { return e[0] === id; }).map(function (e) { return e[1]; })
    };
  }

  /** 고른 답의 맞고 틀림과 보여 줄 말. 틀리면 답을 알려 주지 않고 다시 풀게 한다. */
  function mark(quiz, picked) {
    var ok = picked === quiz[4];
    return { ok: ok, say: ok ? '맞았습니다. ' + quiz[5] : '다시 생각해 보세요.' };
  }

  function stepAt(tops, line) {
    var n = 0;
    tops.forEach(function (t, i) { if (t < line) n = i; });
    return n;
  }

  function linkAttrs(href) { return 'href="' + href + '"' + (/^https:/.test(href) ? ' target="_blank" rel="noopener"' : ''); }

  function init(doc, load) {
    var win = doc.defaultView, api = null, toys = null, got = {};
    var $ = function (q) { return doc.querySelector(q); };
    var all = function (q, el) { return Array.prototype.slice.call((el || doc).querySelectorAll(q)); };
    var count = function () { return Object.keys(got).length; };

    // 건물 메뉴
    var box = $('#ft-town'), menu = $('#ft-menu'), flatBtn = $('#ft-flat'), hint = $('#ft-hint'), labels = {}, from = null, flat = false;
    all('.ft-label', box).forEach(function (b) { labels[b.dataset.place] = b; b.addEventListener('click', function () { open(b.dataset.place); }); });
    function open(id) {
      Object.keys(labels).forEach(function (k) { labels[k].setAttribute('aria-expanded', String(k === id)); });
      if (api) api.pick(id);
      hint.hidden = flatBtn.hidden = !!id || !api;
      menu.hidden = !id;
      if (!id) { if (from) from.focus({ preventScroll: true }); from = null; return; }
      from = labels[id];
      var m = MENU[id];
      menu.innerHTML = '<h2>' + m[0] + '</h2><p>' + m[1] + '</p><ul>' + m[2].map(function (l) { return '<li><a ' + linkAttrs(l[1]) + '>' + l[0] + '</a></li>'; }).join('') + '</ul><button type="button" aria-label="메뉴 닫기">×</button>';
      menu.querySelector('button').addEventListener('click', function () { open(null); });
      all('a[href^="#"]', menu).forEach(function (a) { a.addEventListener('click', function () { from = null; open(null); }); });
      menu.scrollIntoView({ block: 'nearest' });
    }
    doc.addEventListener('keydown', function (e) { if (e.key === 'Escape' && !menu.hidden) open(null); });
    flatBtn.addEventListener('click', function () { flat = !flat; if (api) api.flat(flat); flatBtn.textContent = flat ? '3D로 세우기' : '지도로 보기'; });

    // 과목 별 모으기
    var STAR = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 1.8l3.1 6.5 7.1.9-5.2 4.9 1.3 7.1L12 17.7l-6.3 3.5L7 14.1 1.8 9.2l7.1-.9z"/></svg>';
    function stars() {
      $('#ft-stars').innerHTML = QUIZ.map(function (q) { return STAR.replace('<svg', '<svg class="' + (got[q[0]] ? 'is-on' : '') + '"'); }).join('') + '<span>' + count() + ' / ' + QUIZ.length + '</span>';
      $('#ft-all').hidden = count() < QUIZ.length;
      if (api) api.stars(count());
    }
    $('#ft-cards').innerHTML = QUIZ.map(function (q) {
      return '<article class="ft-card" data-subject="' + q[0] + '"><canvas data-t="' + q[0] + '" data-img="/images/home/town/' + q[0] + '.webp" role="img" aria-label="' + q[1] + ' 그림"></canvas><h3>' + q[1] + '</h3><p class="ft-q"' + (q[0] === 'english' ? ' lang="en"' : '') + '>' + q[2] + '</p><div class="ft-a">'
        + q[3].map(function (x, i) { return '<button type="button" data-i="' + i + '">' + x + '</button>'; }).join('') + '</div><p class="ft-r" aria-live="polite"></p></article>';
    }).join('');
    QUIZ.forEach(function (q) {
      var card = $('.ft-card[data-subject="' + q[0] + '"]'), bs = all('.ft-a button', card);
      bs.forEach(function (b) {
        b.addEventListener('click', function () {
          var r = mark(q, Number(b.dataset.i));
          bs.forEach(function (x) { x.className = ''; });
          b.className = r.ok ? 'is-ok' : 'is-no';
          card.querySelector('.ft-r').textContent = r.say;
          if (!r.ok) return;
          var cv = card.querySelector('canvas');
          if (toys && cv) toys.win(cv);
          got[q[0]] = true;
          stars();
        });
      });
    });
    stars();

    // 하루: 읽는 자리에 맞춰 휴대폰 화면이 바뀐다
    var steps = all('.ft-step'), screens = all('.ft-screen');
    function day() {
      var n = stepAt(steps.map(function (s) { return s.getBoundingClientRect().top; }), win.innerHeight * (win.innerWidth > 800 ? .5 : .72));
      [steps, screens].forEach(function (l) { l.forEach(function (s, i) { s.classList.toggle('is-on', i === n); }); });
    }
    win.addEventListener('scroll', day, { passive: true });
    day();

    unitMap(doc, win, $('#ft-map'), $('#ft-unit'));

    // 3D는 맨 나중에. 못 쓰면 멈춘 그림으로 둔다.
    function still() {
      box.classList.add('is-still');
      hint.hidden = flatBtn.hidden = true;
    }
    function cardsStill() {
      all('.ft-deco').forEach(function (c) { c.remove(); });
      all('.ft-card canvas').forEach(function (c) { var i = doc.createElement('img'); i.src = c.dataset.img; i.alt = ''; i.loading = 'lazy'; c.replaceWith(i); });
    }
    function start() {
      var saver = win.navigator && win.navigator.connection && win.navigator.connection.saveData;
      if (saver) { still(); cardsStill(); return Promise.resolve(); }
      return load('/js/home_town/town.js').then(function (m) {
        api = m.startTown(box, labels, open);
        box.classList.add('is-3d');
        hint.hidden = flatBtn.hidden = !menu.hidden;
        api.stars(count());
      }).catch(still).then(function () {
        return doc.fonts && doc.fonts.load ? doc.fonts.load('800 40px NanumSquareRound', '가A').catch(function () {}) : null;
      }).then(function () { return load('/js/home_town/toys.js'); }).then(function (m) { toys = m.startToys(); }).catch(cardsStill);
    }
    return { start: start, open: open };
  }

  function unitMap(doc, win, map, panel) {
    var NS = 'http://www.w3.org/2000/svg', svg = doc.createElementNS(NS, 'svg'), cur = 'g', cells = {};
    svg.setAttribute('aria-hidden', 'true');
    map.appendChild(svg);
    ['중1', '중2', '중3·고1'].forEach(function (t) { var e = doc.createElement('b'); e.textContent = t; map.appendChild(e); });
    Object.keys(UNITS).forEach(function (id) {
      var u = UNITS[id], b = doc.createElement('button');
      b.type = 'button';
      b.innerHTML = u[0] + '<small>' + (u[3].length ? '강의 ' + u[3].length + '편' : u[4] || '준비 중') + '</small>';
      b.style.gridArea = u[2] + '/' + u[1];
      if (u[3].length) b.classList.add('is-open');
      b.addEventListener('click', function () { pick(id); });
      map.appendChild(b);
      cells[id] = b;
    });
    function lines() {
      var m = map.getBoundingClientRect();
      svg.innerHTML = LINKS.map(function (e) {
        var p = cells[e[0]].getBoundingClientRect(), q = cells[e[1]].getBoundingClientRect(), on = e.indexOf(cur) >= 0, down = UNITS[e[0]][1] === UNITS[e[1]][1];
        var x1 = (down ? (p.left + p.right) / 2 : p.right) - m.left, y1 = (down ? p.bottom : (p.top + p.bottom) / 2) - m.top;
        var x2 = (down ? (q.left + q.right) / 2 : q.left) - m.left, y2 = (down ? q.top : (q.top + q.bottom) / 2) - m.top, h = (x1 + x2) / 2;
        return '<path d="M' + x1 + ' ' + y1 + 'C' + (down ? x1 : h) + ' ' + y1 + ' ' + (down ? x2 : h) + ' ' + y2 + ' ' + x2 + ' ' + y2 + '" fill="none" stroke="' + (on ? '#27459f' : '#17223a55') + '" stroke-width="' + (on ? 5 : 2) + '" stroke-linecap="round"/>';
      }).join('');
    }
    function names(ids) { return ids.map(function (k) { return UNITS[k][0]; }).join(', '); }
    function pick(id) {
      cur = id;
      var a = around(id), u = UNITS[id];
      Object.keys(cells).forEach(function (k) {
        cells[k].classList.toggle('is-sel', k === id);
        cells[k].classList.toggle('is-near', a.before.indexOf(k) >= 0 || a.next.indexOf(k) >= 0);
        cells[k].setAttribute('aria-pressed', String(k === id));
      });
      lines();
      panel.innerHTML = '<div><h3>' + u[0] + '</h3><dl>' + (a.before.length ? '<div><dt>먼저 보면 좋은 단원</dt><dd>' + names(a.before) + '</dd></div>' : '') + (a.next.length ? '<div><dt>다음에 이어지는 단원</dt><dd>' + names(a.next) + '</dd></div>' : '') + '</dl></div>'
        + (u[3].length ? '<ul>' + u[3].map(function (l) { return '<li><a ' + linkAttrs('https://youtu.be/' + l[1]) + '>' + l[0] + '</a></li>'; }).join('') + '</ul>'
          : '<p>' + (u[4] ? '앞 단원이 어디로 이어지는지 보여 주는 자리입니다.' : '강의를 준비하고 있습니다. 올라오는 대로 여기에 나옵니다.') + '</p>');
    }
    if (win.ResizeObserver) new win.ResizeObserver(lines).observe(map);
    pick(cur);
  }

  var out = { MENU: MENU, QUIZ: QUIZ, UNITS: UNITS, LINKS: LINKS, around: around, mark: mark, stepAt: stepAt, init: init };
  if (typeof module !== 'undefined' && module.exports) { module.exports = out; return; }
  var doc = root.document;
  function boot() {
    var home = init(doc, function (u) { return import(u); });
    var go = function () { root.setTimeout(home.start, 200); };
    if (doc.readyState === 'complete') go(); else root.addEventListener('load', go);
  }
  if (doc.readyState === 'loading') doc.addEventListener('DOMContentLoaded', boot); else boot();
})(typeof window !== 'undefined' ? window : null);
