// 코디 앱 안 브라우저가 웹 페이지에 넣는 스크립트(CodiBrowserPlugin이 evaluateJavascript로 넣는다).
// 누르거나 쓸 수 있는 요소에 data-codi-ref를 달고, 페이지를 {url,title,loading,text,elements}로 읽고, ref로 누르고 쓴다.
// 비밀번호 칸의 값은 읽지도 쓰지도 않는다(사용자가 직접 넣는다). 주민등록번호 뒷자리는 가린다.
(function (root) {
  'use strict';
  var MAX_TEXT = 8000;
  var MAX_ELEMENTS = 150;
  var MAX_NAME = 120;
  var INTERACTIVE = 'a[href],button,input:not([type=hidden]),select,textarea,summary,[role=button],[role=link],'
    + '[role=checkbox],[role=radio],[role=tab],[role=menuitem],[role=option],[role=switch],[onclick],[contenteditable=""],[contenteditable=true]';

  /** 글을 한 줄로 줄이고 max자까지 자른다. */
  function clip(text, max) {
    var s = String(text == null ? '' : text).replace(/\s+/g, ' ').trim();
    return s.length > max ? s.slice(0, max) : s;
  }

  /** 요소의 역할: role 속성이 먼저, 없으면 태그·type으로. */
  function roleOf(tag, type, role) {
    if (role) return String(role).toLowerCase();
    tag = String(tag || '').toLowerCase();
    type = String(type || '').toLowerCase();
    if (tag === 'a') return 'link';
    if (tag === 'button' || tag === 'summary') return 'button';
    if (tag === 'select') return 'combobox';
    if (tag === 'textarea') return 'textbox';
    if (tag === 'input') {
      if (type === 'checkbox' || type === 'radio') return type;
      if (type === 'submit' || type === 'button' || type === 'reset' || type === 'image') return 'button';
      return 'textbox';
    }
    return 'generic';
  }

  /** 서버에 보일 type: 폼을 실제로 제출하는 단추만 「submit」, 단추는 「button」, 입력칸은 그 type. */
  function typeOf(tag, type, inForm) {
    tag = String(tag || '').toLowerCase();
    type = String(type || '').toLowerCase();
    if (tag === 'button' || (tag === 'input' && (type === 'submit' || type === 'image'))) {
      return inForm && (type === 'submit' || type === 'image' || type === '') ? 'submit' : 'button';
    }
    if (tag === 'input') return type || 'text';
    if (tag === 'textarea') return 'textarea';
    if (tag === 'select') return 'select';
    return '';
  }

  /** 주민등록번호 뒷자리는 휴대폰 밖으로 내보내지 않는다. */
  function mask(text) {
    return String(text == null ? '' : text).replace(/(\d{6})(\s*-?\s*)[1-8]\d{6}(?!\d)/g, '$1$2*******');
  }

  var api = { clip: clip, roleOf: roleOf, typeOf: typeOf, mask: mask };
  if (typeof root.document === 'undefined') {
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
    return;
  }
  if (root.__codiBrowser) return;
  var doc = root.document;
  var next = 1;

  function visible(el) {
    var rect = el.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return false;
    var style = root.getComputedStyle(el);
    return style.visibility !== 'hidden' && style.display !== 'none';
  }

  function nameOf(el) {
    var label = el.getAttribute('aria-label') || '';
    if (!label && el.labels && el.labels.length) label = el.labels[0].innerText;
    if (!label && el.tagName === 'INPUT' && /^(submit|button|reset)$/i.test(el.type)) label = el.value;
    if (!label) label = el.innerText || '';
    if (!label) label = el.getAttribute('placeholder') || el.getAttribute('title') || el.getAttribute('alt') || '';
    if (!label) { var img = el.querySelector && el.querySelector('img[alt]'); if (img) label = img.alt; }
    // 이름표를 잇지 않은 동그라미·네모는 바로 뒤 글이 이름이다.
    if (!label && /^(radio|checkbox)$/.test(el.type || '') && el.nextSibling) label = el.nextSibling.textContent;
    return clip(label, MAX_NAME);
  }

  function valueOf(el, type) {
    if (type === 'password') return '';
    if (el.tagName === 'SELECT') return clip(el.selectedOptions && el.selectedOptions[0] ? el.selectedOptions[0].text : '', MAX_NAME);
    if (type === 'checkbox' || type === 'radio') return el.checked ? 'checked' : '';
    if (el.isContentEditable) return clip(el.innerText, MAX_NAME);
    return 'value' in el && typeof el.value === 'string' && el.tagName !== 'BUTTON' ? clip(mask(el.value), MAX_NAME) : '';
  }

  /** 고르는 칸의 항목 글(고를 때 그 글을 그대로 쓴다). */
  function optionsOf(el) {
    var names = [];
    for (var i = 0; i < el.options.length && names.length < 60; i++) names.push(clip(el.options[i].text, 40));
    return names.join(' | ');
  }

  /** 그림으로 꾸민 동그라미·네모: 진짜 칸이 안 보이면 그 이름표를 누른다. */
  function hiddenChoiceLabel(el) {
    return el.tagName === 'LABEL' && el.control && /^(radio|checkbox)$/.test(el.control.type) && !visible(el.control);
  }

  function snapshot() {
    var elements = [];
    var nodes = doc.querySelectorAll(INTERACTIVE + ',label');
    for (var i = 0; i < nodes.length && elements.length < MAX_ELEMENTS; i++) {
      var el = nodes[i];
      if (el.disabled || !visible(el)) continue;
      if (el.tagName === 'LABEL' && !hiddenChoiceLabel(el)) continue;
      var ref = el.getAttribute('data-codi-ref');
      if (!ref) { ref = 'e' + next++; el.setAttribute('data-codi-ref', ref); }
      var tag = el.tagName.toLowerCase();
      var type = typeOf(tag, el.getAttribute('type') || (tag === 'button' ? 'submit' : ''), !!el.form);
      var item = { ref: ref, role: roleOf(tag, el.getAttribute('type'), el.getAttribute('role')), name: nameOf(el), type: type,
        value: valueOf(el, type) };
      if (el.name || el.id) item.field = clip(el.name || el.id, 60);
      if (tag === 'input' && /^(radio|checkbox)$/.test(type)) item.choice = clip(el.value, 40);
      if (tag === 'label') { item.field = clip(el.control.name || el.control.id, 60); item.choice = clip(el.control.value, 40); item.role = el.control.type; item.value = el.control.checked ? 'checked' : ''; }
      if (tag === 'select') item.options = optionsOf(el);
      if (tag === 'a') item.href = clip(el.href, 300);
      elements.push(item);
    }
    return {
      url: root.location.href, title: doc.title || '', loading: doc.readyState !== 'complete',
      text: clip(mask(doc.body ? doc.body.innerText : ''), MAX_TEXT), elements: elements
    };
  }

  function find(ref) {
    return doc.querySelector('[data-codi-ref="' + String(ref).replace(/["\\]/g, '') + '"]');
  }

  function click(ref) {
    var el = find(ref);
    if (!el) return { error: 'unknown_ref' };
    el.scrollIntoView({ block: 'center' });
    if (el.focus) el.focus();
    el.click();
    return { ok: true };
  }

  // React·Vue 페이지는 value를 바로 바꾸면 모른다: 원래 setter로 넣고 input·change를 알린다.
  function type(ref, text) {
    var el = find(ref);
    if (!el) return { error: 'unknown_ref' };
    return put(el, text);
  }

  function put(el, text) {
    if (el.type === 'password') return { error: 'password_field' };
    el.scrollIntoView({ block: 'center' });
    if (el.focus) el.focus();
    if (el.isContentEditable) {
      el.innerText = text;
    } else if (el.tagName === 'SELECT') {
      var at = -1;
      for (var i = 0; i < el.options.length; i++) {
        if (clip(el.options[i].text, 40) === clip(text, 40) || el.options[i].value === text) { at = i; break; }
      }
      if (at < 0) return { error: 'unknown_option' };
      el.selectedIndex = at;
    } else {
      var proto = el.tagName === 'TEXTAREA' ? root.HTMLTextAreaElement.prototype : root.HTMLInputElement.prototype;
      var setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
      setter.call(el, text);
    }
    el.dispatchEvent(new root.Event('input', { bubbles: true }));
    el.dispatchEvent(new root.Event('change', { bubbles: true }));
    return { ok: true };
  }

  /** 견줄 때는 띄어쓰기·하이픈·쉼표를 뺀다(전화번호·금액 칸이 스스로 꾸민 글도 같은 글로 본다). */
  function plain(text) {
    return String(text == null ? '' : text).replace(/[\s\-.,/()]/g, '').toLowerCase();
  }
  function holds(el, text) {
    if (!el) return false;
    if (el.tagName === 'SELECT') return true;
    var now = plain(el.isContentEditable ? el.innerText : el.value), want = plain(text);
    return !want || (!!now && (now.indexOf(want) >= 0 || want.indexOf(now) >= 0));
  }
  /** 쓴 글이 칸에 남아 있는가. 누르면 다른 검색 화면이 열리는 가짜 칸은 글이 남지 않는다. */
  function landed(ref, text) {
    var el = find(ref);
    return { ok: !!el && visible(el) && holds(el, text) };
  }

  function active() {
    var el = doc.activeElement;
    if (!el || el.readOnly || !(el.isContentEditable || el.tagName === 'TEXTAREA'
      || (el.tagName === 'INPUT' && !/^(button|submit|reset|image|checkbox|radio|file|range|color|password)$/.test(el.type)))) return null;
    return el;
  }
  /** 지금 커서가 있는 빈 칸에 쓴다(가짜 칸을 눌러 새로 열린 진짜 칸). 글이 이미 있는 칸은 덮지 않는다. */
  function typeHere(text) {
    var el = active();
    if (!el) return { ok: false };
    if (!holds(el, text)) {
      if (plain(el.isContentEditable ? el.innerText : el.value)) return { ok: false };
      put(el, text);
    }
    return { ok: holds(el, text) };
  }

  /** 지금 칸에서 Enter(검색 실행). 페이지가 스스로 처리하지 않으면 폼을 넘긴다. */
  function enter() {
    var el = active();
    if (!el) return { ok: false };
    function key(name) {
      return el.dispatchEvent(new root.KeyboardEvent(name, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true }));
    }
    var go = key('keydown');
    if (go) go = key('keypress');
    key('keyup');
    if (go && el.tagName === 'INPUT' && el.form) { if (el.form.requestSubmit) el.form.requestSubmit(); else el.form.submit(); }
    return { ok: true };
  }

  /** 화면이 바뀌었는지 견줄 표시(글 내용은 담지 않는다). */
  function mark() {
    var body = doc.body;
    return root.location.href + '|' + (body ? body.innerText.length : 0) + '|' + doc.querySelectorAll(INTERACTIVE).length
      + '|' + doc.querySelectorAll(':checked,[aria-expanded=true],[aria-selected=true],[aria-checked=true]').length;
  }

  /** 사용자가 직접 넣을 칸을 화면 가운데로 옮기고 테두리를 둘러 알려 준다. 누르지는 않는다. */
  function show(ref) {
    var el = find(ref);
    if (!el) return { error: 'unknown_ref' };
    el.scrollIntoView({ block: 'center' });
    el.style.outline = '4px solid #E8590C';
    el.style.outlineOffset = '3px';
    return { ok: true };
  }

  /** 화면 이어받기: 누른 자리가 고르는 칸(select)이면 항목을 돌려준다. 아니면 빈 것(그 자리를 손가락처럼 누른다). */
  function choicesAt(x, y) {
    var el = doc.elementFromPoint(x, y);
    if (el && el.tagName === 'LABEL' && el.control) el = el.control;
    if (!el || el.tagName !== 'SELECT' || el.disabled) return {};
    var ref = el.getAttribute('data-codi-ref');
    if (!ref) { ref = 'e' + next++; el.setAttribute('data-codi-ref', ref); }
    var names = [];
    for (var i = 0; i < el.options.length && names.length < 200; i++) names.push(clip(el.options[i].text, 40));
    return { ref: ref, name: nameOf(el), options: names };
  }

  root.__codiBrowser = { choicesAt: choicesAt, show: show, snapshot: snapshot, click: click, type: type,
    landed: landed, typeHere: typeHere, enter: enter, mark: mark };
})(typeof window !== 'undefined' ? window : globalThis);
