/*
 * 재원생 앱(/naesintest/app) — 접속 코드 로그인 → 원장이 배정한 시험 → 내 응시 기록.
 * - 이름·연락처는 받지 않는다. 코드는 원장이 학생부에서 발급한다(QR은 /naesintest/app#code=XXXX 형식).
 * - #code= 뒤의 코드는 서버로 가지 않는 주소 조각(hash)이라 서버 기록에 남지 않고, 읽은 뒤 주소창에서 지운다.
 * - 시험·해설은 기존 화면을 앱 모드로 쓴다: 내신은 /naesintest/app/run·review,
 *   TOEIC·iBT·어휘는 /naesintest/app/tp-run, SAT은 /naesintest/app/sat-run, 둘의 해설은 /naesintest/app/tp-review(2026-11-24).
 */
(function () {
  'use strict';
  const NA = {};
  const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

  /** '#code=ab12-cd34' → 'AB12CD34'. 형식이 틀리면 null. */
  NA.codeFromHash = function (hash) {
    const m = /(?:^#|&)code=([^&]+)/.exec(String(hash || ''));
    return m ? NA.normalize(decodeURIComponent(m[1])) : null;
  };

  /** 대문자·하이픈/공백 제거, 8글자이고 쓰는 글자만 있으면 그 값, 아니면 null(서버 StudentAppCodeService.normalize와 같은 규칙). */
  NA.normalize = function (raw) {
    const v = String(raw || '').toUpperCase().replace(/[\s-]/g, '');
    if (v.length !== 8) return null;
    for (const ch of v) if (ALPHABET.indexOf(ch) < 0) return null;
    return v;
  };

  /**
   * 설치 안내를 고르는 기기 구분(2026-12-12 QR 설치). ua = navigator.userAgent, standalone = 홈 화면 앱으로 열렸는지.
   * 'standalone' 이미 설치된 앱 · 'kakao' 카카오톡 안 브라우저 · 'inapp' 다른 앱 안 브라우저(설치 불가)
   * 'ios' 아이폰·아이패드 사파리 · 'android' 안드로이드 브라우저 · 'other' PC 등.
   */
  NA.device = function (ua, standalone) {
    const u = String(ua || '');
    if (standalone) return 'standalone';
    if (/KAKAOTALK/i.test(u)) return 'kakao';
    if (/Instagram|FBAN|FBAV|NAVER\(inapp|Line\/|DaumApps|everytimeApp|; wv\)/i.test(u)) return 'inapp';
    if (/iPhone|iPad|iPod/i.test(u) || (/Macintosh/i.test(u) && /Mobile\//i.test(u))) return 'ios';
    if (/Android/i.test(u)) return 'android';
    return 'other';
  };

  /** 카카오톡 안에서 열린 주소를 기본 브라우저(크롬·사파리)로 다시 여는 카카오톡 공식 주소. */
  NA.kakaoExternalUrl = href => 'kakaotalk://web/openExternal?url=' + encodeURIComponent(String(href || ''));

  /** 'AB12CD34' → 'AB12-CD34'(화면 표시용). */
  NA.displayCode = code => (code && code.length === 8 ? code.slice(0, 4) + '-' + code.slice(4) : '');

  NA.duration = function (sec) {
    sec = Math.max(0, Math.floor(Number(sec) || 0));
    return Math.floor(sec / 60) + '분 ' + (sec % 60) + '초';
  };

  NA.when = function (iso) {
    if (!iso) return '';
    const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
    return m ? Number(m[2]) + '월 ' + Number(m[3]) + '일 ' + m[4] + ':' + m[5] : iso;
  };

  NA.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  // 시험 종류 → 화면 이름·응시 화면·해설 화면(서버 StudentExamAdminService.KIND_LABELS와 같은 이름).
  const KIND_LABELS = { TOEIC: 'TOEIC', PRACTICE: 'iBT', VOCAB: '어휘', SAT: 'SAT', PREHIGH: '예비고1 모의고사' };
  NA.kindLabel = kind => KIND_LABELS[kind] || '';
  NA.runUrl = function (kind, attemptId) {
    const base = !kind || kind === 'NAESIN' ? '/naesintest/app/run' : (kind === 'SAT' ? '/naesintest/app/sat-run' : '/naesintest/app/tp-run');
    return base + '?attempt=' + encodeURIComponent(attemptId);
  };
  NA.reviewUrl = function (kind, attemptId) {
    return (!kind || kind === 'NAESIN' ? '/naesintest/app/review' : '/naesintest/app/tp-review') + '?attempt=' + encodeURIComponent(attemptId);
  };

  // 응시 시작(POST) 응답을 TestPrep 응시 화면(tp-run)에 넘긴다 → 그 화면이 같은 문항을 다시 받지 않는다(testprep.js TP.takeHandoff, 같은 열쇠).
  // 내신(run)·SAT(sat-run) 화면은 따로 읽으므로 넘기지 않는다. 저장소를 못 쓰면 그냥 넘어간다(응시 화면이 서버에서 읽는다).
  NA.saveHandoff = function (storage, kind, view, now) {
    if (!view || !view.attemptId || !kind || kind === 'NAESIN' || kind === 'SAT') return false;
    try { storage.setItem('tp-attempt:' + view.attemptId, JSON.stringify({ at: now, view })); return true; } catch (e) { return false; }
  };

  NA.score = (s, max) => (s == null ? '' : s + (max == null ? '' : ' / ' + max) + '점');

  NA.examItem = function (e) {
    const meta = [e.questionCount + '문항'];
    if (NA.kindLabel(e.kind)) meta.unshift(NA.kindLabel(e.kind));
    if (e.attempts) meta.push(e.attempts + '번 응시');
    if (e.lastScore != null) meta.push('최근 ' + NA.score(e.lastScore, e.lastMax));
    const label = e.inProgressAttemptId ? '이어서 풀기' : (e.attempts ? '다시 풀기' : '시험 보기');
    const action = e.assignmentId && !e.available && !e.inProgressAttemptId
      ? '<span class="na-meta">' + (e.attempts ? '제출 완료' : '응시 기간 외') + '</span>'
      : '<button type="button" class="na-btn" data-start="' + NA.esc(e.examCode) + '" data-kind="' + NA.esc(e.kind || '')
        + '" data-assignment="' + NA.esc(e.assignmentId || '') + '">' + label + '</button>';
    return '<li><b>' + NA.esc(e.title) + '</b><div class="na-row"><span class="na-meta">' + NA.esc(meta.join(' · ')) + '</span>'
      + action + '</div></li>';
  };

  NA.resultItem = function (r) {
    return '<li><b>' + NA.esc(r.examTitle) + '</b><div class="na-row"><span class="na-score">' + NA.esc(NA.score(r.score, r.maxScore)) + '</span>'
      + '<span class="na-meta">' + r.attemptNo + '번째 응시 · ' + NA.esc(NA.when(r.submittedAt)) + ' · ' + r.correctCount + '/' + r.totalCount + ' 정답 · ' + NA.duration(r.durationSec) + '</span></div>'
      + '<a class="na-btn is-line" href="' + NA.esc(NA.reviewUrl(r.kind, r.attemptId)) + '">틀린 문제 해설</a></li>';
  };

  const CODI = '/naesintest/app/codi';

  /** 바탕화면 아이콘으로 막 연 것인가(시험 화면에서 돌아온 것이 아님). 예전 「코디」 아이콘도 코디 화면으로 보낸다. */
  NA.iconLaunch = function (device, referrer) {
    return device === 'standalone' && !referrer;
  };

  async function call(url, opts) {
    const res = await fetch(url, Object.assign({ credentials: 'same-origin', headers: { 'Content-Type': 'application/json' } }, opts || {}));
    let body = null;
    try { body = res.status === 204 ? null : await res.json(); } catch (e) { /* 본문 없음 */ }
    if (!res.ok) { const err = new Error((body && body.message) || '잠시 뒤에 다시 시도해 주세요.'); err.status = res.status; throw err; }
    return body;
  }

  function $(id) { return document.getElementById(id); }
  function status(t) { $('naStatus').textContent = t || ''; }

  async function load(fromQr) {
    try {
      const me = await call('/api/naesintest/app/me');
      if (NA.iconLaunch(currentDevice(), document.referrer)) { location.replace(CODI); return; }
      $('naLogin').hidden = true; $('naHome').hidden = false;
      $('naName').textContent = me.studentName || '';
      $('naExams').innerHTML = me.exams.length ? me.exams.map(NA.examItem).join('')
        : '<li class="na-empty">아직 배정된 시험이 없습니다. 원장님께 말씀해 주세요.</li>';
      $('naResults').innerHTML = me.results.length ? me.results.map(NA.resultItem).join('')
        : '<li class="na-empty">아직 응시 기록이 없습니다.</li>';
      showInstallOnce(Boolean(fromQr));
      $('naExams').querySelectorAll('[data-start]').forEach(b => b.addEventListener('click', () => start(b)));
    } catch (e) {
      $('naHome').hidden = true; $('naLogin').hidden = false;
      if (e.status && e.status !== 401 && e.status !== 403) status(e.message);
    }
  }

  /** 로그인한 뒤 코디로 바로 가는가. 아이폰에서 예전 시험용 링크로 온 때만, 아이콘에 넣을 코드를 보여 주려고 머문다. */
  NA.opensCodi = (device, fromLink) => !fromLink || device !== 'ios';

  /** 카톡으로 받은 학생 링크를 붙여 넣었으면 그 열쇠. 아니면 ''. */
  NA.inviteKey = function (raw) {
    const m = /\/s\/([A-Za-z0-9_-]{43})(?![A-Za-z0-9_-])/.exec(String(raw || ''));
    return m ? m[1] : '';
  };

  /** 붙여 넣은 학생 링크로 이 화면(아이콘으로 연 앱)에 바로 로그인한다. */
  async function loginByLink(key) {
    status('들어가는 중…');
    try {
      const res = await fetch('/s/' + key, { method: 'POST', credentials: 'same-origin' });
      if (res.ok && new URL(res.url).pathname === CODI) { location.replace(CODI); return; }
      status('지난 링크예요. 선생님께 새 링크를 받아 주세요.');
    } catch (e) { status('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
  }

  async function login(raw, fromQr) {
    const key = NA.inviteKey(raw);
    if (key) { await loginByLink(key); return; }
    const code = NA.normalize(raw);
    if (!code) { status('코드는 8글자입니다(예: AB12-CD34).'); return; }
    status('');
    try { await call('/api/naesintest/app/login', { method: 'POST', body: JSON.stringify({ code }) });
      // 다른 학생의 초대 링크로 아이콘이 만들어지지 않게 지운다.
      try { sessionStorage.removeItem('scInviteKey'); } catch (e) { /* 저장이 막힌 브라우저 */ }
      if (NA.opensCodi(currentDevice(), fromQr)) { location.replace(CODI); return; }
      await load(fromQr); }
    catch (e) { status(e.message); }
  }

  async function start(btn) {
    btn.disabled = true;
    try {
      const params = btn.dataset.assignment ? { assignmentId: Number(btn.dataset.assignment) } : { examCode: btn.dataset.start };
      const a = await call('/api/naesintest/app/attempts', { method: 'POST', body: JSON.stringify(params) });
      const kind = a.kind || btn.dataset.kind;
      try { NA.saveHandoff(window.sessionStorage, kind, a, Date.now()); } catch (e) { /* 저장소를 못 쓰는 브라우저 */ }
      location.href = NA.runUrl(kind, a.attemptId);
    } catch (e) { btn.disabled = false; status(e.message); }
  }

  let installOffered = false;
  let qrCode = null; // QR로 들어온 경우의 코드(아이폰 홈 화면 앱에 처음 한 번 넣을 수 있게 설치 카드에 보여 준다)
  function currentDevice() {
    const standalone = navigator.standalone || (window.matchMedia && window.matchMedia('(display-mode: standalone)').matches);
    return NA.device(navigator.userAgent, standalone);
  }
  /** 기기에 맞는 설치 안내만 보이게 한다. force = QR로 막 들어온 경우(이전에 안내를 봤어도 다시, 맨 위에 보인다). */
  function showInstallOnce(force) {
    const device = currentDevice();
    if (device === 'standalone' || (installOffered && !force)) return;
    installOffered = true;
    if (!force) {
      try {
        if (localStorage.getItem('f2r-student-install-shown')) return;
        localStorage.setItem('f2r-student-install-shown', '1');
      } catch (_) { /* Storage restrictions leave the guide available on this visit. */ }
    }
    const card = $('naInstall');
    card.dataset.device = device;
    $('naGuideAndroid').hidden = !(device === 'android' || device === 'other');
    $('naGuideIos').hidden = device !== 'ios';
    $('naGuideInapp').hidden = device !== 'inapp' && device !== 'kakao';
    const codeLine = $('naIosCode');
    if (codeLine) {
      codeLine.hidden = !(device === 'ios' && qrCode);
      if (qrCode) $('naIosCodeValue').textContent = NA.displayCode(qrCode);
    }
    card.hidden = false;
    if (force) { // QR로 들어오면 설치 카드를 시험 목록 위로 올린다
      const home = $('naHome');
      if (home && home.parentNode) home.parentNode.insertBefore(card, home);
    }
  }

  function wireInstall() {
    if (currentDevice() === 'standalone') { $('naInstall').hidden = true; return; }
    let deferred = null;
    window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); deferred = e; $('naInstallBtn').hidden = false; });
    window.addEventListener('appinstalled', () => { $('naInstallBtn').hidden = true; $('naInstallDone').hidden = false; });
    $('naInstallBtn').addEventListener('click', async () => {
      if (!deferred) return;
      deferred.prompt(); await deferred.userChoice.catch(() => null); deferred = null; $('naInstallBtn').hidden = true;
    });
  }

  async function boot() {
    wireInstall();
    $('naLoginForm').addEventListener('submit', e => { e.preventDefault(); login($('naCode').value); });
    $('naLogout').addEventListener('click', async () => {
      try { await call('/api/naesintest/app/logout', { method: 'POST' }); } catch (e) { /* 그래도 로그인 칸을 보인다 */ }
      $('naHome').hidden = true; $('naLogin').hidden = false; $('naCode').value = ''; $('naInstall').hidden = true;
    });
    const fromQr = NA.codeFromHash(location.hash);
    // 카카오톡으로 QR·링크를 열면 설치가 안 되므로 기본 브라우저로 다시 연다(코드는 주소 조각 그대로 넘긴다).
    if (fromQr && currentDevice() === 'kakao') { location.href = NA.kakaoExternalUrl(location.href); return; }
    if (location.hash) history.replaceState(null, '', location.pathname + location.search); // 코드를 주소창에 남기지 않는다
    if (fromQr) { qrCode = fromQr; await login(fromQr, true); } else await load();
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = NA;
  if (typeof document !== 'undefined' && document.addEventListener) document.addEventListener('DOMContentLoaded', boot);
})();
