// 원장 앱 「홈페이지 만들기」로 만든 한 장짜리 홈페이지(builderDraft.pageJson)를 그린다. 모양은 NOTE·POSTER·CALM 세 가지.
(function (global) {
  'use strict';
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const list = v => (Array.isArray(v) ? v : []);
  const token = t => (/^[0-9a-f]{32}$/.test(t || '') ? t : '');
  const src = t => '/api/academies/page-photos/' + token(t);
  const photo = (t, alt, eager) => (token(t) ? '<img src="' + src(t) + '" alt="' + esc(alt) + '"' + (eager ? '' : ' loading="lazy"') + '>' : '');

  /** 저장된 글. 없거나 읽을 수 없으면 null이고, 그때는 예전 모양으로 보인다. */
  function read(academy) {
    const raw = academy && academy.pageSettings && academy.pageSettings.builderDraft && academy.pageSettings.builderDraft.pageJson;
    if (!raw) return null;
    try { const p = JSON.parse(raw); return p && p.title && p.lead ? p : null; } catch (e) { return null; }
  }

  const PEN = '<svg viewBox="0 0 100 40" preserveAspectRatio="none" aria-hidden="true"><path d="M52 3C20 1 2 9 2 21s22 17 50 16 46-8 46-19S76 2 44 5"/></svg>';
  function title(p) {
    const at = p.mark ? p.title.indexOf(p.mark) : -1;
    const lines = s => esc(s).replace(/\n/g, '<br>');
    if (at < 0) return lines(p.title);
    return lines(p.title.slice(0, at)) + '<span class="pg-mark">' + esc(p.mark) + (p.look === 'NOTE' ? PEN : '') + '</span>' + lines(p.title.slice(at + p.mark.length));
  }

  const PARTS = {
    steps(p) {
      const rows = list(p.steps); if (!rows.length) return '';
      return '<section class="pg-steps' + (rows.some(s => token(s.photo)) ? '' : ' is-plain') + '"><div class="pg-w">' + (p.stepsTitle ? '<h2>' + esc(p.stepsTitle) + '</h2>' : '') + '<ol>'
        + rows.map(s => '<li>' + photo(s.photo, s.name) + '<h3>' + esc(s.name) + '</h3>' + (s.text ? '<p>' + esc(s.text) + '</p>' : '') + '</li>').join('') + '</ol></div></section>';
    },
    programs(p) {
      const rows = list(p.programs); if (!rows.length) return '';
      return '<section class="pg-programs"><div class="pg-w"><h2>' + esc(p.programsTitle || '수업 안내') + '</h2><ul>'
        + rows.map(s => '<li>' + (s.who ? '<span>' + esc(s.who) + '</span>' : '') + '<h3>' + esc(s.name) + '</h3>' + (s.text ? '<p>' + esc(s.text) + '</p>' : '') + '</li>').join('') + '</ul></div></section>';
    },
    teacher(p) {
      if (!p.teacherTitle && !p.teacherText && !list(p.career).length) return '';
      return '<section class="pg-teacher' + (token(p.teacherPhoto) ? '' : ' is-plain') + '"><div class="pg-w">' + photo(p.teacherPhoto, p.teacherTitle || '선생님') + '<div><h2>' + esc(p.teacherTitle || '선생님 소개') + '</h2>'
        + (p.teacherText ? '<p>' + esc(p.teacherText) + '</p>' : '') + (list(p.career).length ? '<ul>' + p.career.map(c => '<li>' + esc(c) + '</li>').join('') + '</ul>' : '') + '</div></div></section>';
    },
    info(p) {
      const rows = list(p.info); if (!rows.length) return '';
      return '<section class="pg-info"><div class="pg-w"><h2>이용 안내</h2><dl>'
        + rows.map(i => '<div><dt>' + esc(i.name) + '</dt><dd>' + esc(i.text).replace(/\n/g, '<br>') + '</dd></div>').join('') + '</dl></div></section>';
    },
    faq(p) {
      const rows = list(p.faq); if (!rows.length) return '';
      return '<section class="pg-faq"><div class="pg-w"><h2>자주 묻는 질문</h2><div>' + rows.map(f => '<details><summary>' + esc(f.q) + '</summary><p>' + esc(f.a) + '</p></details>').join('') + '</div></div></section>';
    },
  };

  function gallery(p) {
    const rows = list(p.gallery).filter(token); if (!rows.length) return '';
    return '<section class="pg-gallery"><div class="pg-w"><h2>수업 모습</h2></div><div class="pg-strip" tabindex="0" role="group" aria-label="수업 사진">' + rows.map(t => photo(t, '수업 사진')).join('') + '</div></section>';
  }

  function footer(academy, p) {
    const b = (academy.pageSettings && academy.pageSettings.businessInfo) || {};
    const facts = [b.representative && '대표 ' + b.representative, b.address, b.businessRegistrationNumber && '사업자등록번호 ' + b.businessRegistrationNumber, b.mailOrderRegistrationNumber && '통신판매업 ' + b.mailOrderRegistrationNumber].filter(Boolean);
    return '<footer class="pg-foot"><div class="pg-w"><b>' + esc(b.businessName || academy.name) + '</b>' + [p.legal, facts.join(' · ')].filter(Boolean).map(t => '<p>' + esc(t) + '</p>').join('') + '</div></footer>';
  }

  /** 홈페이지 전체. ask는 상담 신청 단추에 넣을 동작이다. */
  function html(academy, p) {
    const look = ['NOTE', 'POSTER', 'CALM'].includes(p.look) ? p.look : 'NOTE', color = ['NAVY', 'GREEN', 'CORAL', 'INK'].includes(p.color) ? p.color : 'NAVY';
    const phone = String(p.phone || '').replace(/[^0-9+-]/g, ''), call = phone ? '<a class="pg-btn is-line" href="tel:' + phone + '">전화하기</a>' : '';
    const ask = '<button type="button" class="pg-btn" onclick="requestConsult()">상담 신청하기</button>';
    const parts = list(p.order).filter(k => PARTS[k]).map(k => PARTS[k](p)), at = Math.min(2, parts.length);
    parts.splice(at, 0, gallery(p));
    return '<div class="pg pg-' + look.toLowerCase() + ' c-' + color.toLowerCase() + (token(p.heroPhoto) ? '' : ' no-photo') + '">'
      + '<header class="pg-top"><div class="pg-w"><b>' + esc(academy.name) + '</b>' + (phone ? '<a href="tel:' + phone + '">' + esc(phone) + '</a>' : '') + '</div></header>'
      + '<div class="pg-hero"><div class="pg-w">' + (token(p.heroPhoto) ? '<div class="pg-ph">' + photo(p.heroPhoto, academy.name + ' 수업', true) + '</div>' : '')
      + '<div class="pg-tx"><h1>' + title(p) + '</h1><p>' + esc(p.lead) + '</p><div class="pg-btns">' + ask + call + '</div></div></div></div>'
      + '<main>' + parts.join('') + '</main>' + footer(academy, p)
      + '<div class="pg-bar">' + call + ask + '</div></div>';
  }

  /** 공개 화면에 그린다. 그렸으면 true. */
  function show(academy, root) {
    const p = read(academy);
    if (!p || !root) return false;
    const host = document.createElement('div');
    host.id = 'pageView';
    host.setAttribute('data-no-assistant-welcome', ''); // 원장이 보는 미리 보기에 업무 비서 안내 풍선을 띄우지 않는다.
    host.innerHTML = html(academy, p);
    const old = root.closest('main') || root;
    old.replaceWith(host);
    document.body.classList.add('has-page');
    document.title = academy.name;
    // 사진을 뺀 뒤 예전 화면이 남아 있어도 빈 그림 표시는 보이지 않게 한다.
    host.querySelectorAll('img').forEach(i => i.addEventListener('error', () => { i.style.visibility = 'hidden'; }));
    return true;
  }

  const api = { read, html, show };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  global.F2RAcademyPage = api;
})(typeof window !== 'undefined' ? window : globalThis);
