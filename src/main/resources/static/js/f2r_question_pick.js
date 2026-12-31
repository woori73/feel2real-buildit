/**
 * 변형문제 골라 받기(/library/pick). 앱과 웹이 같은 화면이다.
 * 영어: 교재 → 강 → 지문 → 유형을 골라 고른 문항만 받는다. 국어: 자료실의 국어 자료를 교재 → 단원 → 지문으로 골라 지문 한 벌씩 받는다.
 */
(function (root) {
  const won = (n) => Number(n).toLocaleString('ko-KR');
  const by = (a, b) => String(a).localeCompare(String(b), 'ko', { numeric: true });

  /** 고른 지문과 유형에 맞는 문항. off는 하나씩 눌러 뺀 문항이다. */
  function chosen(units, state) {
    return units.filter((u) => u.book === state.book && state.units.has(u.no)).sort((a, b) => a.no - b.no)
      .flatMap((u) => u.items.filter((i) => state.passages.has(`${u.no}-${i.passage}`) && state.types.has(i.type))
        .map((i) => ({ ...i, unit: u.no, price: u.price, off: !i.owned && state.off.has(i.id) })));
  }
  /** 받을 문항과 새로 낼 포인트. 이미 받은 문항은 값에서 뺀다. */
  function total(items) {
    const take = items.filter((i) => !i.off);
    const pay = take.filter((i) => !i.owned);
    return { take, pay, price: pay.reduce((sum, i) => sum + i.price, 0) };
  }
  /** 큰 단추에 쓸 글. */
  function buttonText(t, balance) {
    if (!t.take.length) return '문제를 골라 주세요';
    if (!t.pay.length) return '파일 다시 받기';
    if (t.price > balance) return `${won(t.price - balance)}포인트 충전하기`;
    return t.price ? `${won(t.price)}포인트로 받기` : '무료로 받기';
  }
  const helpers = { chosen, total, buttonText };
  if (typeof module !== 'undefined' && module.exports) { module.exports = helpers; return; }

  const $ = (id) => document.getElementById(id);
  let data = { units: [], types: [], balance: 0 };
  let korean = [];
  let subject = '영어';
  const state = { book: null, units: new Set(), passages: new Set(), types: new Set(), off: new Set() };
  const kor = { book: null, unit: null, picks: new Set() };
  let busy = false;

  function el(tag, text, className) {
    const node = document.createElement(tag);
    if (text != null) node.textContent = text;
    if (className) node.className = className;
    return node;
  }
  function chip(text, on, press, small) {
    const b = el('button', text);
    b.type = 'button';
    b.setAttribute('aria-pressed', String(!!on));
    if (small) b.append(el('small', small));
    b.addEventListener('click', () => { say(''); press(); draw(); });
    return b;
  }
  const flip = (set, value) => () => (set.has(value) ? set.delete(value) : set.add(value));
  function chips(list) { const box = el('div', null, 'chips'); box.append(...list); return box; }
  function everything(button, set, values) {
    const full = values.length > 0 && values.every((v) => set.has(v));
    button.textContent = full ? '모두 빼기' : '모두 고르기';
    button.type = 'button';
    button.className = 'all';
    button.onclick = () => { say(''); values.forEach((v) => (full ? set.delete(v) : set.add(v))); draw(); };
    return button;
  }
  function say(text, bad) { $('notice').textContent = text; $('notice').className = bad ? 'bad' : ''; }
  async function call(url, body) {
    const res = await root.fetchAuth(url, body === undefined ? { redirectOnForbidden: false }
      : { method: 'POST', redirectOnForbidden: false, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    const answer = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(answer.message || '처리하지 못했습니다. 잠시 뒤 다시 해 주세요.');
    return answer;
  }

  const picks = () => (subject === '국어' ? korean.filter((i) => kor.picks.has(i.id)) : chosen(data.units, state));

  function drawEnglish() {
    const books = [...new Set(data.units.map((u) => u.book))];
    if (!books.includes(state.book)) state.book = books[0] ?? null;
    const units = data.units.filter((u) => u.book === state.book).sort((a, b) => a.no - b.no);
    const prices = [...new Set(units.map((u) => u.price))];
    $('lead').textContent = '필요한 문제만 고릅니다.' + (prices.length === 1 ? ` 1문항 ${won(prices[0])}포인트` : '');
    $('unitTitle').textContent = '2. 강';
    $('passageTitle').textContent = '3. 지문';
    $('books').replaceChildren(...books.map((b) => chip(b, b === state.book, () => {
      if (b === state.book) return;
      state.book = b;
      [state.units, state.passages, state.off].forEach((s) => s.clear());
    })));
    $('units').replaceChildren(...units.map((u) => chip(`${u.no}강`, state.units.has(u.no), () => {
      flip(state.units, u.no)();
      [...state.passages].filter((p) => p.startsWith(`${u.no}-`)).forEach((p) => state.passages.delete(p));
    }, u.visible ? null : '숨김')));
    const open = units.filter((u) => state.units.has(u.no));
    $('passages').replaceChildren(...(open.length ? open.flatMap((u) => {
      const keys = [...new Set(u.items.map((i) => i.passage))].sort((a, b) => a - b).map((p) => `${u.no}-${p}`);
      const head = el('h3', `${u.no}강`);
      head.append(everything(el('button'), state.passages, keys));
      return [head, chips(keys.map((k) => chip(`${k.split('-')[1]}번`, state.passages.has(k), flip(state.passages, k))))];
    }) : [el('p', '강을 고르면 지문이 나옵니다.', 'empty')]));
    const used = data.types.filter((t) => units.some((u) => u.items.some((i) => i.type === t.code)));
    everything($('allTypes'), state.types, used.map((t) => t.code));
    for (const written of [false, true]) {
      $(written ? 'written' : 'choice').replaceChildren(...used.filter((t) => t.written === written)
        .map((t) => chip(t.label, state.types.has(t.code), flip(state.types, t.code))));
    }
    const label = Object.fromEntries(data.types.map((t) => [t.code, t.label]));
    const groups = new Map();
    picks().forEach((i) => {
      const key = `${i.unit}강 ${i.passage}번`;
      groups.set(key, [...(groups.get(key) || []), i]);
    });
    $('picked').replaceChildren(...(groups.size ? [...groups].flatMap(([key, items]) => {
      const head = el('h3', key);
      head.append(el('span', `${items.filter((i) => !i.off).length}문항`));
      return [head, chips(items.map((i) => {
        const b = chip(label[i.type] + (i.owned ? ' 받음' : ''), !i.off, i.owned ? () => {} : flip(state.off, i.id));
        b.classList.toggle('own', i.owned);
        b.classList.toggle('off', i.off);
        return b;
      }))];
    }) : [el('p', '고른 문제가 여기에 모입니다. 필요 없는 것은 눌러서 뺍니다.', 'empty')]));
  }

  function drawKorean() {
    const books = [...new Set(korean.map((i) => i.book || '그 밖의 자료'))].sort(by);
    if (!books.includes(kor.book)) kor.book = books[0] ?? null;
    const inBook = korean.filter((i) => (i.book || '그 밖의 자료') === kor.book);
    const units = [...new Set(inBook.map((i) => i.unit).filter(Boolean))].sort(by);
    if (!units.includes(kor.unit)) kor.unit = units[0] ?? null;
    $('lead').textContent = '필요한 지문만 고릅니다. 지문 하나에 문제와 해설이 한 벌입니다.';
    $('unitTitle').textContent = '2. 단원';
    $('passageTitle').textContent = '3. 지문 · 작품';
    $('unitBox').hidden = !units.length;
    $('books').replaceChildren(...books.map((b) => chip(b, b === kor.book, () => { kor.book = b; })));
    $('units').replaceChildren(...units.map((u) => chip(u, u === kor.unit, () => { kor.unit = u; })));
    $('passages').replaceChildren(chips(inBook.filter((i) => !units.length || i.unit === kor.unit).map((i) => {
      const about = [i.questionCount > 0 ? `${i.questionCount}문항` : null, i.owned ? '받음' : i.price ? `${won(i.price)}포인트` : '무료'];
      const b = chip(i.title, kor.picks.has(i.id), flip(kor.picks, i.id), about.filter(Boolean).join(' · '));
      if (i.owned) { b.classList.add('own'); b.disabled = true; }
      return b;
    })));
    $('picked').replaceChildren(chips(picks().map((i) => chip(i.title, true, flip(kor.picks, i.id), i.price ? `${won(i.price)}포인트` : '무료'))));
    if (!picks().length) $('picked').replaceChildren(el('p', '고른 지문이 여기에 모입니다. 필요 없는 것은 눌러서 뺍니다.', 'empty'));
    const mine = korean.filter((i) => i.owned);
    $('mine').replaceChildren(...mine.map((i) => {
      const li = el('li', i.title), acts = el('div');
      const link = (text, href) => { const a = el('a', text); a.href = href; acts.append(a); };
      link('문제지', `/points/products/${i.id}.pdf`);
      if (Number(i.answer)) link('정답과 해설', `/points/products/${i.id}/answer.pdf`);
      li.append(acts);
      return li;
    }));
    $('mineBox').hidden = !mine.length;
  }

  function draw() {
    const names = [data.units.length ? '영어' : null, korean.length ? '국어' : null].filter(Boolean);
    if (!names.includes(subject)) subject = names[0] || '영어';
    const isKorean = subject === '국어';
    $('subjects').hidden = names.length < 2;
    $('subjects').replaceChildren(...names.map((s) => chip(s, s === subject, () => { subject = s; }, s === '영어' ? '문항별로' : '지문별로')));
    $('unitBox').hidden = false;
    $('typeBox').hidden = isKorean;
    $('mineBox').hidden = true;
    (isKorean ? drawKorean : drawEnglish)();
    const t = total(picks());
    $('sum').textContent = isKorean ? `지문 ${t.take.length}개 ${won(t.price)}포인트` : `${t.take.length}문항 ${won(t.price)}포인트`;
    $('balance').textContent = won(data.balance);
    $('get').disabled = busy || !t.take.length;
    $('get').textContent = !names.length ? '자료를 준비하고 있습니다' : busy ? '파일을 만들고 있습니다' : buttonText(t, data.balance);
  }

  function download(href) {
    const a = el('a');
    a.href = href;
    a.download = '';
    document.body.append(a);
    a.click();
    a.remove();
  }
  async function get() {
    const t = total(picks());
    if (t.price > data.balance) { root.location.href = '/points#charge'; return; }
    const what = subject === '국어' ? `지문 ${t.pay.length}개를` : `${t.pay.length}문항을`;
    if (t.price && !root.confirm(`${won(t.price)}포인트를 쓰고 ${what} 받을까요?`)) return;
    busy = true;
    draw();
    try {
      if (subject === '국어') {
        for (const i of t.pay) { await call(`/api/points/products/${i.id}/buy`, {}); kor.picks.delete(i.id); }
        await load();
        say('받았습니다. 「받은 자료」에서 문제지와 해설을 여세요.');
      } else {
        if (t.pay.length) await call('/api/library/pick', { items: t.pay.map((i) => i.id), points: t.price });
        await load();
        download('/library/pick.pdf?items=' + t.take.map((i) => i.id).join(','));
        say('문제와 해설을 한 파일로 받았습니다.');
      }
    } catch (e) {
      await load().catch(() => {});
      say(e.message, true);
    }
    busy = false;
    draw();
  }
  async function load() {
    const [english, library] = await Promise.all([call('/api/library/pick'), call('/api/library')]);
    data = english;
    korean = library.items.filter((i) => i.subject === '국어' && (i.onShelf || i.owned))
      .map((i) => ({ ...i, owned: !!Number(i.owned) }));
  }
  $('get').addEventListener('click', get);
  load().then(draw).catch((e) => { say(e.message, true); $('get').textContent = '화면을 새로 고쳐 주세요'; });
})(typeof window === 'undefined' ? globalThis : window);
