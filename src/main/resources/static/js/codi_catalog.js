(() => {
  'use strict';
  const api = '/api/dashboard/codi-agent/catalog';
  const chips = '추천 학원 혜택 쇼핑 출장 행사 사람 홍보 문화 건강 일 공부 운세 수강료 시험 생활 일정'.split(' ');
  const connections = {READY:'바로 돼요', APPROVAL:'승인 한 번', FIRST_LOGIN:'처음 한 번 연결', ACADEMY_PC:'학원 PC'};
  const sites = {hometax:/홈택스/, crefia:/여신(?:금융)?협회/, 'card-company':/카드사|(?:국민|신한|우리|현대|삼성|롯데|하나|비씨|농협)카드/};
  function connection(card, facts) {
    if (!sites[card.id]) return card.connect;
    const active = facts.some(fact => typeof fact === 'string' && sites[card.id].test(fact)
      && /(?:비밀번호|로그인 기록|공동인증서) 있음/.test(fact)
      && !/사용 꺼짐|만료됨|만료 지남|(?:^|\s)-\d+일 남음/.test(fact));
    return active ? 'APPROVAL' : 'FIRST_LOGIN';
  }
  const dialog = document.getElementById('codiExplore');
  if (!dialog) return;
  const list = dialog.querySelector('.codi-catalog-list');
  const nav = dialog.querySelector('nav');
  const field = document.getElementById('codiWorkCommand');
  const templates = window.CodiCatalogTemplates;
  const manage = document.getElementById('codiTemplateManage');
  const el = (tag, text, cls) => {
    const node = document.createElement(tag);
    if (text) node.textContent = text;
    if (cls) node.className = cls;
    return node;
  };
  let owner = null, request = null, chip = '추천';
  async function load() {
    if (!owner) throw new Error('signed out');
    if (!request) {
      const pending = Promise.all([
        fetch(api, {cache:'no-store'}).then(r => {
          if (!r.ok) throw new Error('catalog unavailable');
          return r.json();
        }),
        fetch('/api/codi/vault/facts', {cache:'no-store'}).then(r => r.ok ? r.json() : null)
          .then(data => Array.isArray(data?.facts) ? data.facts : []).catch(() => []),
        templates?.load().catch(() => null)
      ]).then(([data, facts, templateData]) => ({...data, facts, templateData}));
      request = pending;
      pending.catch(() => { if (request === pending) request = null; });
    }
    return request;
  }
  function choose(card) {
    if (!owner || field.readOnly || field.disabled) return;
    if (dialog.open) dialog.close();
    field.value = card.startText;
    field.dispatchEvent(new Event('input', {bubbles:true}));
    field.focus();
    void fetch(api+'/'+encodeURIComponent(card.id)+'/start', {
      method:'POST', headers:{'Content-Type':'application/json'}, body:'{}'
    }).catch(() => {});
  }
  function cardNode(card, data, personal) {
    const article = el('article', '', 'codi-task-card');
    if (personal) article.append(el('small','원장님 대화에서'));
    article.append(el('h3',card.title), el('p',card.desc));
    const footer = el('div','','codi-task-foot');
    footer.append(el('span',connections[connection(card,data.facts)]));
    const count = data.counts[card.id];
    if (!personal && Number.isSafeInteger(count) && count >= 10) footer.append(el('span',count+'명이 맡겼어요'));
    const button = el('button','시작');
    button.type = 'button';
    button.setAttribute('aria-label',card.title+' 시작');
    button.addEventListener('click',() => choose(card));
    footer.append(button);
    article.append(footer);
    return article;
  }
  function ordered(data) {
    const personal = data.personal.map(id => data.cards.find(c => c.id === id)).filter(Boolean);
    return [...personal, ...data.cards.filter(c => !data.personal.includes(c.id))];
  }
  function render(data) {
    nav.replaceChildren();
    const available = data.templateData?.cards || [];
    const categories = [...chips];
    if (data.cards.some(c => c.chip === '위키')) categories.push('위키');
    if (available.length) categories.push('공유한 틀');
    manage.hidden = !data.templateData;
    if (data.templateData) manage.onclick = () => templates.manage(data.templateData);
    for (const name of categories) {
      const button = el('button',name);
      button.type = 'button';
      button.setAttribute('aria-pressed',String(name === chip));
      button.addEventListener('click',() => {
        chip = name;
        templates?.reset();
        render(data);
        [...nav.children].find(b => b.textContent === name)?.focus();
      });
      nav.append(button);
    }
    const shown = ordered(data).filter(c => chip === '추천' || c.chip === chip);
    const builtin = shown.map(c => cardNode(c,data,data.personal.includes(c.id)));
    const pinned = chip === '추천' ? available.filter(c => c.pinned).map(templates.row) : [];
    const shared = chip === '공유한 틀' ? available.map(templates.row)
      : chip === '추천' ? available.filter(c => !c.pinned).map(templates.row) : [];
    list.replaceChildren(...pinned, ...builtin, ...shared);
  }
  // 개인 비서 화면에는 둘러보기 버튼이 없다(학원 업무 카드).
  document.getElementById('codiExploreOpen')?.addEventListener('click',async () => {
    document.getElementById('codiDrawer').close();
    chip = '추천';
    nav.replaceChildren();
    list.replaceChildren(el('p','불러오는 중…'));
    dialog.showModal();
    const current = owner;
    request = null;
    try {
      const data = await load();
      if (current === owner && dialog.open) render(data);
    } catch {
      if (current === owner && dialog.open) list.replaceChildren(el('p','목록을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.'));
    }
  });
  document.getElementById('codiExploreClose').addEventListener('click',() => dialog.close());
  templates?.onChange(async () => {
    request = null;
    const current = owner;
    try {
      const data = await load();
      if (current === owner && dialog.open) render(data);
    } catch { /* Leave the displayed save receipt readable. */ }
  });
  window.addEventListener('codi-session',event => {
    const next = event.detail?.principal || null;
    if (next === owner) return;
    owner = next;
    request = null;
    if (dialog.open) dialog.close();
    list.replaceChildren();
    nav.replaceChildren();
  });
  window.CodiCatalog = {async recommend(row, insert) {
    const current = owner;
    try {
      const data = await load();
      if (current !== owner || !row.isConnected) return;
      const group = el('section','','codi-task-recommend');
      group.setAttribute('aria-label','추천하는 일');
      const pinned = (data.templateData?.cards || []).filter(c => c.pinned).slice(0,3);
      for (const card of pinned) group.append(templates.row(card));
      for (const card of ordered(data).slice(0,3 - pinned.length)) group.append(cardNode(card,data,data.personal.includes(card.id)));
      insert(group);
    } catch { /* The greeting remains usable without recommendations. */ }
  }};
})();
