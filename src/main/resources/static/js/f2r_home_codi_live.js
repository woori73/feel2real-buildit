/* 홈 첫 화면 「살아 있는 코디」(2026-12-03 원장 지시: Studio의 코디 영상처럼, 코디를 열어 쓰는 느낌으로).
   일을 고르면 말이 들어오고, 코디가 몸짓(듣는 중 → 처리 중 → 초안 작성 → 완료)을 바꾸며 초안 카드를 띄운다.
   「승인」을 누르면 완료. 움직임 줄이기 설정이면 마지막 화면만 보여 준다. 장면 문구는 아래 쇼츠와 같은 내용. */
(function (root) {
  'use strict';
  var POSE = { idle: '대기', input: '듣는 중', read: '자료 확인', work: '처리 중', write: '초안 작성', result: '완료' };
  var SCENES = {
    attend: { label: '출결', say: '지오 등원, 서윤이는 오늘 결석이래', voice: true, steps: ['input', 'work', 'write'],
      draft: '김지○(중2) 16:02 등원 · 박서○(중3) 결석', ask: '기록할까요?', done: '출결 2건을 기록했어요.' },
    grade: { label: '사진 채점', say: '지오 단원평가 채점해 줘', photo: true, steps: ['input', 'read', 'work', 'write'],
      draft: '34 / 40 · 틀린 문항 3·7·12·18·25·31', ask: '학생부에 저장할까요?', done: '학생부에 저장했어요.' },
    notice: { label: '학부모 안내', say: '다음 주 수요일 휴원, 금요일 보강 공지 써 줘', voice: true, steps: ['input', 'write'],
      draft: '12월 9일(수) 휴원 · 보강은 11일(금) 같은 시간', ask: '공유 링크를 만들까요?', done: '공유 링크를 만들었어요.' },
    ledger: { label: '장부', say: '11월 장부 정리해 줘', steps: ['input', 'read', 'work', 'write'],
      draft: '카드·은행 거래를 수입·지출로 나눴어요', ask: '장부에 넣을까요?', done: '11월 장부에 넣었어요.' }
  };
  var ORDER = ['attend', 'grade', 'notice', 'ledger'];
  var STEP_MS = 900;

  /** 장면 하나의 시간표: [{at, pose, show}] — show: 'say' | 'draft' | 'done' */
  function timeline(key) {
    var s = SCENES[key];
    if (!s) throw new Error('unknown scene ' + key);
    var out = [{ at: 0, pose: 'idle', show: null }, { at: 400, pose: 'input', show: 'say' }];
    var t = 400;
    s.steps.slice(1).forEach(function (p) { t += STEP_MS; out.push({ at: t, pose: p, show: null }); });
    t += STEP_MS; out.push({ at: t, pose: 'write', show: 'draft' });
    return out;
  }

  function poseSrc(pose, still) { return '/img/agents/codi/' + pose + (still ? '' : '-loop') + '.webp'; }

  function init(doc) {
    var box = doc.querySelector('[data-codi-live]');
    if (!box) return null;
    var win = doc.defaultView || {};
    var still = !!(win.matchMedia && win.matchMedia('(prefers-reduced-motion: reduce)').matches);
    var img = box.querySelector('[data-codi-pose]');
    var state = box.querySelector('[data-codi-state]');
    var say = box.querySelector('[data-codi-say]');
    var draft = box.querySelector('[data-codi-draft]');
    var input = box.querySelector('[data-codi-input]');
    var chips = Array.prototype.slice.call(box.querySelectorAll('[data-codi-scene]'));
    var timers = [];
    var current = null;
    var auto = true;

    function clear() { timers.forEach(function (id) { win.clearTimeout(id); }); timers = []; }
    function setPose(p) {
      img.src = poseSrc(p, still);
      state.textContent = POSE[p];
      box.setAttribute('data-pose', p);
    }
    function render(key, step) {
      var s = SCENES[key];
      if (step.show === 'say') {
        say.hidden = false;
        say.className = 'codi-live-say' + (s.voice ? ' is-voice' : '') + (s.photo ? ' is-photo' : '');
        say.querySelector('span').textContent = s.say;
        input.textContent = s.voice ? '말하는 중…' : (s.photo ? '사진 1장' : s.say);
      }
      if (step.show === 'draft') {
        draft.hidden = false;
        draft.querySelector('[data-codi-draft-text]').textContent = s.draft;
        draft.querySelector('[data-codi-ask]').textContent = s.ask;
        draft.querySelector('[data-codi-done]').hidden = true;
        draft.querySelector('[data-codi-approve]').hidden = false;
        input.textContent = '메시지';
      }
      setPose(step.pose);
    }
    function approve() {
      if (!current) return;
      clear();
      setPose('result');
      draft.querySelector('[data-codi-approve]').hidden = true;
      var done = draft.querySelector('[data-codi-done]');
      done.textContent = SCENES[current].done;
      done.hidden = false;
      if (auto) timers.push(win.setTimeout(function () { play(ORDER[(ORDER.indexOf(current) + 1) % ORDER.length]); }, 2600));
    }
    function play(key) {
      clear();
      current = key;
      chips.forEach(function (c) { c.setAttribute('aria-pressed', String(c.getAttribute('data-codi-scene') === key)); });
      say.hidden = true; draft.hidden = true;
      var tl = timeline(key);
      if (still) { tl.forEach(function (st) { render(key, st); }); return; }
      tl.forEach(function (st) { timers.push(win.setTimeout(function () { render(key, st); }, st.at)); });
      if (auto) timers.push(win.setTimeout(approve, tl[tl.length - 1].at + 1800));
    }
    chips.forEach(function (c) { c.addEventListener('click', function () { auto = false; play(c.getAttribute('data-codi-scene')); }); });
    box.querySelector('[data-codi-approve]').addEventListener('click', function () { auto = false; approve(); });
    play(ORDER[0]);
    return { play: play, approve: approve, stop: clear };
  }

  var api = { SCENES: SCENES, ORDER: ORDER, POSE: POSE, timeline: timeline, poseSrc: poseSrc, init: init };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else if (root && root.document) {
    if (root.document.readyState === 'loading') root.document.addEventListener('DOMContentLoaded', function () { init(root.document); });
    else init(root.document);
  }
})(typeof window !== 'undefined' ? window : this);
