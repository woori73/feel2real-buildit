/*
 * 틀린 문항 함께 점검(2026-12-11). 해설 화면(testprep_review.js·naesin_review.js)이 그린 문항 카드 위에 덧붙인다.
 * 해설 그리기는 각 화면이 그대로 하고, 이 파일은 아래만 한다(두 번째 해설 화면을 만들지 않는다).
 *  - ?q=문항번호로 연 문항으로 바로 이동, 이전·다음 틀린 문항, (TestPrep) 전체 문항/틀린 문항만
 *  - 무응답(답을 고르지 않은 문항)과 오답 구분 표시
 *  - 해설이 지문 문장을 따옴표로 그대로 인용한 경우에만 지문의 그 문장을 형광 표시(없으면 표시하지 않음)
 *  - 강사(원장·지정 강사, <body data-staff-review>): 문항마다 오답 이유·메모·점검 완료 저장
 *  - 학생(재원생 앱, 예비고1 내 응시 기록 <body data-notes-api>): 강사가 남긴 이유·메모를 읽기만
 * 문항 카드는 data-qid(문항 id)·data-order(문항 번호)를 가진다.
 */
(function () {
  'use strict';
  const EC = {};
  const REASONS = [['MISTAKE', '실수'], ['CONCEPT', '개념'], ['TIME', '시간 부족'], ['BLANK', '무응답'], ['OTHER', '기타']];
  EC.REASONS = REASONS;

  EC.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  /** 답을 고르지 않은 문항. */
  EC.isBlank = it => !it || it.yourAnswer == null || String(it.yourAnswer).trim() === '';

  /** 틀린 문항: 정답 키가 있는 자동 채점 문항 중 맞지 않은 것(무응답 포함). */
  EC.isWrong = it => !!it && it.autoScore !== false && it.correctAnswer != null && String(it.correctAnswer).trim() !== '' && it.isCorrect !== true;

  /**
   * 해설이 지문을 따옴표(“…”, "…")로 그대로 옮긴 문장만 근거로 쓴다. 지문(body)에 글자 그대로 있는 것만,
   * 띄어쓰기가 있고 12자 이상인 것만 돌려준다. 근거 데이터가 없으면 빈 목록(지어내지 않는다).
   */
  EC.evidenceQuotes = function (explanation, body) {
    const text = String(explanation || '');
    const src = String(body || '');
    if (!text || !src) return [];
    const out = [];
    const re = /[“"]([^”"\n]{12,400})[”"]/g;
    let m;
    while ((m = re.exec(text))) {
      const q = m[1].trim();
      if (/\s/.test(q) && src.includes(q) && !out.includes(q)) out.push(q);
    }
    return out;
  };

  /** 점검 진행 글: 「점검 3/7」. */
  EC.progressText = board => board && board.reviewTotal ? '점검 ' + board.reviewDone + '/' + board.reviewTotal : '';

  /** 틀린 문항 목록에서 현재 위치의 앞·뒤 문항. */
  EC.neighbors = function (list, index) {
    return { prev: index > 0 ? list[index - 1] : null, next: index >= 0 && index < list.length - 1 ? list[index + 1] : null };
  };

  /** 강사 점검 칸. */
  EC.staffPanelHtml = function (c) {
    const reason = c.reason || '';
    return '<div class="ec-panel" data-ec-panel="' + c.questionId + '">'
      + '<div class="ec-panel-head"><b>함께 점검</b>' + (c.unanswered ? '<span class="ec-tag ec-tag-blank">무응답</span>' : '<span class="ec-tag ec-tag-wrong">오답</span>')
      + (c.reason && !c.reasonSaved ? '<span class="ec-hint">무응답으로 미리 골라 두었습니다</span>' : '') + '</div>'
      + '<div class="ec-reasons" role="group" aria-label="오답 이유">'
      + REASONS.map(([k, label]) => '<button type="button" data-ec-reason="' + k + '" aria-pressed="' + (reason === k) + '">' + label + '</button>').join('')
      + '</div>'
      + '<label class="ec-memo"><span>메모</span><textarea maxlength="300" rows="2" placeholder="함께 확인한 내용을 짧게 적어 주세요">' + EC.esc(c.memo || '') + '</textarea></label>'
      + '<div class="ec-actions"><button type="button" class="ec-save" data-ec-save>메모 저장</button>'
      + '<button type="button" class="ec-done" data-ec-done aria-pressed="' + !!c.done + '">' + (c.done ? '✔ 점검 완료' : '점검 완료') + '</button>'
      + '<span class="ec-status" role="status"></span></div></div>';
  };

  /** 학생이 보는 강사 점검(읽기 전용). 남긴 것이 없으면 빈 글. */
  EC.studentNoteHtml = function (n) {
    if (!n || (!n.reasonLabel && !n.memo && !n.done)) return '';
    return '<div class="ec-note"><b>선생님 점검</b>'
      + (n.reasonLabel ? '<span class="ec-tag">' + EC.esc(n.reasonLabel) + '</span>' : '')
      + (n.done ? '<span class="ec-tag ec-tag-done">점검 완료</span>' : '')
      + (n.memo ? '<p>' + EC.esc(n.memo) + '</p>' : '') + '</div>';
  };

  /** 틀린 문항 번호 칩(누르면 그 문항으로). 무응답은 따로 표시. */
  EC.chipsHtml = function (wrong) {
    if (!wrong.length) return '';
    return '<nav class="ec-chips" aria-label="틀린 문항으로 가기"><b>틀린 문항</b>'
      + wrong.map(it => '<button type="button" class="ec-chip' + (EC.isBlank(it) ? ' is-blank' : '') + '" data-ec-jump="' + it.questionId + '" aria-label="'
        + it.orderNo + '번 ' + (EC.isBlank(it) ? '무응답' : '오답') + '">' + EC.esc(it.orderNo) + '</button>').join('') + '</nav>';
  };

  /**
   * 해설 화면 주소에서 열 문항 번호: ?q=7 또는 #q-7(학생 코디 카드·다른 화면에서 문항을 집어 연다). 숫자가 아니면 null.
   */
  EC.targetOrder = function (search, hash) {
    const q = new URLSearchParams(search || '').get('q');
    if (q != null && /^\d{1,4}$/.test(q.trim())) return String(Number(q.trim()));
    const m = /^#q-(\d{1,4})$/.exec(String(hash || ''));
    return m ? String(Number(m[1])) : null;
  };

  /** 학생 코디에서 이 문항을 묻는 주소(응시 번호·문항 번호가 숫자일 때만). */
  EC.askUrl = function (attemptId, orderNo) {
    const a = String(attemptId == null ? '' : attemptId), q = String(orderNo == null ? '' : orderNo);
    if (!/^\d{1,12}$/.test(a) || !/^\d{1,4}$/.test(q)) return null;
    return '/naesintest/app/codi?attempt=' + a + '&q=' + q;
  };

  /** 문항 카드 아래 「이 문제 코디에게 묻기」(재원생 앱에서만). */
  EC.askHtml = function (attemptId, orderNo) {
    const url = EC.askUrl(attemptId, orderNo);
    return url ? '<p class="ec-ask-row"><a class="ec-ask" href="' + EC.esc(url) + '">이 문제 코디에게 묻기</a></p>' : '';
  };

  /** 「PDF로 저장」: 브라우저 인쇄 창(대상에서 PDF로 저장)을 연다. 서버에서 PDF를 만들지 않는다. */
  EC.PRINT_HTML = '<div class="ec-tools"><button type="button" class="ec-print" data-ec-print>PDF로 저장</button></div>';

  /* ---------------- 브라우저 ---------------- */

  const body = () => (typeof document !== 'undefined' && document.body) || null;
  EC.mode = function () {
    const b = body();
    if (!b) return null;
    if (b.hasAttribute('data-staff-review')) return 'staff';
    if (b.hasAttribute('data-tp-app') || b.hasAttribute('data-nt-app') || b.hasAttribute('data-notes-api')) return 'student';
    return null;
  };
  /** 해설 API: 강사 화면이면 응시 기록의 해설 API, 아니면 원래 주소. */
  EC.reviewApi = fallback => (body() && body().getAttribute('data-review-api')) || fallback;
  EC.backUrl = () => (body() && body().getAttribute('data-back-url')) || null;

  async function call(url, opts) {
    const res = await fetch(url, Object.assign({ credentials: 'same-origin', headers: { 'Content-Type': 'application/json' } }, opts || {}));
    const text = await res.text();
    if (!res.ok) {
      let msg = text;
      try { msg = JSON.parse(text).message || text; } catch (e) { /* 글 그대로 */ }
      throw new Error(msg || '저장하지 못했습니다.');
    }
    return text ? JSON.parse(text) : null;
  }

  let state = null; // { board | notes, focusDone, onlyWrong, index }

  async function loadNotes(attemptId) {
    const mode = EC.mode();
    if (mode === 'staff') return { board: await call(body().getAttribute('data-checks-api')) };
    if (mode === 'student' && body().getAttribute('data-notes-api')) {
      try { return { notes: await call(body().getAttribute('data-notes-api')) }; } catch (e) { return { notes: [] }; }
    }
    if (mode === 'student' && attemptId) {
      try { return { notes: await call('/api/naesintest/app/attempts/' + encodeURIComponent(attemptId) + '/checks') }; }
      catch (e) { return { notes: [] }; }
    }
    return {};
  }

  function checkOf(qid) {
    return state && state.board ? state.board.items.find(c => String(c.questionId) === String(qid)) : null;
  }
  function noteOf(qid) {
    return state && state.notes ? state.notes.find(n => String(n.questionId) === String(qid)) : null;
  }

  function markEvidence(card, it) {
    const scope = [card];
    const group = card.closest && card.closest('.rv-group');
    if (group) { const p = group.querySelector('.rv-passage'); if (p) scope.push(p); }
    const quotes = EC.evidenceQuotes(it.explanation, it.bodyText);
    quotes.forEach(q => {
      for (const root of scope) {
        const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
        let n, done = false;
        while (!done && (n = walker.nextNode())) {
          const at = n.nodeValue.indexOf(q);
          if (at < 0 || (n.parentNode && n.parentNode.closest && n.parentNode.closest('.ec-panel, .ec-note, mark'))) continue;
          const tail = n.splitText(at);
          tail.splitText(q.length);
          const mark = document.createElement('mark');
          mark.className = 'ec-evidence';
          mark.title = '해설이 짚은 근거 문장';
          tail.parentNode.replaceChild(mark, tail);
          mark.appendChild(tail);
          done = true;
        }
        if (done) break;
      }
    });
  }

  function renderBar(root, wrong, opts) {
    let bar = document.getElementById('ec-bar');
    if (!bar) {
      bar = document.createElement('div');
      bar.id = 'ec-bar';
      bar.className = 'ec-bar';
      document.body.appendChild(bar);
      document.body.classList.add('has-ec-bar');
    }
    const i = state.index;
    const cur = wrong[i];
    const nb = EC.neighbors(wrong, i);
    bar.innerHTML = '<button type="button" data-ec-step="-1"' + (nb.prev || i < 0 ? '' : ' disabled') + '>◀ 이전<span class="ec-long"> 틀린 문항</span></button>'
      + '<span class="ec-bar-mid">' + (cur ? EC.esc(cur.orderNo) + '번 · ' : '') + (i >= 0 ? (i + 1) : 0) + '/' + wrong.length
      + (state.board ? ' · <b id="ec-progress">' + EC.progressText(state.board) + '</b>' : '') + '</span>'
      + (opts.toggles ? '<span class="ec-toggle" role="group" aria-label="보기"><button type="button" data-ec-filter="all" aria-pressed="' + !state.onlyWrong + '">전체 문항</button>'
        + '<button type="button" data-ec-filter="wrong" aria-pressed="' + state.onlyWrong + '">틀린 문항만</button></span>' : '')
      + '<button type="button" data-ec-step="1"' + (nb.next || (i < 0 && wrong.length) ? '' : ' disabled') + '>다음<span class="ec-long"> 틀린 문항</span> ▶</button>';
    bar.querySelectorAll('[data-ec-step]').forEach(b => b.addEventListener('click', () => {
      const step = Number(b.dataset.ecStep);
      const to = i < 0 ? 0 : Math.max(0, Math.min(wrong.length - 1, i + step));
      focus(root, wrong, to, opts);
    }));
    bar.querySelectorAll('[data-ec-filter]').forEach(b => b.addEventListener('click', () => {
      state.onlyWrong = b.dataset.ecFilter === 'wrong';
      root.classList.toggle('ec-only-wrong', state.onlyWrong);
      renderBar(root, wrong, opts);
    }));
  }

  function focus(root, wrong, index, opts, instant) {
    state.index = index;
    const it = wrong[index];
    if (!it) return renderBar(root, wrong, opts);
    root.querySelectorAll('.ec-focus').forEach(e => e.classList.remove('ec-focus'));
    const card = root.querySelector('[data-qid="' + it.questionId + '"]');
    if (card) {
      card.classList.add('ec-focus');
      if (card.scrollIntoView) card.scrollIntoView({ block: 'start', behavior: instant ? 'auto' : 'smooth' });
    }
    renderBar(root, wrong, opts);
  }

  function bindStaff(card, it, root, wrong, opts) {
    const panel = card.querySelector('[data-ec-panel]');
    if (!panel) return;
    const status = panel.querySelector('.ec-status');
    const save = async payload => {
      status.textContent = '저장 중…';
      panel.querySelectorAll('button').forEach(b => { b.disabled = true; });
      try {
        state.board = await call(body().getAttribute('data-checks-api').replace('/checks?', '/checks/' + encodeURIComponent(it.questionId) + '?'),
          { method: 'PUT', body: JSON.stringify(payload) });
        const c = checkOf(it.questionId);
        panel.outerHTML = EC.staffPanelHtml(c);
        bindStaff(card, it, root, wrong, opts);
        card.querySelector('.ec-status').textContent = '저장했습니다';
        renderBar(root, wrong, opts);
      } catch (e) {
        status.textContent = e.message;
        panel.querySelectorAll('button').forEach(b => { b.disabled = false; });
      }
    };
    panel.querySelectorAll('[data-ec-reason]').forEach(b => b.addEventListener('click', () => save({ reason: b.dataset.ecReason })));
    panel.querySelector('[data-ec-save]').addEventListener('click', () => save({ memo: panel.querySelector('textarea').value }));
    panel.querySelector('[data-ec-done]').addEventListener('click', () => {
      const c = checkOf(it.questionId) || {};
      save({ memo: panel.querySelector('textarea').value, reason: c.reasonSaved ? undefined : (c.reason || undefined), done: !c.done });
    });
  }

  /** 새 응시로 결과 화면을 처음부터 다시 그릴 때(예비고1 모의고사 「다시 풀기」) 이동 막대와 상태를 지운다. */
  EC.reset = function () {
    state = null;
    if (typeof document === 'undefined') return;
    const bar = document.getElementById('ec-bar');
    if (bar) bar.remove();
    if (document.body) document.body.classList.remove('has-ec-bar');
  };

  /**
   * 해설 화면이 문항 카드를 그린 뒤 부른다(다시 그릴 때마다 다시 불러도 된다).
   * opts: { attemptId, toggles(TestPrep 전체/틀린 문항만), chips(맨 위 틀린 문항 번호), onlyWrong(처음 보기를 틀린 문항만으로),
   *         ask(문항마다 「이 문제 코디에게 묻기」, 재원생 앱), print(맨 위 「PDF로 저장」) }
   */
  EC.decorate = async function (root, items, opts) {
    opts = opts || {};
    if (!root || !items) return;
    const first = !state;
    if (first) {
      state = { onlyWrong: !!opts.onlyWrong, index: -1 };
      try { Object.assign(state, await loadNotes(opts.attemptId)); } catch (e) { state.error = e.message; }
    }
    const mode = EC.mode();
    const wrong = items.filter(EC.isWrong);
    if (opts.chips && !root.querySelector('.ec-chips')) root.insertAdjacentHTML('afterbegin', EC.chipsHtml(wrong));
    if (opts.print && !root.querySelector('[data-ec-print]')) {
      root.insertAdjacentHTML('afterbegin', EC.PRINT_HTML);
      root.querySelector('[data-ec-print]').addEventListener('click', EC.print);
    }
    if (state.error && mode === 'staff') root.insertAdjacentHTML('afterbegin', '<p class="ec-error">점검 칸을 불러오지 못했습니다: ' + EC.esc(state.error) + '</p>');
    items.forEach(it => {
      const card = root.querySelector('[data-qid="' + it.questionId + '"]');
      if (!card || card.hasAttribute('data-ec-done')) return;
      card.setAttribute('data-ec-done', '');
      markEvidence(card, it);
      if (opts.ask) card.insertAdjacentHTML('beforeend', EC.askHtml(opts.attemptId, it.orderNo));
      if (!EC.isWrong(it)) return;
      card.classList.add('ec-wrong');
      if (EC.isBlank(it)) card.classList.add('ec-blank');
      const tag = '<span class="ec-tag ' + (EC.isBlank(it) ? 'ec-tag-blank">무응답(답 안 함)' : 'ec-tag-wrong">오답') + '</span>';
      card.insertAdjacentHTML('afterbegin', '<div class="ec-card-tag">' + tag + '</div>');
      if (mode === 'staff' && state.board) {
        const c = checkOf(it.questionId);
        if (c) { card.insertAdjacentHTML('beforeend', EC.staffPanelHtml(c)); bindStaff(card, it, root, wrong, opts); }
      } else if (mode === 'student') {
        card.insertAdjacentHTML('beforeend', EC.studentNoteHtml(noteOf(it.questionId)));
      }
    });
    root.querySelectorAll('[data-ec-jump]').forEach(b => {
      if (b.hasAttribute('data-ec-bound')) return;
      b.setAttribute('data-ec-bound', '');
      b.addEventListener('click', () => focus(root, wrong, wrong.findIndex(w => String(w.questionId) === b.dataset.ecJump), opts));
    });
    root.classList.toggle('ec-only-wrong', state.onlyWrong);
    if (first && !state.focusDone) {
      state.focusDone = true;
      const q = EC.targetOrder(location.search, location.hash);
      const at = q == null ? -1 : wrong.findIndex(w => String(w.orderNo) === q);
      if (at >= 0) { focus(root, wrong, at, opts, true); return; }
      if (q != null) focusOrder(root, q); // 맞힌 문항도 코디·주소에서 집어 열 수 있다(틀린 문항 이동 막대와는 따로)
    }
    if (!wrong.length) return;
    renderBar(root, wrong, opts);
  };

  function focusOrder(root, order) {
    const card = root.querySelector('[data-order="' + order + '"]');
    if (!card) return;
    if (state.onlyWrong && !card.classList.contains('ec-wrong')) { state.onlyWrong = false; root.classList.remove('ec-only-wrong'); }
    card.classList.add('ec-focus');
    if (card.scrollIntoView) card.scrollIntoView({ block: 'start', behavior: 'auto' });
  }

  /** 접힌 설명(<details>)까지 펼친 뒤 인쇄 창을 연다(학생이 「PDF로 저장」을 고른다). */
  EC.print = function () {
    document.querySelectorAll('details').forEach(d => { d.open = true; });
    window.print();
  };

  if (typeof window !== 'undefined') window.ExamCheck = EC;
  if (typeof module !== 'undefined' && module.exports) module.exports = EC;
})();
