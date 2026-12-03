/* 홈 첫 화면 「앱을 켜서 코디와 대화하는」 화면 — docs/codi/HOME_APP_FEEL_SPEC_r1.md(2026-12-03).
   원장이 말 칩(또는 마이크)을 누르면 앱 안에서 장면이 돈다: 원장 말 → 코디 확인 카드 [응][아니요] → 완료 카드 + 퀘스트 증가
   → 그 기능 쇼츠를 앱 바로 아래에서 재생. 퀘스트 3개를 다 하면 레벨업 배너. 서버 호출 없음, 버튼으로만 진행.
   원장 지시(2026-12-03): 밝은 바탕, 「예시」라는 말은 쓰지 않음. */
(function (root) {
  'use strict';
  var POSE = { idle: '대기', input: '듣는 중', read: '자료 확인', work: '처리 중', write: '초안 작성', result: '완료', error: '취소' };
  var QUESTS = [
    { key: 'attend', name: '등원 기록' },
    { key: 'grade', name: '사진 채점' },
    { key: 'tuition', name: '12월 수납 확인' }
  ];
  var SCENES = {
    attend: { chip: '김민수 출석', voice: true, work: ['input', 'work'], title: '출결',
      body: '김○수(중2) 16:02 등원', ask: '기록할까요?', done: '출결 1건 기록', undo: '10분 안에 취소할 수 있어요',
      shortId: 'short-1', video: '/video/shorts/ep01-attend' },
    grade: { chip: '채점해 줘', photo: true, work: ['input', 'read', 'work'], title: '사진 채점',
      body: '34 / 40 · 틀린 문항 3·7·12·18·25·31', ask: '학생부에 저장할까요?', done: '학생부에 저장', undo: '10분 안에 취소할 수 있어요',
      shortId: 'short-2', video: '/video/shorts/ep02-photo-grading' },
    tuition: { chip: '12월 수강료 안 낸 학생?', work: ['input', 'read'], title: '수납',
      body: '12월 미납 3명 · 김○수 350,000원 납부 확인', ask: '납부로 기록할까요?', done: '수납 기록 · 장부에 자동 반영', undo: '10분 안에 취소할 수 있어요',
      shortId: 'short-8', video: '/video/shorts/ep08-tuition' }
  };
  var STEP_MS = 700;

  /** 퀘스트 진행 상태(순수 함수): done 집합으로 「0/1」 문자열과 레벨을 만든다. */
  function progress(done) {
    var count = QUESTS.filter(function (q) { return done.indexOf(q.key) >= 0; }).length;
    return {
      lines: QUESTS.map(function (q) { return q.name + ' ' + (done.indexOf(q.key) >= 0 ? 1 : 0) + '/1'; }),
      count: count,
      level: count === QUESTS.length ? 2 : 1,
      levelUp: count === QUESTS.length
    };
  }

  /** 장면의 몸짓 순서: 원장이 말하면 듣고, 장면마다 확인·처리한 뒤 초안을 쓴다. */
  function poses(key) {
    var s = SCENES[key];
    if (!s) throw new Error('unknown scene ' + key);
    return s.work.concat(['write']);
  }

  function poseSrc(pose, still) { return '/img/agents/codi/' + pose + (still ? '' : '-loop') + '.webp'; }

  function init(doc) {
    var app = doc.querySelector('[data-codi-app]');
    if (!app) return null;
    var win = doc.defaultView || {};
    var still = !!(win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    var $ = function (sel) { return app.querySelector(sel); };
    var img = $('[data-codi-pose]'), state = $('[data-codi-state]'), chat = $('[data-codi-chat]');
    var questList = $('[data-codi-quests]'), level = $('[data-codi-level]'), levelUp = $('[data-codi-levelup]');
    var player = $('[data-codi-player]');
    var done = [], busy = false, timers = [];

    function setPose(p) { img.src = poseSrc(p, still); state.textContent = POSE[p]; app.setAttribute('data-pose', p); }
    function renderQuests() {
      var pr = progress(done);
      questList.innerHTML = '';
      pr.lines.forEach(function (line, i) {
        var li = doc.createElement('li');
        li.textContent = line;
        if (done.indexOf(QUESTS[i].key) >= 0) li.className = 'is-done';
        questList.appendChild(li);
      });
      level.textContent = '학원장 Lv.' + pr.level;
      levelUp.hidden = !pr.levelUp;
      return pr;
    }
    function add(node) { chat.appendChild(node); chat.scrollTop = chat.scrollHeight; return node; }
    function bubble(cls, text) { var p = doc.createElement('p'); p.className = cls; p.textContent = text; return add(p); }
    function nextQuest() { var n = QUESTS.filter(function (q) { return done.indexOf(q.key) < 0; })[0]; return n ? n.key : null; }
    function closeShort() {
      if (!player) return;
      var v = player.querySelector('video');
      if (v.pause) v.pause();
      player.hidden = true;
      app.classList.remove('is-playing');
    }
    function playShort(s) {
      if (!player) return;
      var v = player.querySelector('video');
      var next = player.querySelector('[data-codi-next]');
      v.poster = s.video + '.jpg';
      v.src = s.video + '.mp4';
      next.hidden = true;
      player.hidden = false;
      app.classList.add('is-playing');
      v.onended = function () { next.hidden = false; next.textContent = nextQuest() ? '다음 퀘스트' : '닫기'; next.focus({ preventScroll: true }); };
      if (still) { next.hidden = false; next.textContent = nextQuest() ? '다음 퀘스트' : '닫기'; }
      else if (v.play) { var pr = v.play(); if (pr && pr.catch) pr.catch(function () {}); }
    }
    function finish(key, ok, card) {
      card.querySelectorAll('button').forEach(function (b) { b.disabled = true; });
      var s = SCENES[key];
      if (ok) {
        bubble('me', '응');
        setPose('result');
        var c = add(doc.createElement('div'));
        c.className = 'codi-app-done';
        c.innerHTML = '<b>✓ </b><span></span><small></small>';
        c.querySelector('span').textContent = s.done;
        c.querySelector('small').textContent = s.undo;
        if (done.indexOf(key) < 0) done.push(key);
        renderQuests();
        playShort(s);
      } else {
        bubble('me', '아니요');
        setPose('idle');
        bubble('codi', '취소했어요. 기록하지 않았어요.');
      }
      busy = false;
    }
    function run(key) {
      if (busy) return;
      busy = true;
      var s = SCENES[key];
      bubble('me' + (s.voice ? ' is-voice' : '') + (s.photo ? ' is-photo' : ''), s.chip);
      var steps = poses(key);
      var t = 0;
      steps.forEach(function (p) {
        var at = still ? 0 : t;
        timers.push(win.setTimeout(function () { setPose(p); }, at));
        t += STEP_MS;
      });
      timers.push(win.setTimeout(function () {
        var card = add(doc.createElement('div'));
        card.className = 'codi-app-card';
        card.innerHTML = '<b>F2R 코디 · <span data-t></span></b><p data-b></p><p class="ask" data-a></p>' +
          '<div class="codi-app-yn"><button type="button" class="yes">응</button><button type="button" class="no">아니요</button></div>';
        card.querySelector('[data-t]').textContent = s.title;
        card.querySelector('[data-b]').textContent = s.body;
        card.querySelector('[data-a]').textContent = s.ask;
        card.querySelector('.yes').addEventListener('click', function () { finish(key, true, card); });
        card.querySelector('.no').addEventListener('click', function () { finish(key, false, card); });
        if (!still) card.querySelector('.yes').focus({ preventScroll: true });
      }, still ? 0 : t));
    }
    app.querySelectorAll('[data-codi-say]').forEach(function (chip) {
      chip.addEventListener('click', function () { closeShort(); run(chip.getAttribute('data-codi-say')); });
    });
    var mic = $('[data-codi-mic]');
    if (mic) mic.addEventListener('click', function () { closeShort(); run(nextQuest() || 'attend'); });
    if (player) {
      player.querySelector('[data-codi-next]').addEventListener('click', function () { var n = nextQuest(); closeShort(); if (n) run(n); });
      player.querySelector('[data-codi-skip]').addEventListener('click', closeShort);
    }
    renderQuests();
    setPose('idle');
    return { run: run, done: done };
  }

  /** 소개 영상이 플레이리스트 첫 바퀴(클립 수만큼 ended)를 마쳤는지 */
  function firstLoopDone(endedCount, clipCount) { return endedCount >= Math.max(1, clipCount || 1); }

  function initGate(doc) {
    var section = doc.querySelector('[data-codi-gate]');
    if (!section) return null;
    var video = section.querySelector('[data-gate-promo] video');
    var on = section.querySelector('[data-codi-on]');
    var skip = section.querySelector('[data-codi-skip-intro]');
    var back = section.querySelector('[data-codi-back]');
    var clips = video ? (video.getAttribute('data-gate-playlist') || '').split(',').filter(Boolean).length : 0;
    var ended = 0;
    section.setAttribute('data-codi-mode', 'video');
    function toApp() {
      if (video && video.pause) video.pause();
      section.setAttribute('data-codi-mode', 'app');
      var first = section.querySelector('[data-codi-app] [data-codi-say]');
      if (first) first.focus({ preventScroll: true });
    }
    function toVideo() {
      section.setAttribute('data-codi-mode', 'video');
      if (video && video.play) { var pr = video.play(); if (pr && pr.catch) pr.catch(function () {}); }
    }
    if (video) video.addEventListener('ended', function () { ended += 1; if (firstLoopDone(ended, clips)) on.hidden = false; });
    on.addEventListener('click', function (e) { e.preventDefault(); toApp(); });
    skip.addEventListener('click', function (e) { e.preventDefault(); toApp(); });
    back.addEventListener('click', toVideo);
    return { toApp: toApp, toVideo: toVideo };
  }

  function boot(doc) { initGate(doc); init(doc); }

  var api = { POSE: POSE, QUESTS: QUESTS, SCENES: SCENES, progress: progress, poses: poses, poseSrc: poseSrc, init: init, initGate: initGate, firstLoopDone: firstLoopDone };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { boot(root.document); });
    else boot(root.document);
  }
})(typeof window !== 'undefined' ? window : this);
