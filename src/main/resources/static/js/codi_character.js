// 코디 얼굴(원장 2026-12-12): 대화 화면 위쪽 가운데의 큰 원형 영상과 「코디」 이름표.
// 9가지 모습(인사·듣는 중·생각 중·일하는 중·완료·승인 기다림·미안해요·휴대폰 조작 중·쉬는 중)은
// /video/codi/character/manifest.json 이 정한다. 영상이 아직 없는 모습은 인사(hello)로 보인다.
// 다른 스크립트는 CodiCharacter.set('working') 또는 window 의 'codi-character' 이벤트로 모습만 바꾼다.
(function (root) {
  'use strict';
  const BASE = '/video/codi/character/';
  const STATES = Object.freeze(['hello', 'listening', 'thinking', 'working', 'done', 'approval', 'sorry', 'phone', 'sleep']);
  const FALLBACK = 'hello';
  // 기존 몸짓 이벤트(codi-work-pose · codi-voice-pose) → 얼굴 모습. 대화 내용은 이벤트에 싣지 않는다.
  const POSES = Object.freeze({ idle: 'hello', input: 'listening', read: 'thinking', work: 'working', result: 'done', error: 'sorry' });
  const COMPACT_AT = 48;   // 대화를 이만큼 내리면 얼굴을 작게
  const SLEEP_MS = 90000;  // 아무 일 없이 이만큼 지나면 쉬는 모습
  const BACK_MS = 5000;    // 완료·미안해요 뒤 인사로 돌아가기

  function known(state) { return STATES.includes(state); }

  // 모습 → 파일. 목록에 없거나 아직 영상이 없으면 fallback(인사). fallback 마저 없으면 null.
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

  // 빈 대화 = 무대(가장 크게), 대화 중 = 머리(크게), 내렸거나 키보드로 화면이 낮아지면 = 작게.
  function sizeFor(view) {
    if (view?.short) return 'compact';
    if (view?.empty) return 'stage';
    return view?.scrolled ? 'compact' : 'head';
  }

  // 몸짓 이벤트 이름 → 모습. 모르는 값은 null(무시).
  function fromPose(pose) { return Object.hasOwn(POSES, pose) ? POSES[pose] : null; }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { STATES, BASE, resolve, shouldPlay, source, nextScrolled, sizeFor, fromPose };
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
  let manifest = { fallback: FALLBACK, states: { hello: { file: 'hello' } } };
  let state = FALLBACK, entry = resolve(manifest, state), started = false, scrolled = false, frame = 0;
  let sleepTimer = 0, backTimer = 0;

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

  // webm 을 못 읽으면 mp4, 그것도 안 되면 인사 그림으로.
  video.addEventListener('error', () => {
    const src = video.getAttribute('src') || '';
    if (entry && src === entry.webm) { video.setAttribute('src', entry.mp4); video.play()?.catch?.(() => {}); return; }
    if (state !== FALLBACK && entry && src === entry.mp4) { set(FALLBACK); return; }
    video.removeAttribute('src');
  });

  function restartTimers() {
    clearTimeout(sleepTimer); clearTimeout(backTimer);
    if (state === 'done' || state === 'sorry') backTimer = setTimeout(() => set(waiting() ? 'approval' : 'hello'), BACK_MS);
    if (state === 'hello') sleepTimer = setTimeout(() => set('sleep'), SLEEP_MS);
  }

  function set(next) {
    if (!known(next)) return false;
    // 승인 카드가 떠 있으면 「완료」 대신 「승인 기다림」.
    if (next === 'done' && waiting()) next = 'approval';
    const changed = next !== state;
    state = next;
    if (changed) show();
    restartTimers();
    return true;
  }

  // 마지막 대화 묶음에 승인 단추가 있으면 승인 기다림.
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
    const size = sizeFor({ empty, scrolled, short });
    if (face.dataset.size !== size) {
      // 대화를 내리고 올릴 때(머리 ↔ 작게)만 부드럽게 줄인다. 첫 말·새 대화로 무대가 바뀔 때는 바로 바꿔 대화 줄이 흔들리지 않게.
      face.dataset.animate = face.dataset.size !== 'stage' && size !== 'stage' ? 'on' : '';
      face.dataset.size = size;
    }
    if (state === 'approval' && !waiting()) set('hello');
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
  // 휴대폰 조작·승인처럼 다른 스크립트가 직접 알려 주는 모습.
  root.addEventListener('codi-character', event => { set(typeof event.detail === 'string' ? event.detail : event.detail?.state); });
  // 쉬다가 손이 닿으면 다시 인사.
  doc.addEventListener('pointerdown', () => { if (state === 'sleep') set('hello'); }, { passive: true });
  doc.addEventListener('visibilitychange', show);
  reduce.addEventListener?.('change', show);

  // 처음에는 그림(poster)만. 화면이 다 뜬 뒤 한가할 때 영상 하나만 받는다.
  function start() { started = true; show(); }
  const idle = cb => (root.requestIdleCallback ? root.requestIdleCallback(cb, { timeout: 1500 }) : setTimeout(cb, 300));
  if (doc.readyState === 'complete') idle(start); else root.addEventListener('load', () => idle(start), { once: true });

  fetch(BASE + 'manifest.json?v=1', { credentials: 'same-origin' })
    .then(response => (response.ok ? response.json() : null))
    .then(data => { if (data && typeof data.states === 'object') { manifest = data; show(); } })
    .catch(() => {});

  app?.classList.add('codi-face-on');
  measure();
  restartTimers();
  root.CodiCharacter = Object.freeze({ set, get: () => state, states: STATES });
})(typeof window !== 'undefined' ? window : null);
