(() => {
  'use strict';
  const api = '/api/dashboard/codi-agent/catalog/templates';
  const dialog = document.getElementById('codiExplore');
  const panel = document.getElementById('codiTemplatePanel');
  if (!dialog || !panel) return;
  const types = {PARENT_NOTICE:'학부모 안내문', ATTENDANCE:'출결 안내', TUITION:'수납 안내',
    CHECKLIST:'업무 체크리스트', HOMEPAGE:'홈페이지 섹션'};
  const labels = {PRIVATE:'비공개', PUBLIC:'둘러보기에 올리기', CONTRACT:'지점 고정'};
  let session = null;
  let revision = 0;
  let refreshCatalog = () => {};

  function el(tag, text, className) {
    const node = document.createElement(tag);
    if (text) node.textContent = text;
    if (className) node.className = className;
    return node;
  }
  function button(text, fn) {
    const node = el('button', text);
    node.type = 'button';
    node.addEventListener('click', fn);
    return node;
  }
  async function request(path = '', method = 'GET', body) {
    const options = {method, cache:'no-store', credentials:'same-origin'};
    if (body) {
      options.headers = {'Content-Type':'application/json'};
      options.body = JSON.stringify(body);
    }
    const response = await fetch(api + path, options);
    if (response.ok) return response.json();
    const error = await response.json().catch(() => ({}));
    throw new Error(error.message || error.detail || (response.status === 404 ? '이 틀을 찾을 수 없어요.' : '잠시 뒤 다시 시도해 주세요.'));
  }
  function reset() {
    revision++;
    panel.replaceChildren();
    panel.hidden = true;
  }
  function show(title) {
    revision++;
    const heading = el('h3', title);
    heading.tabIndex = -1;
    const message = el('p');
    message.setAttribute('role', 'status');
    panel.replaceChildren(button('목록으로', reset), heading, message);
    panel.hidden = false;
    heading.focus();
    return {at:revision, message};
  }
  async function busy(control, view, update) {
    control.disabled = true;
    try { await update(); }
    catch (error) { if (view.at === revision) view.message.textContent = error.message; }
    finally { control.disabled = false; }
  }
  function outline(sentences) {
    const list = el('ol', '', 'codi-template-outline');
    for (const sentence of sentences) list.append(el('li', sentence));
    return list;
  }
  function open(card) {
    if (!dialog.open) dialog.showModal();
    const view = show(card.title);
    const preview = outline(card.outline);
    const adapt = button('우리 학원 버전으로', () => busy(adapt, view, async () => {
      view.message.textContent = '우리 학원 초안을 만들고 있어요.';
      const draft = await request('/' + card.id + '/adapt', 'POST');
      if (view.at !== revision) return;
      view.message.textContent = '';
      const result = show('우리 학원 초안');
      const text = el('p', draft.body, 'codi-template-result');
      const approve = button('승인하고 저장', () => busy(approve, result, async () => {
        const copy = await request('/' + card.id + '/approve', 'POST', {body:draft.body, approval:draft.approval});
        if (result.at !== revision) return;
        const complete = show('우리 학원에 저장했어요');
        panel.append(el('p', copy.body, 'codi-template-result'), sourceLink(copy));
        complete.message.textContent = '';
        refreshCatalog();
      }));
      panel.append(text, approve);
    }));
    panel.append(preview, adapt);
  }
  function sourceLink(value) {
    const link = el('a', '출처');
    link.href = value.sourceUrl;
    return link;
  }
  function row(card) {
    const article = el('article', '', 'codi-task-card');
    if (card.pinned) article.append(el('small', '지점 고정'));
    article.append(el('h3', card.title), el('p', card.outline[0]));
    const footer = el('div', '', 'codi-task-foot');
    if (Number.isSafeInteger(card.count) && card.count >= 10) footer.append(el('span', card.count + '명이 맡겼어요'));
    footer.append(button('우리 학원 버전으로', () => open(card)));
    article.append(footer);
    return article;
  }
  function editor(canPin, card = null) {
    const view = show(card ? '저장한 틀 수정' : '새 틀 만들기');
    const form = el('form');
    const type = el('label', '종류');
    const select = el('select');
    for (const [kind, name] of Object.entries(types)) select.add(new Option(name, kind));
    select.value = card?.kind || 'PARENT_NOTICE';
    type.append(select);
    const content = el('label', card ? '바꿀 문구' : '틀로 쓸 문구');
    const input = el('textarea');
    input.required = !card;
    input.maxLength = 16000;
    input.rows = 7;
    content.append(input);
    const visibility = el('fieldset');
    visibility.append(el('legend', '공개 범위'));
    for (const [mode, label] of Object.entries(labels)) {
      if (mode === 'CONTRACT' && !canPin) continue;
      const wrapper = el('label', label);
      const radio = el('input');
      radio.type = 'radio';
      radio.name = 'visibility';
      radio.value = mode;
      radio.checked = mode === (card?.visibility || 'PRIVATE');
      wrapper.prepend(radio);
      visibility.append(wrapper);
    }
    const preview = el('div');
    if (card) preview.append(outline(card.outline));
    const check = button('틀 미리보기', () => busy(check, view, async () => {
      const parts = await request('/outline', 'POST', {kind:select.value, source:input.value});
      if (view.at === revision) preview.replaceChildren(outline(parts));
    }));
    const save = el('button', '틀 저장');
    form.addEventListener('submit', event => {
      event.preventDefault();
      void busy(save, view, async () => {
        const payload = {kind:select.value, source:input.value.trim() || null,
          visibility:new FormData(form).get('visibility')};
        const saved = await request(card ? '/' + card.id : '', card ? 'PUT' : 'POST', payload);
        if (view.at !== revision) return;
        input.value = '';
        const complete = show(saved.visibility === 'PRIVATE' ? '비공개 틀을 저장했어요' : '둘러보기에 틀을 올렸어요');
        panel.append(outline(saved.outline));
        complete.message.textContent = '';
        refreshCatalog();
      });
    });
    form.append(type, content, el('p', '공유할 때는 문장 뼈대와 순서만 저장됩니다.'), visibility, check, save, preview);
    panel.append(form);
  }
  function manage(data) {
    const view = show('내 틀과 사본');
    panel.append(button('새 틀 만들기', () => editor(data.canPin)));
    for (const card of data.own) {
      panel.append(button(`${card.title} · ${labels[card.visibility]}`, () => editor(data.canPin, card)));
    }
    for (const copy of data.saved) {
      const details = el('details');
      details.append(el('summary', copy.title), el('p', copy.body, 'codi-template-result'), sourceLink(copy));
      panel.append(details);
    }
    if (!data.own.length && !data.saved.length) view.message.textContent = '저장한 틀이 없어요.';
  }
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (next === session) return;
    session = next;
    reset();
    const source = new URLSearchParams(location.search).get('template');
    if (!next || !source || !/^[0-9a-f-]{36}$/i.test(source)) return;
    void request('/' + encodeURIComponent(source)).then(card => {
      if (session === next) open(card);
    }).catch(error => {
      if (session !== next) return;
      if (!dialog.open) dialog.showModal();
      show('출처').message.textContent = error.message;
    });
  });
  dialog.addEventListener('close', reset);
  window.CodiCatalogTemplates = {load:request, manage, row, reset,
    onChange: callback => { refreshCatalog = callback; }};
})();
