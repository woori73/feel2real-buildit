/*
 * 코디 화면의 홈페이지 미리보기(원장 확정 12-07, 시연 「코디로 홈페이지 만들고 화면 보며 고치기」).
 * 코디 대화 엔진과 분리된 컴포넌트다: 작업본 revision만 몇 초마다 보고, 바뀌면 미리보기(/tutor/academy/preview)를
 * 대화 옆(넓은 화면) 또는 위(휴대폰)에 열어 새로고침한다. 코디 앱·Claude 앱·편집기 어디서 고쳐도 같은 작업본이라 함께 반영된다.
 * 공개 홈페이지는 바꾸지 않는다(게시는 원장 확인 뒤 academy_homepage_publish).
 */
(function (global) {
  'use strict';

  var REVISION_URL = '/api/tutor/academy/working-copy/revision';
  var PREVIEW_URL = '/tutor/academy/preview';
  var POLL_MS = 3000;

  /** 새 revision이 미리보기를 새로고침해야 하는가(처음 본 값은 기준으로만 쓴다). 테스트 대상. */
  function shouldRefresh(known, next) {
    return known !== undefined && Number.isSafeInteger(next) && next !== known;
  }

  function el(tag, attrs, text) {
    var e = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) { e.setAttribute(k, attrs[k]); });
    if (text) e.textContent = text;
    return e;
  }

  function mount(doc) {
    var known;
    var stopped = false;
    var generation = 0;
    var reading = false;
    var panel = el('aside', { id: 'codiHpPreview', 'aria-label': '홈페이지 미리보기', hidden: '' });
    var head = el('div', { class: 'codi-hp-head' });
    var title = el('strong', {}, '홈페이지');
    var badge = el('span', { class: 'codi-hp-badge', role: 'status', 'aria-live': 'polite' }, '작업본 미리보기');
    var reload = el('button', { type: 'button', class: 'codi-hp-btn', 'aria-label': '미리보기 새로고침' }, '새로고침');
    var open = el('a', { class: 'codi-hp-btn', href: PREVIEW_URL, target: '_blank', rel: 'noopener', 'aria-label': '미리보기 새 창으로 열기' }, '새 창');
    var close = el('button', { type: 'button', class: 'codi-hp-btn', 'aria-label': '미리보기 닫기' }, '닫기');
    var frame = el('iframe', { title: '홈페이지 작업본 미리보기', loading: 'lazy' });
    head.append(title, badge, reload, open, close);
    panel.append(head, frame);
    var toggle = el('button', { type: 'button', id: 'codiHpToggle', 'aria-controls': 'codiHpPreview', 'aria-expanded': 'false', hidden: '' }, '홈페이지');
    doc.body.append(panel);
    function enableToggle() {
      if (!toggle.isConnected) doc.querySelector('#codiChat .codi-bar nav').append(toggle);
      toggle.hidden = false;
    }

    var keepScroll = 0;
    function load() {
      // 원장이 보던 위치를 새로고침 뒤에도 유지한다(같은 출처 iframe).
      try { keepScroll = frame.contentWindow ? frame.contentWindow.scrollY : keepScroll; } catch (ignored) { /* 처음 로드 */ }
      frame.src = PREVIEW_URL + '?r=' + encodeURIComponent(known == null ? Date.now() : known);
    }
    frame.addEventListener('load', function () {
      if (!keepScroll) return;
      // 공개 페이지는 데이터를 비동기로 그리므로 잠시 뒤 한 번 더 맞춘다.
      [0, 600, 1500].forEach(function (ms) {
        setTimeout(function () { try { frame.contentWindow.scrollTo(0, keepScroll); } catch (ignored) { /* 무시 */ } }, ms);
      });
    });
    function show(flash) {
      panel.hidden = false;
      toggle.setAttribute('aria-expanded', 'true');
      doc.body.classList.add('codi-hp-open');
      load();
      if (flash) {
        badge.textContent = '작업본 갱신';
        panel.classList.add('codi-hp-flash');
        setTimeout(function () { panel.classList.remove('codi-hp-flash'); badge.textContent = '작업본 미리보기'; }, 2500);
      }
    }
    function hide() {
      panel.hidden = true;
      toggle.setAttribute('aria-expanded', 'false');
      doc.body.classList.remove('codi-hp-open');
    }
    toggle.addEventListener('click', function () { panel.hidden ? show(false) : hide(); });
    close.addEventListener('click', hide);
    reload.addEventListener('click', load);

    function edited(event) {
      if (stopped || !Number.isSafeInteger(event.detail)) return;
      generation++;
      known = event.detail;
      enableToggle();
      show(true);
    }
    global.addEventListener('codi-homepage-edited', edited);

    async function poll() {
      if (stopped || reading || doc.hidden) return;
      reading = true;
      var read = generation;
      try {
        var res = await fetch(REVISION_URL, { credentials: 'same-origin', cache: 'no-store' });
        if (stopped || read !== generation) return;
        if (res.status === 401 || res.status === 403 || res.status === 404) { stopped = true; return; }
        if (!res.ok) return;
        var next = (await res.json()).revision;
        if (stopped || read !== generation) return;
        if (next === null) { known = null; return; }
        if (!Number.isSafeInteger(next)) return;
        enableToggle();
        if (shouldRefresh(known, next)) {
          known = next;
          show(true);
        } else {
          known = next;
        }
      } catch (ignored) { /* 네트워크가 잠깐 끊겨도 다음 주기에 다시 본다 */ }
      finally { reading = false; }
    }
    poll();
    var timer = setInterval(poll, POLL_MS);
    doc.addEventListener('visibilitychange', poll);
    return { show: show, hide: hide, poll: poll, stop: function () { stopped = true; clearInterval(timer); doc.removeEventListener('visibilitychange', poll); global.removeEventListener('codi-homepage-edited', edited); } };
  }

  global.CodiHomepagePreview = { shouldRefresh: shouldRefresh, mount: mount };
  if (typeof document !== 'undefined' && document.getElementById && document.getElementById('codiChat')) {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', function () { mount(document); });
    else mount(document);
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { shouldRefresh: shouldRefresh };
})(typeof window !== 'undefined' ? window : globalThis);
