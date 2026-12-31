/*
 * 내신 실전 연습(/naesintest) 공통 도우미 — 로그인 확인, API 호출, 로그인 안내.
 * 데이터는 /api/testprep(kind=NAESIN)을 그대로 쓰고, 화면 주소만 /naesintest로 분리한다.
 */
(function () {
  'use strict';
  const root = typeof window !== 'undefined' ? window : globalThis;
  const NT = root.NT = { user: null };
  const CIRC = ['①', '②', '③', '④', '⑤'];
  const LETTERS = ['A', 'B', 'C', 'D', 'E'];
  // 학교별 페이지 주소: 시험 코드 앞부분 → 학교 페이지(NaesinTestPageController.SCHOOLS와 같게 유지).
  const SCHOOLS = { 'TP-NAESIN-DEMO-': 'codi-demo', 'TP-NAESIN-APM2-': 'apgujeong-m2', 'TP-NAESIN-SGM2-': 'singu-m2', 'TP-NAESIN-APM1-': 'apgujeong-m1', 'TP-NAESIN-DMM2-': 'deokmyeong-m2' };
  // 타과목 디지털 모의고사(국어·수학·사회·과학): 시험 코드 머리 → 문제 풀기(/learn) 탭(LearnHubCatalog.SUBJECTS와 같게 유지).
  const SUBJECTS = { 'TP-NAESIN-KOR-': 'korean', 'TP-NAESIN-MATH-': 'math', 'TP-NAESIN-SOC-': 'social', 'TP-NAESIN-SCI-': 'science' };
  NT.schoolUrl = function (examCode) {
    const subject = Object.keys(SUBJECTS).find(p => String(examCode || '').startsWith(p));
    if (subject) return '/learn?tab=' + SUBJECTS[subject];
    const key = Object.keys(SCHOOLS).find(p => String(examCode || '').startsWith(p));
    return key ? '/naesintest/school/' + SCHOOLS[key] : '/naesintest';
  };
  // 'B' → '②', 'B,D'(모두 고르기 답) → '②, ④'
  NT.circ = letter => String(letter || '').split(',').map(x => CIRC[LETTERS.indexOf(x.trim())] || '').filter(Boolean).join(', ');
  // "~을 모두 고르면?" 문항(tp_questions.task_type) — 답을 여러 개 칠할 수 있다.
  NT.isMulti = q => q && q.taskType === 'NAESIN_MC5_MULTI';
  NT.letter = i => LETTERS[i];

  NT.esc = v => String(v == null ? '' : v).replace(/[&<>'"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[c]));

  // 재원생 앱(/naesintest/app/*) 화면은 <body data-nt-app>로 표시한다(2026-11-21).
  // 앱 화면은 응시 API를 /api/naesintest/app/attempts로, 화면 주소를 /naesintest/app으로 쓰고, 로그인은 접속 코드로 한다.
  NT.isApp = () => typeof document !== 'undefined' && !!document.body && document.body.hasAttribute('data-nt-app');
  NT.attemptsApi = () => NT.isApp() ? '/api/naesintest/app/attempts' : '/api/testprep/attempts';
  NT.pageBase = () => NT.isApp() ? '/naesintest/app' : '/naesintest';
  NT.listUrl = examCode => NT.isApp() ? '/student' : NT.schoolUrl(examCode);

  NT.api = async function (url, opts) {
    const res = await fetch(url, Object.assign({ credentials: 'same-origin', headers: { 'Content-Type': 'application/json' } }, opts || {}));
    if (res.status === 401) {
      if (NT.isApp()) { location.href = '/student'; throw new Error('학원에서 받은 링크를 다시 눌러 주세요.'); }
      NT.openLogin(); throw new Error('로그인이 필요합니다.');
    }
    if (!res.ok) {
      let msg = res.statusText;
      try { const j = await res.json(); msg = j.message || msg; } catch (e) { /* 본문 없음 */ }
      const err = new Error(msg); err.status = res.status; throw err;
    }
    if (res.status === 204) return null;
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  };

  NT.loadMe = async function () {
    if (NT.isApp()) return NT.user; // 앱은 회원 로그인을 쓰지 않는다
    try {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
      NT.user = res.ok ? await res.json() : null;
    } catch (e) { NT.user = null; }
    return NT.user;
  };

  // 로그인 후 돌아올 곳은 /naesintest 안쪽 경로만 허용한다(서버도 내부 경로만 허용).
  NT.safeReturn = function (url) {
    if (typeof url !== 'string' || !/^\/naesintest(\/|\?|$)/.test(url)) return null;
    if (/[\\\x00-\x1f\x7f]|\.\./.test(url)) return null;
    return url;
  };

  NT.openLogin = function (target) {
    if (document.getElementById('nt-login')) return;
    const back = NT.safeReturn(target) || NT.safeReturn(location.pathname + location.search.replace(/[?&](login|returnUrl)=[^&]*/g, '').replace(/^&/, '?')) || '/naesintest';
    const wrap = document.createElement('div');
    wrap.id = 'nt-login';
    wrap.className = 'nt-modal';
    wrap.innerHTML = '<div class="nt-modal-card" role="dialog" aria-modal="true" aria-labelledby="nt-login-title">'
      + '<h2 id="nt-login-title">로그인이 필요합니다</h2>'
      + '<p>시험을 보고 채점 결과를 저장하려면 로그인해 주세요.</p>'
      + '<div class="nt-modal-btns"><button type="button" class="nt-btn nt-btn-line" data-close>닫기</button>'
      + '<a class="nt-btn" data-naver href="/oauth2/authorization/naver">네이버로 로그인</a></div></div>';
    document.body.appendChild(wrap);
    wrap.querySelector('[data-naver]').addEventListener('click', () => {
      const secure = location.protocol === 'https:' ? '; Secure' : '';
      document.cookie = 'oauth_return_url=' + encodeURIComponent(back) + '; Path=/; Max-Age=300; SameSite=Lax' + secure;
    });
    wrap.querySelector('[data-close]').addEventListener('click', () => wrap.remove());
  };

  // 문항 그림 표기 [[img:/naesin/...webp]] → 경로. 정해진 폴더의 webp만 허용한다.
  NT.imgPath = function (markup) {
    const m = /^\[\[img:(\/naesin\/[a-z0-9\/_.-]+\.webp)\]\]$/i.exec(String(markup || '').trim());
    return m && m[1].indexOf('..') < 0 ? m[1] : null;
  };

  // 문항 글(발문·지문). 통째로 그림 표기면 그림, 아니면 글을 그대로 보이고(줄바꿈 유지) 글 속 그림 표기만 그림으로 바꾼다.
  // 영어 내신 문항은 지금까지 모두 그림이었고, 제작 공장에서 올리는 국어·수학·사회·과학과 글 문항은 글로 온다(2026-11-22).
  // 글 문항의 밑줄(2026-11-23): 이스케이프한 뒤 <u>·</u> 표시만 되살린다(다른 태그는 글자 그대로).
  NT.underline = html => String(html).replace(/&lt;u&gt;/g, '<u>').replace(/&lt;\/u&gt;/g, '</u>');

  NT.sheetHtml = function (markup, alt, cls, pinnedImages) {
    const source = p => !pinnedImages ? p
      : Object.hasOwn(pinnedImages, p) ? 'data:image/webp;base64,' + pinnedImages[p] : null;
    const text = String(markup == null ? '' : markup).trim();
    if (!text) return '';
    const whole = source(NT.imgPath(text));
    if (whole) return '<img class="nt-img' + (cls ? ' ' + cls : '') + '" loading="lazy" src="' + whole + '" alt="' + NT.esc(alt) + '">';
    const html = NT.esc(text).replace(/\[\[img:([^\]]*)\]\]/g, (m, inner) => {
      const p = source(NT.imgPath('[[img:' + inner.replace(/&amp;/g, '&') + ']]'));
      return p ? '<img class="nt-img" loading="lazy" src="' + p + '" alt="' + NT.esc(alt) + '">' : '';
    });
    const html2 = NT.underline(html).replace(/\n/g, '<br>');
    return '<div class="nt-text' + (cls ? ' ' + cls : '') + '">' + html2 + '</div>';
  };

  // 이 화면이 여는 시험: 내신 디지털 모의고사와, 학원이 대화로 만들어 보낸 예상문제(STUDYPACK, 2026-12-24).
  NT.isOurs = kind => kind === 'NAESIN' || kind === 'STUDYPACK';
  // 수학·국어·사회·과학 예상문제: $수식$·$$한 줄 수식$$과 [[핵심어]]가 글에 섞여 있다. 영어 글의 $는 돈이라 건드리지 않는다.
  NT.isTex = q => !!q && q.taskType === 'PACK_MC5_TEX';
  NT.texInline = text => String(text == null ? '' : text).split(/(\$\$[\s\S]+?\$\$|\$[\s\S]+?\$)/).map((part, i) => {
    // 핵심어 안에 수식이 들어갈 수 있다([[$a^3+b^3$]]). 그래서 여닫는 표시를 따로 바꾼다.
    if (i % 2 === 0) return NT.esc(part).replace(/\[\[/g, '<mark>').replace(/\]\]/g, '</mark>').replace(/\n/g, '<br>');
    const block = part.startsWith('$$');
    const tex = NT.esc(part.slice(block ? 2 : 1, block ? -2 : -1));
    return '<span class="nt-math' + (block ? ' is-display' : '') + '" data-tex="' + tex + '">' + tex + '</span>';
  }).join('');
  NT.texHtml = (text, cls) => !String(text == null ? '' : text).trim() ? ''
    : '<div class="nt-text' + (cls ? ' ' + cls : '') + '">' + NT.texInline(String(text).trim()) + '</div>';

  // 수식 모양은 학생 코디와 같은 KaTeX 복사본으로 그린다. 수식이 있는 시험을 열 때만 불러오고, 못 불러오면 글로 남는다.
  const KATEX = '/vendor/katex-0.19.1/';
  let katexLoad = null;
  function loadKatex() {
    if (root.katex) return Promise.resolve(root.katex);
    if (!katexLoad) {
      katexLoad = new Promise((resolve, reject) => {
        const css = document.createElement('link');
        css.rel = 'stylesheet'; css.href = KATEX + 'katex.min.css';
        document.head.appendChild(css);
        const js = document.createElement('script');
        js.src = KATEX + 'katex.min.js';
        js.onload = () => (root.katex ? resolve(root.katex) : reject(new Error('katex')));
        js.onerror = () => { katexLoad = null; reject(new Error('katex')); };
        document.head.appendChild(js);
      });
    }
    return katexLoad;
  }
  NT.typeset = function (el) {
    const spans = el ? el.querySelectorAll('.nt-math[data-tex]') : [];
    if (!spans.length) return Promise.resolve();
    return loadKatex().then(katex => spans.forEach(span => {
      try {
        katex.render(span.getAttribute('data-tex'), span,
          { displayMode: span.classList.contains('is-display'), throwOnError: false, strict: 'ignore', output: 'htmlAndMathml' });
      } catch (e) { /* 그리기 실패: 수식 글 그대로 */ }
    })).catch(() => { /* 못 불러오면 수식 글 그대로 */ });
  };

  // 덕명여중은 문항마다 공통 지문을 다시 싣는다. 발문이 가리키는 위치와 밑줄을 맞춘다.
  NT.questionHtml = function (q, number, examCode, examTitle, emptyPrompt = '', pinnedImages) {
    const label = number + '번 문항';
    if (NT.isTex(q)) {
      return NT.texHtml(q.bodyText, 'nt-passage') + (NT.texHtml(q.prompt) || emptyPrompt)
        + '<ol class="nt-choices">' + (q.choices || []).map((c, i) => '<li><span>' + CIRC[i] + '</span> <span>' + NT.texInline(c) + '</span></li>').join('') + '</ol>';
    }
    if (pinnedImages) {
      return (NT.sheetHtml(q.prompt, label, 'nt-question-prompt', pinnedImages) || emptyPrompt)
        + NT.sheetHtml(q.bodyText, label + ' 지문', 'nt-passage', pinnedImages)
        + NT.choicesHtml(q, pinnedImages);
    }
    if (NT.deokmyeongOriginal) q = NT.deokmyeongOriginal(q, examCode, examTitle);
    let prompt = String(q.prompt || '');
    let body = String(q.bodyText || '');
    const deokmyeong = examCode ? examCode.startsWith('TP-NAESIN-DMM2-') : /덕명여(?:자)?중/.test(examTitle || '');
    if (!deokmyeong) {
      return NT.sheetHtml(body, label + ' 지문', 'nt-passage') + (NT.sheetHtml(prompt, label) || emptyPrompt) + NT.choicesHtml(q);
    }
    if (body.trim()) {
      prompt = prompt.replace(/윗글/g, '다음 글').replace(/위 대화/g, '다음 대화');
      body = body.replace(/[(（][^\S\r\n]*[)）]|_{3,}/g, '_________');
      if (body.includes('_________')) {
        prompt = prompt.replace(/(?:밑줄\s*친\s*부분|괄호\s*안)(?=에\s*들어갈)/g, '빈칸');
      }
      // 공통 지문에 지시어와 어휘 밑줄이 섞인 경우, 이 문항이 명시한 대상을 남긴다.
      const word = prompt.match(/밑줄\s*친\s*<u>([^<>]+)<\/u>/);
      const letters = /밑줄\s*친\s*ⓐ\s*[~∼–-]\s*ⓔ/.test(prompt);
      if (word && body.includes('<u>' + word[1] + '</u>')) {
        body = body.replace(/<u>([^<>]+)<\/u>/g, (mark, text) => text === word[1] ? mark : text);
      } else if (letters && ['ⓐ', 'ⓑ', 'ⓒ', 'ⓓ', 'ⓔ'].every(c => new RegExp(c + '\\s*<u>').test(body))) {
        body = body.replace(/([ⓐ-ⓔ]\s*)?<u>([^<>]+)<\/u>/g, (mark, prefix, text) => prefix ? mark : text);
      }
    }
    return '<div class="nt-dmm-question">' + (NT.sheetHtml(prompt, label, 'nt-question-prompt') || emptyPrompt)
      + NT.sheetHtml(body, label + ' 지문', 'nt-passage') + NT.choicesHtml(q) + '</div>';
  };

  // 선택지 글. 「①」…「⑤」만 있는 그림 문항은 선택지가 그림 안에 있으므로 빈 글.
  NT.choicesHtml = function (q, pinnedImages) {
    const list = (q && q.choices) || [];
    if (!list.length || list.every((c, i) => String(c).trim() === CIRC[i])) return '';
    return '<ol class="nt-choices">' + list.map((c, i) => '<li><span>' + CIRC[i] + '</span> ' + (pinnedImages ? NT.sheetHtml(c, CIRC[i] + ' 보기', '', pinnedImages) : NT.underline(NT.esc(c))) + '</li>').join('') + '</ol>';
  };

  // 시험지 머리의 과목·학년: 시험 코드 머리로 과목(없으면 영어), 제목의 「N학년」으로 학년(없으면 비움).
  const SUBJECT_LABEL = { 'TP-NAESIN-KOR-': '국어', 'TP-NAESIN-MATH-': '수학', 'TP-NAESIN-SOC-': '사회', 'TP-NAESIN-SCI-': '과학' };
  NT.subjectLabel = examCode => SUBJECT_LABEL[Object.keys(SUBJECT_LABEL).find(p => String(examCode || '').startsWith(p))] || '영어';
  NT.gradeLabel = title => { const m = /(\d)학년/.exec(String(title || '')); return m ? m[1] + '학년' : '-'; };

  NT.fmtTime = function (sec) {
    sec = Math.max(0, Math.floor(sec));
    return String(Math.floor(sec / 60)).padStart(2, '0') + ':' + String(sec % 60).padStart(2, '0');
  };

  /** 해설 문자열 → 줄 단위 HTML. 첫 줄(정답·유형·배점)은 굵게, '근거:'·'어법 포인트:' 줄은 따로 표시한다. */
  NT.expHtml = function (text, q) {
    const show = NT.isTex(q) ? NT.texInline : NT.esc;
    const lines = String(text || '').split('\n').map(s => s.trim()).filter(Boolean);
    return lines.map((l, i) => {
      if (i === 0 && /^정답/.test(l)) return '<p class="nt-exp-head">' + show(l) + '</p>';
      if (/^(근거|어법 포인트)\s*:/.test(l)) return '<p class="nt-exp-tag">' + show(l) + '</p>';
      return '<p>' + show(l) + '</p>';
    }).join('');
  };

  // 비동기 저장을 순서대로 처리한다(자동 저장 중 제출이 먼저 닿지 않게).
  NT.serialize = function (fn) {
    let tail = Promise.resolve();
    return function () {
      const args = arguments;
      tail = tail.then(() => fn.apply(null, args), () => fn.apply(null, args));
      return tail;
    };
  };
})();
