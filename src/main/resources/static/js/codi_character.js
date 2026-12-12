// 코디 얼굴(원장 2026-12-12): 대화 화면 위쪽 가운데의 큰 원형 영상과 「코디」 이름표.
// 처음 열 때 인사(hello) 뒤 9가지 모습(대기·듣는 중·생각 중·답 쓰는 중·작업 중·휴대폰 조작 중·다시 시도·오류·완료)은
// /video/codi/character/manifest.json 이 정한다. 영상이 없는 모습은 대기(idle)로 보인다.
// 다른 스크립트는 CodiCharacter.set('phone') 또는 window 의 'codi-character' 이벤트로 모습만 바꾼다.
(function (root) {
  'use strict';
  const BASE = '/video/codi/character/';
  const STATES = Object.freeze(['hello', 'idle', 'input', 'read', 'write', 'work', 'phone', 'repair', 'error', 'result']);
  // 처음 설계한 이름도 받는다(승인 카드는 완료 모습).
  const ALIASES = Object.freeze({ listening: 'input', thinking: 'read', working: 'work', done: 'result', approval: 'result', sorry: 'error', sleep: 'idle' });
  const FALLBACK = 'idle';
  // 기존 몸짓 이벤트(codi-work-pose · codi-voice-pose)의 이름이 곧 모습 이름이다. 대화 내용은 이벤트에 싣지 않는다.
  const POSES = Object.freeze(['idle', 'input', 'read', 'write', 'work', 'result', 'error']);
  const COMPACT_AT = 48;   // 대화를 이만큼 내리면 얼굴을 작게
  const BACK_MS = 5000;    // 인사·완료·오류 한 바퀴(5초) 뒤 대기로

  // 모습 이름 정리: 별칭은 바꾸고 모르는 이름은 null.
  function normalize(state) {
    if (typeof state !== 'string') return null;
    if (STATES.includes(state)) return state;
    return Object.hasOwn(ALIASES, state) ? ALIASES[state] : null;
  }
  function known(state) { return STATES.includes(state); }

  // 모습 → 파일. 목록에 없거나 아직 영상이 없으면 fallback(대기). fallback 마저 없으면 null.
  function resolve(manifest, state) {
    const states = manifest && typeof manifest.states === 'object' ? manifest.states : {};
    const fallback = typeof manifest?.fallback === 'string' ? manifest.fallback : FALLBACK;
    const pick = name => (typeof states[name]?.file === 'string' && /^[a-z0-9-]+$/.test(states[name].file) ? states[name].file : null);
    const own = known(state) ? pick(state) : null;
    const file = own || pick(fallback);
    if (!file) return null;
    return { state: own ? state : fallback, file, poster: BASE + file + '-480.webp',
      webm: BASE + file + '-480.webm', mp4: BASE + file + '-480.mp4' };
  }

  // 동작 줄이기·숨은 화면에서는 멈춘 그림(poster)만.
  function shouldPlay(env) { return Boolean(env) && !env.reducedMotion && !env.hidden; }

  function source(entry, canWebm) { return entry ? (canWebm ? entry.webm : entry.mp4) : ''; }

  // 대화를 내렸는지(작은 얼굴). 한번 작아지면 맨 위로 올리고, 그때도 내릴 거리가 남아 있을 때만 다시 커진다.
  // (작아지면서 대화 칸이 넓어져 저절로 맨 위가 되는 경우 다시 커졌다 작아졌다 하지 않게)
  function nextScrolled(prev, view) {
    const top = Number(view?.scrollTop) || 0, overflow = Number(view?.overflow) || 0;
    if (!prev) return top > COMPACT_AT;
    return !(top <= 2 && overflow > 0);
  }

  // 빈 대화 = 무대(가장 크게), 대화 중 = 머리(크게), 내렸거나 키보드로 화면이 낮아지면 = 작게(88px — 원장 2026-12-12: 48px은 너무 작았다).
  // 전화(음성 대화) 중에는 통화 내내 크게(call): 빈 대화면 무대 그대로.
  function sizeFor(view) {
    if (view?.call) return view.empty ? 'stage' : 'call';
    if (view?.short) return 'compact';
    if (view?.empty) return 'stage';
    return view?.scrolled ? 'compact' : 'head';
  }

  // 지금 코디가 말하는 중인가(작은 얼굴을 잠깐 키운다): 답 글자가 들어오는 중(write)·답 읽기(소리)·통화에서 말하는 중.
  function speaking(ctx) {
    return Boolean(ctx) && (ctx.state === 'write' || Boolean(ctx.reading) || ctx.call === 'speaking');
  }

  // 통화 상태 이벤트 값 정리: 듣는 중·생각 중·말하는 중만 통화로 보고 나머지는 끝(idle).
  function callState(value) {
    return ['listening', 'thinking', 'speaking'].includes(value) ? value : 'idle';
  }

  // 몸짓 이벤트 이름 → 모습. 모르는 값은 null(무시).
  function fromPose(pose) { return POSES.includes(pose) ? pose : null; }

  // 다음 모습 고르기(대화 상태 규칙).
  // - 처음 인사·승인 카드(완료)는 잠깐 오는 「대기」 몸짓에 끊기지 않는다(입력·작업은 끊는다).
  // - 다시 시도 중에는 생각·작업 몸짓이 와도 다시 시도 모습을 지킨다(답·오류가 오면 끝).
  // - 답이 왔는데 승인 카드가 떠 있으면 완료 모습.
  function decide(current, next, ctx) {
    const want = normalize(next);
    if (!want) return null;
    if (want === 'idle' && current === 'hello') return current;
    if (want === 'idle' && ctx?.waiting) return 'result';
    if (current === 'repair' && (want === 'read' || want === 'work')) return current;
    return want;
  }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { STATES, BASE, normalize, resolve, shouldPlay, source, nextScrolled, sizeFor, speaking, callState, fromPose, decide };
  }
  if (!root || !root.document) return;

  const doc = root.document;
  const face = doc.getElementById('codiFace');
  const video = doc.getElementById('codiFaceVideo');
  if (!face || !video) return;
  const app = doc.getElementById('codiChat');
  const log = doc.getElementById('codiWorkLog');
  const reduce = root.matchMedia ? root.matchMedia('(prefers-reduced-motion: reduce)') : { matches: false, addEventListener() {} };
  const canWebm = Boolean(video.canPlayType && video.canPlayType('video/webm; codecs="vp9"'));
  let manifest = { fallback: FALLBACK, states: Object.fromEntries(STATES.map(name => [name, { file: name }])) };
  let state = 'hello', entry = resolve(manifest, state), started = false, scrolled = false, frame = 0, backTimer = 0;
  let call = 'idle', reading = false;

  video.muted = true; video.defaultMuted = true; video.loop = true; video.playsInline = true;

  function env() { return { reducedMotion: reduce.matches, hidden: doc.hidden }; }

  function show() {
    const want = resolve(manifest, state);
    if (!want) return;
    face.dataset.state = state;
    face.dataset.file = want.file;
    if (video.getAttribute('poster') !== want.poster) video.setAttribute('poster', want.poster);
    const play = started && shouldPlay(env());
    const src = play ? source(want, canWebm) : '';
    if (!play) {
      if (video.getAttribute('src')) { video.pause(); video.removeAttribute('src'); video.load(); }
      entry = want; return;
    }
    if (video.getAttribute('src') !== src) { video.setAttribute('src', src); entry = want; }
    const attempt = video.play();
    if (attempt && typeof attempt.catch === 'function') attempt.catch(() => {
      // 자동 재생이 막히면 그림으로 두고, 첫 손짓에 다시 튼다.
      doc.addEventListener('pointerdown', () => { if (shouldPlay(env())) video.play()?.catch?.(() => {}); }, { once: true, passive: true });
    });
  }

  // webm 을 못 읽으면 mp4, 그것도 안 되면 대기 영상으로.
  video.addEventListener('error', () => {
    const src = video.getAttribute('src') || '';
    if (entry && src === entry.webm) { video.setAttribute('src', entry.mp4); video.play()?.catch?.(() => {}); return; }
    if (state !== FALLBACK && entry && src === entry.mp4) { set(FALLBACK); return; }
    video.removeAttribute('src');
  });

  function restartTimers() {
    clearTimeout(backTimer); backTimer = 0;
    if (state === 'hello' || state === 'error' || (state === 'result' && !waiting())) backTimer = setTimeout(() => apply(waiting() ? 'result' : 'idle'), BACK_MS);
  }
  function apply(next) {
    const changed = next !== state;
    state = next;
    if (changed) { show(); schedule(); }
    restartTimers();
  }

  function set(next) {
    const want = decide(state, next, { waiting: waiting() });
    if (!want) return false;
    apply(want);
    return true;
  }

  // 다른 스크립트가 직접 정한 모습은 규칙 없이 그대로(이름만 정리).
  function choose(next) {
    const want = normalize(next);
    if (!want) return false;
    apply(want);
    return true;
  }

  // 마지막 대화 묶음에 승인 단추가 있으면(승인 기다림) 완료 모습을 지킨다.
  function waiting() {
    const turns = log ? log.querySelectorAll('.codi-turn') : [];
    const last = turns.length ? turns[turns.length - 1] : log;
    return Boolean(last?.querySelector('[data-action="APPROVE"]:not([disabled])'));
  }

  function measure() {
    frame = 0;
    if (!log) return;
    const empty = !log.querySelector('.codi-question, .codi-turn');
    if (empty) scrolled = false;
    else scrolled = nextScrolled(scrolled, { scrollTop: log.scrollTop, overflow: log.scrollHeight - log.clientHeight });
    const short = (app?.clientHeight || root.innerHeight || 0) < 560;
    const size = sizeFor({ empty, scrolled, short, call: call !== 'idle' });
    if (face.dataset.size !== size) {
      // 대화를 내리고 올릴 때(머리 ↔ 작게)·통화 시작·끝만 부드럽게. 첫 말·새 대화로 무대가 바뀔 때는 바로 바꿔 대화 줄이 흔들리지 않게.
      face.dataset.animate = face.dataset.size !== 'stage' && size !== 'stage' ? 'on' : '';
      face.dataset.size = size;
    }
    // 말하는 동안 작은 얼굴을 잠깐 키운다(CSS: 작게일 때만, 동작 줄이기면 그대로).
    const talking = speaking({ state, reading, call }) ? 'on' : '';
    if ((face.dataset.speaking || '') !== talking) face.dataset.speaking = talking;
    // 생각·작업 중에 답 글자가 들어오기 시작하면 「답을 쓰는 중」.
    if ((state === 'read' || state === 'work') && writing()) apply('write');
    if (state === 'result' && !waiting() && !backTimer) restartTimers();
  }
  function writing() {
    const turns = log.querySelectorAll('.codi-turn');
    const answer = turns.length ? turns[turns.length - 1].querySelector('.codi-answer:not([data-complete])') : null;
    return Boolean(answer && answer.textContent.trim());
  }
  function schedule() { if (!frame) frame = root.requestAnimationFrame ? root.requestAnimationFrame(measure) : setTimeout(measure, 16); }

  if (log) {
    log.addEventListener('scroll', schedule, { passive: true });
    if (root.MutationObserver) new root.MutationObserver(schedule).observe(log, { childList: true, subtree: true });
  }
  root.addEventListener('resize', schedule);
  root.visualViewport?.addEventListener('resize', schedule);

  for (const name of ['codi-work-pose', 'codi-voice-pose']) {
    root.addEventListener(name, event => { const next = fromPose(event.detail); if (next) set(next); });
  }
  // 전화(음성 대화) 상태(codi_voice_talk.js): 통화 내내 크게, 말하는 동안 더.
  root.addEventListener('codi-voice-call', event => { call = callState(event.detail); schedule(); });
  // 답 읽기(소리) 시작·끝.
  root.addEventListener('codi-speaking', event => { reading = event.detail === true; schedule(); });
  // 휴대폰 조작·승인처럼 다른 스크립트가 직접 알려 주는 모습.
  root.addEventListener('codi-character', event => { choose(typeof event.detail === 'string' ? event.detail : event.detail?.state); });
  // 「다시 확인」·「다시 시도」 단추를 누르면 다시 시도 모습(답이나 오류가 올 때까지).
  doc.addEventListener('click', event => {
    const button = event.target?.closest?.('button');
    if (button && /^(같은 요청 )?다시 (확인|시도|보내기)/.test(button.textContent.trim())) set('repair');
  }, true);
  doc.addEventListener('visibilitychange', show);
  reduce.addEventListener?.('change', show);

  // 처음에는 그림(poster)만. 화면이 다 뜬 뒤 한가할 때 영상 하나만 받는다.
  function start() { started = true; show(); }
  const idle = cb => (root.requestIdleCallback ? root.requestIdleCallback(cb, { timeout: 1500 }) : setTimeout(cb, 300));
  if (doc.readyState === 'complete') idle(start); else root.addEventListener('load', () => idle(start), { once: true });

  fetch(BASE + 'manifest.json?v=2', { credentials: 'same-origin' })
    .then(response => (response.ok ? response.json() : null))
    .then(data => { if (data && typeof data.states === 'object') { manifest = data; show(); } })
    .catch(() => {});

  app?.classList.add('codi-face-on');
  measure();
  restartTimers();
  root.CodiCharacter = Object.freeze({ set: choose, get: () => state, states: STATES });
})(typeof window !== 'undefined' ? window : null);
