/** 자료실(/library): 학년·과목·교재로 찾고 포인트로 받는다. 한 번 받은 자료는 다시 무료다. */
(function (root) {
  const won = (n) => Number(n).toLocaleString('ko-KR');
  const GRADES = { 7: '중1', 8: '중2', 9: '중3', 10: '고1', 11: '고2', 12: '고3' };
  const FILTERS = ['grade', 'subject', 'book', 'unit'];
  const byNumber = (a, b) => String(a).localeCompare(String(b), 'ko', { numeric: true });

  /** 앞에서 고른 것에 맞는 값만 다음 칸에 보인다. 고른 값이 목록에 없으면 「전체」로 돌린다. */
  function options(items, picked) {
    const out = {};
    const chosen = {};
    let rest = items;
    for (const key of FILTERS) {
      let values = [...new Set(rest.map((i) => i[key]).filter((v) => v != null))];
      if (key === 'grade') values.sort((a, b) => a - b);
      // 강·단원은 교재가 하나로 정해졌을 때만 고른다
      if (key === 'unit') values = new Set(rest.map((i) => i.book)).size === 1 && values.length > 1 ? values.sort(byNumber) : [];
      out[key] = values;
      const pick = values.find((v) => String(v) === String(picked[key]));
      if (pick != null) { chosen[key] = pick; rest = rest.filter((i) => i[key] === pick); }
    }
    return { values: out, chosen, items: rest };
  }
  function subText(i) {
    return [GRADES[i.grade], i.subject, i.book, i.unit, i.kind, i.questionCount > 0 ? `${i.questionCount}문항` : null, Number(i.hwpx) ? '한글 파일 포함' : null].filter(Boolean).join(' · ');
  }
  const priceText = (price) => (Number(price) === 0 ? '무료로 받기' : `${won(price)}포인트로 받기`);
  /** 내 의뢰 한 줄 아래에 보이는 진행 상태. */
  function orderText(o) {
    if (o.status === 'SENT') return `${o.count}문항 · 완성했습니다`;
    if (o.status === 'REFUNDED') return `${won(o.price)}포인트를 돌려드렸습니다${o.reply ? ' · ' + o.reply : ''}`;
    return `${o.count}문항 · 만들고 있습니다`;
  }
  const helpers = { options, subText, priceText, orderText };
  if (typeof module !== 'undefined' && module.exports) { module.exports = helpers; return; }

  const $ = (id) => document.getElementById(id);
  const TABS = ['Find', 'Mine', 'Order'].filter((t) => $('tab' + t));
  let data = { items: [], balance: 0 };
  let tab = 'Find';
  let picked = {};
  try { picked = JSON.parse(localStorage.getItem('libraryPick')) || {}; } catch (e) { /* 저장된 것이 없으면 전체 */ }

  function el(tag, text, className) {
    const node = document.createElement(tag);
    if (text != null) node.textContent = text;
    if (className) node.className = className;
    return node;
  }
  function link(text, href, plain) { const a = el('a', text, 'button' + (plain ? ' plain' : '')); a.href = href; return a; }
  function say(text, bad) { $('notice').textContent = text; $('notice').className = bad ? 'bad' : ''; }
  async function call(url, body) {
    const res = await root.fetchAuth(url, body === undefined ? { redirectOnForbidden: false }
      : body instanceof FormData ? { method: 'POST', redirectOnForbidden: false, body }
      : { method: 'POST', redirectOnForbidden: false, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    const answer = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(answer.message || '처리하지 못했습니다. 잠시 뒤 다시 해 주세요.');
    return answer;
  }

  async function buy(item, button) {
    if (item.price > data.balance) {
      say(`${won(item.price - data.balance)}포인트가 모자랍니다. `, true);
      const go = el('a', '포인트 모으기'); go.href = '/points#charge';
      $('notice').append(go);
      $('notice').scrollIntoView({ block: 'nearest' });
      return;
    }
    if (item.price > 0 && !confirm(`${won(item.price)}포인트를 쓰고 「${item.title}」 자료를 받을까요?`)) return;
    button.disabled = true;
    try {
      await call(`/api/points/products/${item.id}/buy`, {});
      await load();
      say('받았습니다. 「자료 열기」를 눌러 주세요.');
    } catch (e) { say(e.message, true); button.disabled = false; }
  }

  function card(item) {
    const li = el('li');
    if (item.preview) {
      const look = el('button', null, 'thumb');
      look.type = 'button';
      look.setAttribute('aria-label', `${item.title} 첫 쪽 보기`);
      const img = el('img');
      img.loading = 'lazy'; img.alt = ''; img.src = `/points/products/${item.id}/preview.jpg`;
      look.append(img);
      look.addEventListener('click', () => { $('lookImage').src = img.src; $('look').showModal(); });
      li.append(look);
    }
    const body = el('div');
    body.append(el('b', item.title), el('small', subText(item)));
    const acts = el('div', null, 'acts');
    if (item.owned) {
      acts.append(link('자료 열기', `/points/products/${item.id}.pdf`));
      if (item.answer) acts.append(link('정답', `/points/products/${item.id}/answer.pdf`, true));
      if (Number(item.hwpx)) acts.append(link('한글 파일 받기', `/points/products/${item.id}/file.hwpx`, true));
    } else {
      const get = el('button', priceText(item.price));
      get.type = 'button';
      get.addEventListener('click', () => buy(item, get));
      acts.append(get);
    }
    body.append(acts);
    li.append(body);
    return li;
  }

  function draw() {
    const mine = tab === 'Mine', order = tab === 'Order';
    const shelf = data.items.filter((i) => (mine ? i.owned : i.onShelf));
    const view = options(shelf, mine ? {} : picked);
    FILTERS.forEach((key) => {
      const select = $('f' + key[0].toUpperCase() + key.slice(1));
      select.replaceChildren(...[['', '전체'], ...view.values[key].map((v) => [v, key === 'grade' ? GRADES[v] : v])].map(([v, text]) => {
        const o = el('option', text); o.value = v; return o;
      }));
      select.value = view.chosen[key] == null ? '' : String(view.chosen[key]);
    });
    $('unitBox').hidden = !view.values.unit.length;
    $('filters').hidden = tab !== 'Find' || !shelf.length;
    $('items').hidden = order;
    if ($('order')) $('order').hidden = !order;
    $('balance').textContent = won(data.balance);
    TABS.forEach((t) => $('tab' + t).setAttribute('aria-pressed', String(t === tab)));
    $('items').replaceChildren(...(view.items.length ? view.items.map(card)
      : [el('li', mine ? '아직 받은 자료가 없습니다.' : '자료를 준비하고 있습니다. 올라오면 여기에 보입니다.', 'empty')]));
  }
  async function load() { data = await call('/api/library'); draw(); }

  FILTERS.forEach((key) => $('f' + key[0].toUpperCase() + key.slice(1)).addEventListener('change', (e) => {
    picked = { ...picked, [key]: e.target.value };
    localStorage.setItem('libraryPick', JSON.stringify(picked));
    draw();
  }));
  TABS.forEach((t) => $('tab' + t).addEventListener('click', () => { tab = t; say(''); draw(); }));

  // 원장·강사의 학교별 제작 의뢰
  async function loadOrders() {
    const { orders } = await call('/api/library/orders');
    $('orderMine').hidden = !orders.length;
    $('orderRows').replaceChildren(...orders.map((o) => {
      const li = el('li'), text = el('div'), acts = el('div', null, 'acts');
      text.append(el('b', `${o.school} ${o.subject} ${o.term}`), el('small', orderText(o)));
      acts.append(...o.files.map((f) => link(f.kind === 'ANSWER' ? '해설지' : '문제지', `/api/library/orders/files/${f.id}`, f.kind === 'ANSWER')));
      li.append(text, acts);
      return li;
    }));
  }
  if ($('order')) {
    if (location.hash === '#order') tab = 'Order';
    loadOrders().catch((e) => say(e.message, true));
    $('orderForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const form = e.target, send = form.querySelector('button[type=submit]');
      const count = form.elements.count.selectedOptions[0].textContent;
      if (!confirm(`${form.elements.school.value} ${form.elements.subject.value} · ${count}\n의뢰할까요?`)) return;
      send.disabled = true;
      say('보내고 있습니다…');
      try {
        await call('/api/library/orders', new FormData(form));
        form.reset();
        await Promise.all([load(), loadOrders()]);
        say('의뢰를 받았습니다. 완성되면 「내 의뢰」에서 내려받을 수 있습니다.');
      } catch (err) { say(err.message, true); }
      send.disabled = false;
      $('notice').scrollIntoView({ block: 'center' });
    });
  }
  $('lookClose').addEventListener('click', () => $('look').close());
  load().catch((e) => say(e.message, true));
})(typeof window === 'undefined' ? globalThis : window);
