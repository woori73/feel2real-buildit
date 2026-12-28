/* F2R 홈 「원천기술 궤도」 (2026-12-04 원장 지시: 옆으로 긴 쇼츠 줄 대신 코디를 가운데 두고 번호가 원을 그리며 도는 구성).
 * - 바깥 궤도: 사용 설명서 퀘스트(템플릿에 있는 short-1, short-2 … 차례로, 13편 이상). 마지막 자리 = 차원연산으로 붙은 「새 업종」
 *   (2026-12-05 원장 지시: 비어 있던 「새 업종」 자리에 16 사업계획서코디를 넣음).
 * - 안쪽 고리: 테두리 5역할. 고른 퀘스트가 거치는 역할만 켜진다.
 * - 가운데 코디(동태밀도). 초록 선 = 사실이 기록으로 들어오는 통로, 노란 선 = 결과가 다음 일로 나가는 통로.
 * - 고르면 그 일이 맨 위로 돌아오고(기준축), 오른쪽(휴대폰은 아래) 칸에서 그 쇼츠가 재생된다.
 * - 쇼츠 카드(article)는 템플릿에 그대로 두고 옮겨 쓴다 → JS가 꺼져 있으면 예전 가로 줄이 그대로 보인다. */
(function (root) {
  'use strict';

  var ROLES = ['감지', '관계 파악', '조율', '보존', '재구성'];
  // 퀘스트별: t 짧은 이름, r 거치는 역할(순서), dd AI에 넘기는 것, i 사실 통로, o 결과 통로, nx 다음 일
  var QUESTS = {
    1: { t: '출결', r: [0, 1, 3], dd: '이름과 시각만', i: '등원 시각 → 출결 기록', o: '출결이 학생부에 쌓임', nx: 3 },
    2: { t: '채점', r: [0, 1, 3, 4], dd: '틀린 번호와 유형만', i: '틀린 번호·유형 → 학생부', o: '약점 정리 → 약점 문항', nx: 5 },
    3: { t: '기록', r: [3, 4], dd: '이번 달 기록만', i: '출결·채점·수업 기록', o: '상담용 학생부 화면', nx: 10 },
    4: { t: '직보', r: [0, 1, 4], dd: '평가 요소와 형식만', i: '기출 형식 · 시험 범위', o: '직보 → 학생 풀이', nx: 6 },
    5: { t: '약점', r: [3, 4], dd: '약한 유형만', i: '오답 기록', o: '약점 문항 → 테스트프렙', nx: 2 },
    6: { t: '적중', r: [1, 3], dd: '문항 대조 요약만', i: '실제 시험 대조 결과', o: '다음 시험 예상문제', nx: 4 },
    7: { t: '인강', r: [2, 4], dd: '콘티에 필요한 내용만', i: '원장님 승인', o: '인강 영상 → 학생', nx: 5 },
    8: { t: '결제', r: [0, 2, 3], dd: '금액과 날짜만', i: '납부 확인 → 수납 기록', o: '월 수납 → 장부', nx: 9 },
    9: { t: '장부', r: [0, 1, 3], dd: '거래 분류에 필요한 칸만', i: '카드·은행 거래', o: '손익 · 종합소득세 자료', nx: 8 },
    10: { t: '입시', r: [1, 4], dd: '공식 자료의 해당 부분만', i: '교육부 발표 · 모집요강', o: '학부모 상담 설명', nx: 11 },
    11: { t: '공지', r: [2, 4], dd: '날짜와 내용만', i: '휴원·보강 일정', o: '공지 문구 → 원장님이 전달', nx: 1 },
    12: { t: '시험장', r: [0, 1, 2], dd: '두 사진의 차이만', i: '사진 2장', o: '의심 위치 → 감독관이 판단', nx: 13 },
    13: { t: '학교', r: [1, 4, 3], dd: '형식과 범위만', i: '우리 학교 기출 형식', o: '문제지 초안 · 학생 기록', nx: 12 },
    14: { t: '지원', r: [0, 1, 4], dd: '업종·지역·자격 조건만', i: '기업마당 공식 공고', o: '준비 서류 정리 → 신청은 원장님이', nx: 9 },
    15: { t: '모의', r: [2, 0, 3, 4], dd: '학생·시험·마감일만', i: '제출 점수·틀린 문항 → 학생부', o: '약점 → 다음 할 일', nx: 5 },
    16: { t: '계획서', r: [0, 1, 4], dd: '양식 칸과 실적 숫자만', i: '공고 양식 · 학원 기록', o: '칸별 초안·검사 → 제출은 원장님이', nx: 14 }
  };
  var SCHOOL = [12, 13];
  // 원천기술 쇼츠(tech-short-0~6)와 궤도 그림의 자리
  var TECH = [
    { id: 0, name: '원천기술 한눈에', part: '궤도 전체', text: '코디가 일을 모으고, 기록하고, 다음 일로 돌려보내는 구조입니다.' },
    { id: 1, name: '동태밀도', part: '코디 둘레의 빛', text: '정보량과 변화율이 크고 잡음이 적은 자료만 골라 AI에 넘깁니다.' },
    { id: 2, name: '차원연산', part: '마지막 자리 「새 업종」 · 사업계획서', text: '7,000개 이상 차원으로 업종의 맥락을 학습해, 재개발 없이 새 업종을 궤도에 붙입니다. 학원 밖 일로 처음 붙은 자리가 사업계획서코디입니다.' },
    { id: 3, name: '기준축 · 복구축', part: '맨 위 자리', text: '궤도가 돌아도 고른 일은 늘 맨 위에서 시작합니다. 끊겨도 기록을 따라 제자리로 돌아옵니다.' },
    { id: 4, name: '테두리 5역할', part: '안쪽 고리', text: '감지 · 관계 파악 · 조율 · 보존 · 재구성의 다섯 역할로 일을 나눕니다.' },
    { id: 5, name: '두 통로', part: '초록 선 · 노란 선', text: '사실은 기록으로 남기고, 결과와 가능성은 다시 돌아와 다음 일에 쓰입니다.' },
    { id: 6, name: '설계도 A · B · C', part: '새 일터를 붙이는 순서', text: '이상적인 설계(A)와 현실의 기준(B)을 비교해 하나로 통합(C)합니다.' }
  ];
  /** k번째 자리의 각도(도). 0번이 맨 위, 시계 방향. rot = 궤도 회전, slots = 자리 수(퀘스트 + 새 업종) */
  function slotAngle(k, rot, slots) { return k * 360 / slots + rot; }

  /** k번째 자리를 맨 위로 올리는 회전값 — 지금 회전(cur)에서 가장 짧게 도는 쪽 */
  function turnTo(k, cur, slots) {
    var t = -k * 360 / slots;
    while (t - cur > 180) t -= 360;
    while (t - cur < -180) t += 360;
    return t;
  }

  /** n번 퀘스트의 다음 일 — 화면에 있는 퀘스트(count편)를 벗어나면 1편 */
  function nextOf(n, count) { var nx = QUESTS[n].nx; return QUESTS[nx] && nx <= (count || 99) && nx !== n ? nx : 1; }

  /** 노드 크기: 기본(휴대폰 46 · PC 64)에서 자리끼리 겹치지 않게 줄인다 */
  /** 카드 안 영상을 모두 멈추고 소리를 끈다(다른 편으로 넘어갈 때) */
  function stopVideos(card) {
    Array.prototype.forEach.call(card.querySelectorAll('video'), function (v) {
      if (v.pause) v.pause();
      v.muted = true;
    });
    var b = card.querySelector('[data-short-sound]');
    if (b) { b.setAttribute('aria-pressed', 'false'); b.textContent = '소리 켜기'; }
  }

  function nodeSize(W, slots) { return Math.round(Math.min(W < 520 ? 46 : 64, 2 * Math.PI * W * 0.41 / slots * 0.82)); }

  function setCover(node, src) { node.style.backgroundImage = 'url("' + src + '")'; }

  /** 접힌 칸 안이면 펼칠 때 한 번, 아니면 바로 한다(안 보이는 그림을 미리 받지 않게). */
  function whenOpen(node, run) {
    var fold = node.closest && node.closest('details');
    if (fold && !fold.open) fold.addEventListener('toggle', run, { once: true });
    else run();
  }

  function el(doc, tag, cls, text) {
    var e = doc.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  }

  function init(doc) {
    var host = doc.querySelector('[data-codi-orbit]');
    if (!host) return null;
    var win = doc.defaultView || {};
    var section = host.closest('section') || doc;
    var quests = [];
    for (var n = 1; QUESTS[n] && doc.getElementById('short-' + n); n++) quests.push(doc.getElementById('short-' + n));
    var Q = quests.length, SLOTS = Q, NEW = Q - 1; // 마지막 퀘스트 자리 = 차원연산 「새 업종」
    if (Q < 13) return null;
    var techs = TECH.map(function (t) { return doc.getElementById('tech-short-' + t.id); });
    var still = !!(win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    doc.documentElement.classList.add('has-codi-orbit');

    // 궤도 그림
    var stage = el(doc, 'div', 'f2r-orbit-stage');
    var ring = el(doc, 'div', 'f2r-orbit-ring');
    var svgNS = 'http://www.w3.org/2000/svg';
    var svg = doc.createElementNS(svgNS, 'svg');
    svg.setAttribute('aria-hidden', 'true');
    ring.appendChild(svg);
    var codi = el(doc, 'button', 'f2r-orbit-codi');
    codi.type = 'button';
    codi.setAttribute('aria-label', '원천기술 한눈에');
    codi.innerHTML = '<img src="/img/agents/codi/idle-loop.webp" alt="" width="128" height="128" loading="lazy">';
    ring.appendChild(codi);
    var nodes = [];
    for (var k = 0; k < SLOTS; k++) {
      var b = el(doc, 'button', 'f2r-orbit-node');
      b.type = 'button';
      var q = QUESTS[k + 1], v = quests[k].querySelector('video');
        var poster = v && (v.getAttribute('poster') || v.getAttribute('data-fold-poster'));
      if (poster) whenOpen(host, setCover.bind(null, b, poster));
      else b.appendChild(el(doc, 'i', '', q.t)); // 영상이 아직 없는 칸은 짧은 이름
      if (SCHOOL.indexOf(k + 1) >= 0) b.classList.add('is-school');
      if (k === NEW) b.classList.add('is-new');
      b.setAttribute('aria-label', (quests[k].querySelector('header span') || {}).textContent || ('퀘스트 ' + (k + 1)));
      b.appendChild(el(doc, 'b', '', String(k + 1)));
      b.appendChild(el(doc, 'span', '', q.t));
      ring.appendChild(b);
      nodes.push(b);
    }
    var ctrl = el(doc, 'div', 'f2r-orbit-ctrl');
    var prev = el(doc, 'button', '', '이전'), play = el(doc, 'button', '', '자동 돌기'), next = el(doc, 'button', '', '다음');
    [prev, play, next].forEach(function (x) { x.type = 'button'; ctrl.appendChild(x); });
    stage.appendChild(ring);
    stage.appendChild(ctrl);

    // 설명 칸: 쇼츠 카드 + 원천기술 설명
    var panel = el(doc, 'div', 'f2r-orbit-panel');
    var slot = el(doc, 'div', 'f2r-orbit-slot');
    var info = el(doc, 'div', 'f2r-orbit-info');
    info.setAttribute('aria-live', 'polite');
    panel.appendChild(slot);
    panel.appendChild(info);

    // 원천기술 범례(누르면 그 원천기술 쇼츠)
    var key = el(doc, 'ul', 'f2r-orbit-key');
    TECH.forEach(function (t) {
      var li = el(doc, 'li');
      var kb = el(doc, 'button');
      kb.type = 'button';
      kb.appendChild(el(doc, 'b', '', t.name));
      kb.appendChild(el(doc, 'small', '', t.part));
      kb.addEventListener('click', function () { stop(); showTech(t.id); });
      li.appendChild(kb);
      key.appendChild(li);
    });

    host.appendChild(stage);
    host.appendChild(panel);
    host.appendChild(key);
    section.classList.add('is-orbit');

    var rot = 0, target = 0, sel = 0, tech = -1, R = 0, W = 0, shown = null, homeMark = null, timer = null, visible = false;

    function place(card) {
      if (shown === card) return;
      // 이전 편은 제자리로 돌려보내면서 멈춘다 — DOM을 옮기기만 하면 재생·소리가 계속된다(2026-12-04 원장 제보 버그)
      if (shown) stopVideos(shown);
      if (shown && homeMark) homeMark.parentNode.insertBefore(shown, homeMark.nextSibling);
      if (homeMark && homeMark.parentNode) homeMark.parentNode.removeChild(homeMark);
      homeMark = null; shown = null;
      if (!card) return;
      homeMark = doc.createComment('orbit');
      card.parentNode.insertBefore(homeMark, card);
      slot.appendChild(card);
      shown = card;
    }

    function arc(r, a0, a1, c) {
      function p(a) { var t = (a - 90) * Math.PI / 180; return (c + Math.cos(t) * r).toFixed(1) + ' ' + (c + Math.sin(t) * r).toFixed(1); }
      return 'M' + p(a0) + ' A' + r.toFixed(1) + ' ' + r.toFixed(1) + ' 0 0 1 ' + p(a1);
    }
    function pos(k, r) { var t = (slotAngle(k, rot, SLOTS) - 90) * Math.PI / 180; return [W / 2 + Math.cos(t) * r, W / 2 + Math.sin(t) * r]; }

    function draw() {
      W = ring.clientWidth;
      if (!W) return;
      var s = nodeSize(W, SLOTS), c = W / 2, r2 = W * 0.25;
      R = W * 0.41;
      ring.style.setProperty('--node', s + 'px');
      ring.classList.toggle('is-small', W < 520);
      nodes.forEach(function (b, k) {
        var p = pos(k, R);
        b.style.transform = 'translate(' + p[0].toFixed(1) + 'px,' + p[1].toFixed(1) + 'px)';
        b.classList.toggle('is-on', tech < 0 ? k === sel : (tech === 2 && k === NEW));
      });
      var on = tech < 0 && sel < Q ? QUESTS[sel + 1].r : (tech === 4 ? [0, 1, 2, 3, 4] : []);
      var h = '<circle class="f2r-orbit-path" cx="' + c + '" cy="' + c + '" r="' + R.toFixed(1) + '"/>';
      ROLES.forEach(function (name, i) {
        var m = (i * 72 + 36 - 90) * Math.PI / 180;
        h += '<g class="f2r-orbit-role' + (on.indexOf(i) >= 0 ? ' is-on' : '') + '"><path d="' + arc(r2, i * 72 + 6, i * 72 + 66, c) + '"/>' +
          '<text x="' + (c + Math.cos(m) * r2).toFixed(1) + '" y="' + (c + Math.sin(m) * r2).toFixed(1) + '">' + name + '</text></g>';
      });
      if (tech < 0 && sel < Q || tech === 5) {
        var k0 = tech === 5 ? 1 : sel, nk = nextOf(k0 + 1, Q) - 1;
        var a = pos(k0, R - s / 2 - 4), b2 = pos(nk, R - s / 2 - 4);
        h += '<path class="f2r-orbit-flow is-in" d="M' + a[0].toFixed(1) + ' ' + a[1].toFixed(1) + ' L' + c + ' ' + (c - W * 0.12).toFixed(1) + '"/>';
        h += '<path class="f2r-orbit-flow is-out" d="M' + c + ' ' + (c + W * 0.12).toFixed(1) + ' Q' + c + ' ' + (c + W * 0.3).toFixed(1) + ' ' + b2[0].toFixed(1) + ' ' + b2[1].toFixed(1) + '"/>';
      }
      svg.setAttribute('viewBox', '0 0 ' + W + ' ' + W);
      svg.innerHTML = h;
      ring.classList.toggle('is-glow', tech === 1 || tech === 0);
    }

    function spin() {
      var d = target - rot;
      if (still || Math.abs(d) < 0.3) { rot = target; draw(); return; }
      rot += d * 0.12;
      draw();
      win.requestAnimationFrame(spin);
    }

    function row(label, value, cls) {
      var d = el(doc, 'div', cls);
      d.appendChild(el(doc, 'dt', '', label));
      d.appendChild(el(doc, 'dd', '', value));
      return d;
    }

    function pick(k) {
      sel = (k + Q) % Q; tech = -1;
      target = turnTo(sel, rot, SLOTS);
      var q = QUESTS[sel + 1], card = quests[sel];
      place(card);
      info.textContent = '';
      info.appendChild(el(doc, 'h3', '', (card.querySelector('header span') || {}).textContent || ''));
      info.appendChild(el(doc, 'p', 'f2r-orbit-foot', (card.querySelector('footer') || {}).textContent || ''));
      info.appendChild(el(doc, 'h4', '', '거치는 테두리 역할'));
      var ul = el(doc, 'ul', 'f2r-orbit-roles');
      q.r.forEach(function (i, j) { ul.appendChild(el(doc, 'li', 'is-on', (j + 1) + ' ' + ROLES[i])); });
      ROLES.forEach(function (name, i) { if (q.r.indexOf(i) < 0) ul.appendChild(el(doc, 'li', '', name)); });
      info.appendChild(ul);
      var dl = el(doc, 'dl', 'f2r-orbit-ways');
      dl.appendChild(row('동태밀도', 'AI에 넘기는 것: ' + q.dd, ''));
      dl.appendChild(row('사실 →', q.i, 'is-in'));
      dl.appendChild(row('결과 →', q.o, 'is-out'));
      info.appendChild(dl);
      var nx = nextOf(sel + 1, Q);
      var go = el(doc, 'button', 'f2r-orbit-next', '다음 일: ' + ((quests[nx - 1].querySelector('header span') || {}).textContent || ''));
      go.type = 'button';
      go.addEventListener('click', function () { stop(); pick(nx - 1); });
      info.appendChild(go);
      spin();
    }

    function showTech(id) {
      var t = TECH[id];
      tech = id;
      if (id === 2) target = turnTo(NEW, rot, SLOTS);
      place(techs[id]);
      info.textContent = '';
      info.appendChild(el(doc, 'h3', '', '원천기술 · ' + t.name));
      info.appendChild(el(doc, 'p', 'f2r-orbit-foot', '궤도에서: ' + t.part));
      info.appendChild(el(doc, 'p', '', t.text));
      var back = el(doc, 'button', 'f2r-orbit-next', '퀘스트로 돌아가기: ' + ((quests[sel].querySelector('header span') || {}).textContent || ''));
      back.type = 'button';
      back.addEventListener('click', function () { stop(); pick(sel); });
      info.appendChild(back);
      spin();
    }

    function start() {
      if (still) return;
      clearInterval(timer);
      play.textContent = '자동 돌기 멈춤';
      play.setAttribute('aria-pressed', 'true');
      timer = setInterval(function () { if (visible) pick(tech < 0 ? sel + 1 : sel); }, 7000);
    }
    function stop() {
      clearInterval(timer); timer = null;
      play.textContent = '자동 돌기';
      play.setAttribute('aria-pressed', 'false');
    }

    nodes.forEach(function (b, k) { b.addEventListener('click', function () { stop(); pick(k); }); });
    codi.addEventListener('click', function () { stop(); showTech(0); });
    svg.addEventListener('click', function () { stop(); showTech(4); });
    prev.addEventListener('click', function () { stop(); pick(sel - 1); });
    next.addEventListener('click', function () { stop(); pick(sel + 1); });
    play.addEventListener('click', function () { if (timer) stop(); else start(); });
    ring.addEventListener('keydown', function (e) {
      if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return;
      e.preventDefault(); stop();
      pick(sel + (e.key === 'ArrowRight' ? 1 : -1));
      nodes[sel].focus();
    });
    // 예전 순서 목록·주소(#short-5 등)로 들어오면 그 퀘스트를 고른다
    function fromHash() {
      var m = /^#short-(\d+)$/.exec(win.location ? win.location.hash : '');
      if (m && +m[1] >= 1 && +m[1] <= Q) { stop(); pick(+m[1] - 1); }
    }
    if (win.addEventListener) {
      win.addEventListener('hashchange', fromHash);
      win.addEventListener('resize', draw);
    }
    if (win.IntersectionObserver) {
      new win.IntersectionObserver(function (es) { visible = es[0].isIntersecting; }, { threshold: 0.3 }).observe(stage);
    } else visible = true;
    pick(0);
    fromHash();
    if (timer === null) start();
    return { pick: pick, showTech: showTech, state: function () { return { sel: sel, tech: tech, target: target, shown: shown }; } };
  }

  var api = { ROLES: ROLES, QUESTS: QUESTS, TECH: TECH, SCHOOL: SCHOOL, slotAngle: slotAngle, turnTo: turnTo, nextOf: nextOf, nodeSize: nodeSize, stopVideos: stopVideos, whenOpen: whenOpen, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : null);
