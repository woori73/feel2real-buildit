// 감면율 예측(원장 지시 2026-12-28). AI를 부르지 않고 이 휴대폰에서 셈한다. 적은 내용은 회원이 「내 결과 남기기」를 누를 때만 보낸다.
(function () {
  'use strict';
  const { predict, band, similar } = typeof require === 'function' ? require('./case_predict.js') : window.F2RCasePredict;
  /** 기준 중위소득 60%(만원, 1~4인). 해가 바뀌면 여기에 새 줄을 더한다. */
  const LIVING = { 2026: [154, 252, 322, 390], 2027: [164, 269, 343, 416] };
  /** 집·보증금에서 빼 주는 금액(만원). 지역 최대는 5,500까지지만 지피지기 상담·사례에서는 2,000~3,000이 보통이다. */
  const DEDUCT = { seoul: 3000, metro: 2500, city: 2000, etc: 2000 };
  const CAR_FREE = 4000, SMALL_CASH = 200;

  /**
   * 지피지기 DB에서 고른 사례(2025-05~2026-12). [지난해 소득금액(만원), 가족 수, 감면율(%), 무게, 자료나 카페 글 번호].
   * 무게 2 = 회원이 실제로 받은 임시안·확정안, 1 = 운영자가 조건을 보고 답한 예측(폭이면 가운데 값). 교육 추가 감면 10%p는 뺀 숫자다.
   * 새 결과가 모이면 여기에 줄을 더한다. 시험이 사례를 하나씩 빼고 맞혀 봐서 정확도를 지킨다.
   */
  const CASES = [
    [0, 1, 77, 2, 3110], [0, 1, 74, 2, 3499], [0, 1, 74, 2, 4128], [0, 1, 75, 2, 1483], [0, 2, 79, 1, 442], [89, 2, 76, 1, 1511],
    [326, 1, 74, 2, 416], [770, 3, 74, 2, 1502], [985, 1, 73, 1, 1508], [1063, 1, 71, 1, 1526], [1200, 1, 77, 2, 1100], [1200, 1, 76, 2, 1510],
    [1500, 1, 76, 2, 1800], [1800, 2, 76, 1, 5957], [2000, 4, 68, 1, 1507], [2200, 4, 70, 1, 1504], [2692, 3, 66.5, 1, 421], [2737, 3, 67, 1, 1505],
    [3000, 4, 68.5, 1, 5904], [3500, 1, 62, 2, 1100], [4010, 1, 61, 1, 5948], [4200, 3, 60, 1, 1512], [4500, 1, 50, 1, 1570], [6800, 1, 30, 2, 1570],
    [8000, 4, 40, 1, 5904]
  ];
  /** 식구 한 명이 늘 때 덜 잡는 소득(만원). 사례에서는 영향이 작았다. */
  const PER_FAMILY = 100, NEAR = 450;

  const RANGE = { width: 10, min: 30, max: 90 };
  const HOW = { near: NEAR, stretch: 0.06, step: 100, falling: true };
  const line = (income, family) => Math.max(0, income - PER_FAMILY * (Math.max(1, family) - 1));
  const KNOWN = CASES.map(([income, family, y, w]) => ({ x: line(income, family), y, w, income, family }));

  /**
   * 10%p 폭 하나로 어림한다(원장 지시 2026-12-28: 지피지기 DB 자료를 바탕으로).
   * 90% 규칙은 공식: 기초수급자·중증장애인·70세 이상, 그리고 빚 1억 이하이면서 소득이 중위 60% 이하. 공식 범위 30~90%를 벗어나지 않는다.
   */
  function estimate(v, year) {
    const n = (k) => Math.max(0, Number(v[k]) || 0);
    const debt = n('debt');
    if (!debt) return null;
    const living = LIVING[year] || LIVING[Math.max(...Object.keys(LIVING))];
    const home = Math.max(0, n('home') - n('homeLoan')) + n('deposit');
    const car = n('car') > CAR_FREE ? n('car') : 0, cash = n('cash') > SMALL_CASH ? n('cash') : 0; // 넘으면 전체를 재산으로 본다(원장 2026-12-28)
    const asset = Math.max(0, home - (DEDUCT[v.region] || DEDUCT.etc)) + cash + n('land') + car;
    const net = Math.max(0, debt - asset);
    if (!net) return { kind: 'none', rate: [0, 0], asset, net, cut: [0, 0] };
    const family = Math.max(1, n('family')), young = v.age === 'young', poor = n('income') <= living[Math.min(4, family) - 1] * 12;
    const x = line(n('income'), family);
    const base = predict(KNOWN, x, HOW) - (young ? 8 : 0); // 20대는 소득이 적어도 66%였다(자료 3593)
    const [kind, at] = v.weak || v.age === 'old' ? ['weak', 85] : poor && debt <= 10000 && !young ? ['low', 85] : base >= 65 ? ['basic', base] : ['able', base];
    const rate = band(at, RANGE);
    return { kind, rate, like: kind === 'weak' ? [] : similar(KNOWN, x, 3), asset, net, cut: rate.map((x) => Math.round(net * x / 100)) };
  }

  const WHY = {
    weak: '기초수급자·중증장애인·70세 이상은 소득과 상관없이 90%까지 될 수 있어요.',
    low: '빚이 1억 원 이하이고 소득이 적으면 90%까지 될 수 있어요. 임시안은 74% 안팎으로 먼저 나온 사례가 많아요.',
    basic: '소득이 비슷한 지피지기 사례를 바탕으로 어림했어요.',
    able: '소득이 많을수록 낮아져요. 2026년 7월부터는 30%까지 낮아질 수 있어요.',
    none: '재산이 빚보다 많게 계산돼요. 원금 감면이 없을 수 있어요.'
  };

  const FIELDS = ['debt', 'income', 'family', 'home', 'homeLoan', 'deposit', 'car', 'cash', 'land'];
  /** 남기기를 눌렀을 때 보낼 값. 이름·회원 번호는 없다. */
  function resultPayload(v, year, form) {
    const r = estimate(v, year);
    return { kind: form.kind, rate: Number(form.rate), appliedMonth: form.month || null, debt: Number(v.debt) || 0, income: Math.round((Number(v.income) || 0) / 12),
      family: Math.min(20, Math.max(1, Number(v.family) || 1)), weak: !!v.weak || v.age === 'old', region: DEDUCT[v.region] ? v.region : 'etc', asset: r ? r.asset : 0 };
  }

  const comma = (x) => x.toLocaleString('ko-KR');
  const range = (a) => (a[0] === a[1] ? comma(a[0]) : comma(a[0]) + '~' + comma(a[1]));

  if (typeof module !== 'undefined' && module.exports) module.exports = { estimate, resultPayload, range, WHY, KNOWN, HOW, RANGE };
  if (typeof document === 'undefined' || !document.getElementById('rateForm')) return;
  const el = (id) => document.getElementById(id);
  const KEEP = 'codiMemberRate2', MINE = 'codiMemberRateKey', URL = '/api/dashboard/codi-agent/rate-results';
  const read = (key) => { try { return localStorage.getItem(key); } catch (_) { return null; } };
  const write = (key, value) => { try { if (value === null) localStorage.removeItem(key); else localStorage.setItem(key, value); } catch (_) { /* 이번에만 쓴다 */ } };
  const kstYear = () => new Date(Date.now() + 9 * 3600000).getUTCFullYear();
  const values = () => ({ ...Object.fromEntries(FIELDS.map((k) => [k, el('rate_' + k).value])), region: el('rate_region').value, age: el('rate_age').value, weak: el('rate_weak').checked });

  try {
    const kept = JSON.parse(read(KEEP) || '{}');
    FIELDS.concat('region', 'age').forEach((k) => { if (kept[k]) el('rate_' + k).value = kept[k]; });
    el('rate_weak').checked = !!kept.weak;
  } catch (_) { /* 처음이다 */ }
  el('rateForm').addEventListener('input', () => { write(KEEP, JSON.stringify(values())); el('rateOut').hidden = true; });
  el('rateForm').addEventListener('submit', (event) => {
    event.preventDefault();
    const r = estimate(values(), kstYear());
    if (!r) { el('rate_debt').focus(); return; }
    el('rateBig').textContent = (r.rate[1] ? '약 ' : '') + range(r.rate) + '%';
    el('rateWhy').textContent = WHY[r.kind];
    el('rateAsset').textContent = '약 ' + comma(r.asset) + '만원';
    el('rateNet').textContent = '약 ' + comma(r.net) + '만원';
    el('rateCut').textContent = '약 ' + range(r.cut) + '만원';
    const like = r.like || [];
    el('rateLike').hidden = !like.length;
    el('rateLikeList').replaceChildren(...like.map((c) => {
      const row = document.createElement('div'), left = document.createElement('dt'), right = document.createElement('dd');
      left.textContent = '소득 ' + comma(c.income) + '만원 · ' + c.family + '인';
      right.textContent = Math.round(c.y) + '% ' + (c.w === 2 ? '실제' : '운영자 예측');
      row.append(left, right);
      return row;
    }));
    el('rateOut').hidden = false;
    el('rateOut').scrollIntoView({ block: 'start', behavior: 'smooth' });
    window.codiMemberStep?.('RATE_VIEW');
  });

  const note = (text) => { el('rateNote').textContent = text; };
  const paintMine = () => { el('rateRemove').hidden = !read(MINE); };
  async function paintMembers() {
    try {
      const res = await fetch(URL, { credentials: 'same-origin' });
      const data = res.ok ? await res.json() : { count: 0 };
      el('rateMembers').hidden = !data.count;
      if (data.count) el('rateMembersValue').textContent = data.count + '건 · ' + range([data.min, data.max]) + '%';
    } catch (_) { /* 정리한 사례만 보인다 */ }
  }
  async function send(method, body) {
    let key = read(MINE);
    if (!key) { key = crypto.randomUUID(); }
    try {
      const res = await fetch(URL + '/' + key, { method, credentials: 'same-origin', headers: { 'Content-Type': 'application/json' }, body: body && JSON.stringify(body) });
      if (!res.ok) return false;
      write(MINE, method === 'PUT' ? key : null);
      paintMine(); paintMembers();
      return true;
    } catch (_) { return false; }
  }
  el('rateResult').addEventListener('submit', async (event) => {
    event.preventDefault();
    const ok = await send('PUT', resultPayload(values(), kstYear(), { kind: el('rateKind').value, rate: el('rateGot').value, month: el('rateMonth').value }));
    note(ok ? '남겼어요. 고맙습니다. 다시 남기면 새 숫자로 바뀌어요.' : '지금은 남기지 못했어요. 숫자를 확인하고 다시 눌러 주세요.');
  });
  el('rateRemove').addEventListener('click', async () => { note(await send('DELETE') ? '지웠어요.' : '지금은 지우지 못했어요. 잠시 뒤 다시 눌러 주세요.'); });
  paintMine();
  const opened = () => { if (location.hash === '#rate') paintMembers(); };
  window.addEventListener('hashchange', opened);
  opened();
})();
