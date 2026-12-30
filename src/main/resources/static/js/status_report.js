// 「2월 면세사업자 신고」 화면: 장부로 채운 숫자를 국세청 서식 순서로 보여 주고, 장부에 없는 숫자만 받는다. 제출은 홈택스에서 본인이 한다.
(function (root) {
  'use strict';
  const API = '/api/tutor/easy/status-report';
  const num = n => Number(n).toLocaleString('ko-KR');

  // [이름, 단위, 도움말, 소수 허용]
  const FIELDS = {
    cashReceiptSales: ['현금영수증 매출 합계', '원', '홈택스의 현금영수증 매출 조회에 나온 한 해 합계예요.'],
    roomArea: ['강의실 넓이', '㎡', '1평은 약 3.3㎡예요.', true], roomCount: ['강의실 수', '개'],
    officeArea: ['사무실 넓이', '㎡', '', true], deskCount: ['책상 수', '개'],
    loungeArea: ['휴게실 등 넓이', '㎡', '', true], busCount: ['통학버스 수', '대'], courseCount: ['강좌 수', '개'],
    teacherCount: ['강사 수', '명', '급여를 준 강사만 적어요.'], teacherPay: ['강사 한 해 급여', '원'],
    staffCount: ['그 밖의 직원 수', '명'], staffPay: ['그 밖의 직원 한 해 급여', '원'],
    employmentSupport: ['고용보험 등 지원금', '원'], deposit: ['임차 보증금', '원'],
    carCost: ['차량 유지비', '원'], electricCost: ['전기료', '원', '관리비에 들어 있으면 고지서의 전기료를 더해 적어요.']
  };
  // 장부가 비어 있을 때만 받는 한 해 합계
  Object.assign(FIELDS, {
    'totals.cardSales': ['신용카드 매출 합계', '원', '홈택스의 신용카드 매출 조회에 나온 한 해 합계예요.'],
    'totals.invoiceSales': ['계산서 발행 합계', '원', '발행한 적이 없으면 0이에요.'],
    'totals.otherSales': ['그 밖의 매출 합계', '원', '계좌로 받고 현금영수증을 끊지 않은 수입이에요.'],
    'totals.etcIncome': ['위 매출 가운데 수강료가 아닌 수입', '원', '지원금이나 교재비가 있으면 그 금액이에요.'],
    'totals.rent': ['한 해 임차료', '원'], 'totals.books': ['교재 구입비', '원'], 'totals.ads': ['광고비', '원'],
    'totals.gotTaxInvoice': ['받은 세금계산서 합계', '원'], 'totals.gotInvoice': ['받은 계산서 합계', '원'],
    'totals.gotCard': ['카드·현금영수증으로 쓴 비용 합계', '원', '사업에 쓴 것만 적어요.']
  });
  const TYPED = [['한 해 매출', ['totals.cardSales', 'cashReceiptSales', 'totals.invoiceSales', 'totals.otherSales', 'totals.etcIncome', 'employmentSupport']],
    ['한 해 비용', ['totals.rent', 'totals.books', 'totals.ads', 'totals.gotTaxInvoice', 'totals.gotInvoice', 'totals.gotCard']]];
  const ACADEMY_ONLY = ['totals.etcIncome', 'totals.rent', 'totals.books', 'totals.ads'];
  const GROUPS = [['수입', ['cashReceiptSales', 'employmentSupport']],
    ['시설 (12월 31일 기준)', ['roomArea', 'roomCount', 'officeArea', 'deskCount', 'loungeArea', 'busCount', 'courseCount']],
    ['직원', ['teacherCount', 'teacherPay', 'staffCount', 'staffPay']],
    ['비용', ['deposit', 'carCost', 'electricCost']]];
  const STEPS = ['홈택스에 로그인하고 「사업장현황신고」를 검색해 엽니다.', '연도와 사업자등록번호가 맞는지 봅니다.',
    '학원사업자 수입금액 검토표에 시설, 직원, 교습현황을 적습니다.', '수입금액 구성과 적격증명 칸에 위 숫자를 적습니다.',
    '합계가 맞는지 보고 직접 제출한 뒤 접수증을 받아 둡니다.'];
  const OTHER_STEPS = [STEPS[0], STEPS[1], STEPS[3], STEPS[4]];

  /** 받을 칸 묶음. 장부가 비어 있으면 매출·비용 합계도 받는다. */
  function groups(r) {
    return (r.typed ? TYPED.concat(GROUPS.slice(1)) : GROUPS).map(([title, keys]) => [title, keys.filter(k => r.academy
      || k === 'cashReceiptSales' || k.startsWith('totals.') && !ACADEMY_ONLY.includes(k))]).filter(g => g[1].length);
  }

  const answer = (r, key) => key.startsWith('totals.') ? (r.answers.totals || {})[key.slice(7)] : r.answers[key];

  function dueText(r) {
    const [y, m, d] = r.due.split('-').map(Number);
    const day = r.daysLeft > 0 ? r.daysLeft + '일 남았어요' : r.daysLeft === 0 ? '오늘까지예요' : '기한이 지났어요';
    return r.year + '년 수입 신고 · ' + y + '년 ' + m + '월 ' + d + '일까지 · ' + day;
  }

  /** 서식 순서의 표. 값이 null이면 아직 모르는 칸이다. */
  function sheet(r) {
    const no = (...keys) => keys.some(k => (r.missing || []).includes(k));
    const a = r.answers, s = Object.assign({}, r.sales), e = Object.assign({}, r.evidence), c = Object.assign({}, r.costs), i = Object.assign({}, r.income);
    if (r.typed) { // 아직 적지 않은 합계는 0이 아니라 빈칸으로 둔다
      if (no('totals.cardSales')) s.card = null;
      if (no('totals.invoiceSales')) s.invoice = null;
      if (no('totals.otherSales')) s.other = null;
      if (no('totals.cardSales', 'totals.invoiceSales', 'totals.otherSales', 'cashReceiptSales')) s.total = i.total = i.tuition = i.etc = null;
      if (no('totals.etcIncome')) i.tuition = i.etc = null;
      if (no('totals.gotTaxInvoice')) e.taxInvoice = null;
      if (no('totals.gotInvoice')) e.invoice = null;
      if (no('totals.gotCard')) e.card = null;
      if (no('totals.gotTaxInvoice', 'totals.gotInvoice', 'totals.gotCard')) e.total = c.otherEvidence = null;
      for (const k of ['rent', 'books', 'ads']) if (no('totals.' + k)) c[k] = null;
    }
    const parts = [];
    if (r.academy) parts.push(
      ['검토표 1. 기본사항', [['강의실 넓이', a.roomArea, '㎡'], ['강의실 수', a.roomCount, '개'], ['사무실 넓이', a.officeArea, '㎡'],
        ['책상 수', a.deskCount, '개'], ['휴게실 외 넓이', a.loungeArea, '㎡'], ['통학버스 등', a.busCount, '대'], ['강좌 수', a.courseCount, '개']]],
      ['검토표 2. 직원현황', [['강사 인원', a.teacherCount, '명'], ['강사 연간총급여액', a.teacherPay, '원'],
        ['그 밖의 직원 인원', a.staffCount, '명'], ['그 밖의 직원 연간총급여액', a.staffPay, '원']]],
      ['검토표 3. 교습현황', r.courses.flatMap(x => [[x.name + ' · 수강 연인원', x.people, '명'], [x.name + ' · 수강 단가', x.price, '원'],
        [x.name + ' · 총수강료', x.total, '원']])],
      ['검토표 4. 총수입금액', [['합계', i.total, '원'], ['수강료', i.tuition, '원'],
        ['고용보험기금 등 지원금액', a.employmentSupport, '원'], ['기타수입', i.etc, '원']]],
      ['검토표 5. 주요 기본경비', [['교재구입비·제조비', c.books, '원'], ['광고선전비', c.ads, '원'], ['임차 보증금', c.deposit, '원'],
        ['연간임차료', c.rent, '원'], ['차량유지비', c.car, '원'], ['전기료', c.electric, '원'], ['그 밖의 증명 수취경비', c.otherEvidence, '원']]]);
    parts.push(
      ['신고서 ① 수입금액 명세', [['수입금액', s.total, '원']]],
      ['신고서 ② 수입금액 구성', [['합계', s.total, '원'], ['계산서 발행금액', s.invoice, '원'], ['신용카드 매출', s.card, '원'],
        ['현금영수증 매출', s.cashFromHometax ? s.cashReceipt : null, '원'], ['기타 매출', s.cashFromHometax ? s.other : null, '원']]],
      ['신고서 ③ 적격증명 받은 금액', [['합계', e.total, '원'], ['매입 계산서', e.invoice, '원'], ['매입 세금계산서', e.taxInvoice, '원'],
        ['신용카드·현금영수증 매입', e.card, '원']]]);
    return parts.filter(p => p[1].length);
  }

  function headline(r) {
    const rows = sheet(r).flatMap(p => p[1]);
    const done = rows.filter(x => x[1] !== null && x[1] !== undefined).length;
    return done === rows.length ? '홈택스에 적을 숫자가 모두 준비됐어요.' : '홈택스에 적을 ' + rows.length + '칸 중 ' + done + '칸을 채웠어요.';
  }

  function parse(text, decimal) {
    const t = String(text).replace(/[,\s]/g, '');
    if (!t) return null;
    if (!(decimal ? /^\d+(\.\d+)?$/ : /^\d+$/).test(t)) throw new Error('숫자만 적어 주세요.');
    return Number(t);
  }

  async function read(response) {
    if (response.ok) return response.json();
    const text = response.status === 400 ? (await response.text()).trim() : '';
    if (response.status === 401 || response.status === 403) throw new Error('F2R에 다시 로그인해 주세요.');
    throw new Error(text && text.length < 200 && !/^[<{]/.test(text) ? text : '처리하지 못했어요. 잠시 뒤 다시 해 주세요.');
  }

  function bind(win, doc) {
    const el = id => doc.getElementById(id);
    const make = (tag, text, cls) => { const n = doc.createElement(tag); if (text) n.textContent = text; if (cls) n.className = cls; return n; };
    const url = () => API + '?businessId=' + el('business').value + (year ? '&year=' + year : '');
    let year = Number(new URLSearchParams(win.location.search).get('year')) || null, turn = 0, kept = null;
    const wanted = new URLSearchParams(win.location.search).get('businessId');
    const say = (text, bad) => { el('message').textContent = text; el('message').className = bad ? 'bad' : ''; };

    function field(key, value) {
      const [name, unit, help, decimal] = FIELDS[key];
      const label = make('label', name + ' (' + unit + ')');
      if (help) label.append(make('small', help));
      const input = make('input');
      input.name = key; input.inputMode = decimal ? 'decimal' : 'numeric'; input.autocomplete = 'off';
      input.value = value === null || value === undefined ? '' : num(value);
      label.append(input);
      return label;
    }

    function course(c) {
      const box = make('div', '', 'course');
      const add = (name, key, value, numeric) => {
        const label = make('label', name), input = make('input');
        input.dataset.key = key; input.value = value; input.autocomplete = 'off';
        if (numeric) input.inputMode = 'numeric';
        label.append(input); return label;
      };
      const pair = make('div', '', 'pair');
      pair.append(add('한 해 수강 인원 합 (명)', 'people', c.people === '' ? '' : num(c.people), true),
        add('한 달 수강료 (원)', 'price', c.price === '' ? '' : num(c.price), true));
      const out = make('button', '이 과목 빼기', 'out');
      out.type = 'button'; out.onclick = () => box.remove();
      box.append(add('과목 이름', 'name', c.name), pair, out);
      return box;
    }

    function show(r) {
      kept = r.answers.totals;
      el('due').textContent = dueText(r);
      el('headline').textContent = headline(r);
      el('subline').textContent = r.typed ? '장부가 비어 있어요. 아래에 한 해 합계를 적으면 채워 드려요.' : '수입 ' + num(r.sales.total) + '원을 장부에서 읽었어요.';
      el('left').textContent = r.missing.length ? r.missing.length + '칸 남음' : '다 적었어요';
      el('left').className = r.missing.length ? '' : 'done';
      el('ask').open = r.missing.length > 0;
      el('checks').replaceChildren(...r.checks.map(t => make('li', t)));
      el('checkBox').hidden = !r.checks.length;
      el('fields').replaceChildren(...groups(r).flatMap(([title, keys]) => {
        const used = keys.filter(k => !((k === 'carCost' && r.costs.car !== null && r.answers.carCost === null)
            || (k === 'electricCost' && r.costs.electric !== null && r.answers.electricCost === null)));
        if (!used.length) return [];
        const pair = make('div', '', 'pair');
        pair.append(...used.map(k => field(k, answer(r, k))));
        return [make('h3', title), pair];
      }));
      el('courseBox').hidden = !r.academy;
      el('courseHint').textContent = r.answers.courses ? '한 해 수강 인원 합은 매달 다닌 인원을 모두 더한 수예요.'
        : r.tuitionMonths ? '수납 기록 ' + r.tuitionMonths + '달치로 먼저 채웠어요. 빠진 달의 인원을 더해 주세요.'
          : '수납 기록이 없어 비어 있어요. 매달 다닌 인원을 모두 더해 적어 주세요.';
      el('courses').replaceChildren(...r.courses.map(course));
      el('sheet').replaceChildren(...sheet(r).flatMap(([title, rows]) => [make('h3', title), ...rows.map(([name, value, unit]) => {
        const row = make('div', '', 'row');
        row.append(make('span', name));
        if (value === null || value === undefined) { row.append(make('em', '적어 주세요')); return row; }
        const b = make('button', num(value) + unit);
        b.type = 'button'; b.setAttribute('aria-label', name + ' ' + num(value) + unit + ' 복사');
        b.onclick = async () => {
          try { await win.navigator.clipboard.writeText(String(value)); el('copied').textContent = '복사했어요'; }
          catch (e) { el('copied').textContent = '복사가 안 돼요. 길게 눌러 복사해 주세요.'; }
          el('copied').hidden = false;
          win.setTimeout(() => { el('copied').hidden = true; }, 1500);
        };
        row.append(b); return row;
      })]));
      el('steps').replaceChildren(...(r.academy ? STEPS : OTHER_STEPS).map(t => make('li', t)),
        ...(r.academy ? [] : [make('li', '과세 사업을 함께 하면서 부가가치세 신고에 면세 수입까지 적었다면 이 신고는 따로 하지 않아도 됩니다.')]));
      el('body').hidden = false;
    }

    function answers() {
      const out = { totals: kept };
      for (const input of el('fields').querySelectorAll('input')) {
        try {
          const value = parse(input.value, FIELDS[input.name][3]);
          if (input.name.startsWith('totals.')) out.totals = Object.assign({}, out.totals, { [input.name.slice(7)]: value });
          else out[input.name] = value;
        }
        catch (e) { input.focus(); throw new Error(FIELDS[input.name][0] + ': ' + e.message); }
      }
      if (!el('courseBox').hidden) out.courses = [...el('courses').children].map(box => {
        const v = k => box.querySelector('[data-key=' + k + ']').value.trim();
        const c = { name: v('name'), people: parse(v('people')), price: parse(v('price')) };
        if (!c.name || c.people === null || c.price === null) throw new Error('과목 이름, 인원, 수강료를 모두 적어 주세요.');
        return c;
      });
      return out;
    }

    async function load() {
      const mine = ++turn;
      el('body').hidden = true; say('');
      try {
        const r = await read(await win.fetch(url(), { credentials: 'same-origin', cache: 'no-store' }));
        if (mine === turn) show(r);
      } catch (e) { if (mine === turn) el('due').textContent = e.message; }
    }

    el('addCourse').onclick = () => { const c = course({ name: '', people: '', price: '' }); el('courses').append(c); c.querySelector('input').focus(); };
    el('print').onclick = () => win.print();
    el('business').onchange = load;
    el('form').onsubmit = async event => {
      event.preventDefault();
      const mine = turn;
      try {
        const body = JSON.stringify(answers());
        el('save').disabled = true; say('저장하고 있어요.');
        const r = await read(await win.fetch(url(), { method: 'PUT', credentials: 'same-origin',
          headers: { 'Content-Type': 'application/json' }, body }));
        if (mine !== turn) return;
        show(r); say('저장했어요. 아래 숫자에 넣었어요.');
      } catch (e) { say(e.message, true); } finally { el('save').disabled = false; }
    };

    (async () => {
      try {
        const list = await read(await win.fetch('/api/tutor/easy/businesses', { credentials: 'same-origin' }));
        if (!list.length) { el('due').textContent = '연결된 사업체가 없어요.'; return; }
        el('business').replaceChildren(...list.map(b => { const o = make('option', b.name); o.value = b.businessId; return o; }));
        if (list.some(b => String(b.businessId) === wanted)) el('business').value = wanted;
        el('business').hidden = list.length < 2;
        await load();
      } catch (e) { el('due').textContent = e.message; }
    })();
  }

  const api = { dueText, sheet, headline, parse, read, groups, FIELDS, GROUPS };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else bind(root, root.document);
})(typeof window !== 'undefined' ? window : globalThis);
