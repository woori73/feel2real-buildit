// 감면율 예측(원장 지시 2026-12-28). AI를 부르지 않고 이 휴대폰에서 셈한다. 적은 내용은 회원이 「내 결과 남기기」를 누를 때만 보낸다.
(function () {
  'use strict';
  const { predict, band, similar } = typeof require === 'function' ? require('./case_predict.js') : window.F2RCasePredict;
  /** 기준 중위소득 60%(만원, 1~4인). 해가 바뀌면 여기에 새 줄을 더한다. */
  const LIVING = { 2026: [154, 252, 322, 390], 2027: [164, 269, 343, 416] };
  /**
   * 집·보증금에서 빼 주는 금액(만원). 이름은 「지역별 공제」나 「생계비 공제」로 사람마다 다르게 나온다(원장 2026-12-28).
   * BY_FAMILY는 담당자가 실제로 말한 금액: 3인 2,950(자료 3497), 4인 3,500(3369). 1인 1,380(4823)과 2인 2,200(감사원 보고서 2025-12-15)은 식구 수가 적혀 있지 않아 짝지은 값이다.
   * BY_REGION은 원장 기준 2,000~3,000 안에서 실제로 나온 금액: 광역시 2,800(4073), 그 밖 2,500(4819).
   */
  const BY_FAMILY = [1380, 2200, 2950, 3500];
  const BY_REGION = { seoul: 3000, metro: 2500, city: 2800, etc: 2500 };
  const CAR_FREE = 4000, SMALL_CASH = 200;
  /** 새출발기금 「사회취약계층 감면표」(공식, 2025-11-17). 소득으로 셈한 값이 낮아도 해당하면 이 감면율이다(자료 2574). 70세 이상은 90%.
   * 60~69세도 표에는 70%지만 61세가 64%를 받은 실제 임시안(카페 글 5701)이 있어, 60~70%보다 낮게는 말하지 않고 둘 다 알려 준다. */
  const TABLE = { weak: 90, sick: 80, care: 70 };
  /** 나이대에 따른 차이(%p). 사례에서 40대를 0으로 두고 잰 값. 감사원 보고서도 나이를 감면율 계산에 넣는다고 적었다. */
  const BY_AGE = { 20: -9, 30: -2, 40: 0, 50: 2, 60: 3, 70: 3 };

  /**
   * 지피지기 DB와 카페 감면율 게시판에서 고른 사례(2025-05~2026-12). [지난해 소득금액(만원), 가족 수, 감면율(%), 무게, 자료나 카페 글 번호, 나이대].
   * 무게 2 = 회원이 실제로 받은 임시안·확정안, 1 = 운영자가 조건을 보고 답한 예측(폭이면 가운데 값). 나이대가 없으면 적혀 있지 않은 글이다. 교육 추가 감면 10%p는 뺀 숫자다.
   * 새 결과가 모이면 여기에 줄을 더한다. 시험이 사례를 하나씩 빼고 맞혀 봐서 정확도를 지킨다.
   */
  const CASES = [
    [0, 1, 77, 2, 3110], [0, 1, 74, 2, 3499], [0, 1, 74, 2, 4128], [0, 1, 75, 2, 1483], [0, 4, 75, 2, 5700, 40], [0, 2, 79, 1, 442, 40], [0, 2, 77, 1, 5821, 40],
    [89, 2, 76, 1, 1511], [285, 4, 78, 1, 5692], [300, 1, 66, 2, 3593, 20], [326, 1, 76, 1, 416, 30], [360, 4, 78.5, 1, 5757, 50], [483, 1, 73, 1, 5789, 30],
    [770, 3, 74, 2, 1502, 30], [900, 1, 73.5, 1, 5687], [985, 1, 72, 1, 1508], [1063, 1, 71, 1, 1526, 30], [1200, 1, 77, 2, 1100, 50], [1200, 1, 76, 2, 1510, 50],
    [1500, 1, 76, 2, 1800], [1772, 2, 75, 1, 5686, 60], [1800, 2, 76, 1, 5957, 60], [2000, 4, 68, 1, 1507], [2200, 4, 70, 1, 1504], [2480, 4, 72, 1, 5688],
    [2692, 3, 66.5, 1, 421, 30], [2737, 3, 67, 1, 1505, 30], [3000, 4, 68.5, 1, 5904], [3400, 4, 66, 1, 5868, 40], [3500, 1, 62, 2, 1100, 50], [3500, 1, 60, 2, 5696],
    [3620, 4, 65, 1, 5761, 40], [3800, 3, 65, 1, 5689], [4010, 1, 61, 1, 5948, 30], [4200, 3, 60, 1, 1512], [4500, 1, 50, 1, 1570], [6800, 1, 30, 2, 1570, 30],
    [8000, 4, 40, 1, 5904], [8000, 4, 45, 1, 5849], [9050, 6, 45, 1, 5818, 40]
  ];
  /** 식구 한 명이 늘 때 덜 잡는 소득(만원). */
  const PER_FAMILY = 200;

  const RANGE = { width: 10, min: 30, max: 90, unit: 1 };
  const HOW = { near: 600, stretch: 0.06, step: 100, falling: true };
  const line = (income, family) => Math.max(0, income - PER_FAMILY * (Math.max(1, family) - 1));
  /** y는 나이 차이를 걷어 낸 값(셈에 쓴다), rate는 그 사람이 받은 값(보여 준다). */
  const KNOWN = CASES.map(([income, family, rate, w, , age]) => ({ x: line(income, family), y: rate - (BY_AGE[age] || 0), w, income, family, rate, age }));

  /** 재산으로 잡힐 금액의 폭. 집·보증금은 공제를 한 번만 빼고, 토지는 공제가 없다. */
  function assets(v) {
    const n = (k) => Math.max(0, Number(v[k]) || 0);
    const home = Math.max(0, n('home') - n('homeLoan')) + n('deposit');
    const car = n('car') > CAR_FREE ? n('car') : 0, cash = n('cash') > SMALL_CASH ? n('cash') : 0; // 넘으면 전체를 재산으로 본다(원장 2026-12-28)
    const off = [BY_FAMILY[Math.min(4, Math.max(1, n('family'))) - 1], BY_REGION[v.region] || BY_REGION.etc].sort((a, b) => b - a);
    return off.map((x) => Math.max(0, home - x) + cash + n('land') + car);
  }

  /**
   * 10%p 폭 하나로 어림한다(원장 지시 2026-12-28: 지피지기 DB 자료를 바탕으로, 나이대마다 다르게).
   * 감면표에 해당하면 그 감면율 밑으로 내려가지 않는다. 빚 1억 이하이면서 소득이 중위 60% 이하면 90%까지(공식). 공식 범위 30~90%를 벗어나지 않는다.
   */
  function estimate(v, year) {
    const n = (k) => Math.max(0, Number(v[k]) || 0);
    const debt = n('debt');
    if (!debt) return null;
    const living = LIVING[year] || LIVING[Math.max(...Object.keys(LIVING))];
    const asset = assets(v), net = asset.map((x) => Math.max(0, debt - x)).reverse();
    if (!net[1]) return { kind: 'none', rate: [0, 0], asset, net, cut: [0, 0] };
    const family = Math.max(1, n('family')), age = Number(v.age) || 40, poor = n('income') <= living[Math.min(4, family) - 1] * 12;
    const x = line(n('income'), family);
    const base = predict(KNOWN, x, HOW) + (BY_AGE[age] || 0);
    const floor = Math.max(age >= 70 ? 90 : 0, ...Object.keys(TABLE).map((k) => (v[k] ? TABLE[k] : 0)));
    const low = poor && debt <= 10000 && age > 20;
    const sixty = age === 60 && !low && base < 65;
    const wide = low ? [80, 90] : band(sixty ? 65 : base, RANGE);
    const table = floor >= wide[1] || (!low && floor > base);
    const rate = table ? [floor, floor] : [Math.max(floor, wide[0]), wide[1]];
    const kind = floor === 90 ? 'weak' : low ? 'low' : table ? 'table' : base >= 65 ? 'basic' : 'able';
    return { kind, rate, sixty: sixty && !table, like: table ? [] : similar(KNOWN, x, 3), asset, net, cut: rate.map((r, i) => Math.round(net[i] * r / 100)) };
  }

  const WHY = {
    weak: '70세 이상·기초수급자·중증장애인은 소득과 상관없이 90%예요. 재산으로 잡힌 금액은 따로 갚아요.',
    table: '새출발기금 취약계층 감면표에 있는 감면율이에요. 서류로 확인돼야 적용돼요.',
    low: '빚이 1억 원 이하이고 소득이 적으면 90%까지 될 수 있어요. 임시안은 74% 안팎으로 먼저 나온 사례가 많아요.',
    basic: '소득과 나이가 비슷한 지피지기 사례를 바탕으로 어림했어요.',
    able: '소득이 많을수록, 나이가 젊을수록 낮아져요. 2026년 7월부터는 30%까지 낮아질 수 있어요.',
    sixty: '감면표에는 60세 이상이 70%로 되어 있지만, 소득이 많은 61세가 64%를 받은 사례도 있어요. 담당자에게 확인해 보세요.',
    none: '재산이 빚보다 많게 계산돼요. 원금 감면이 없을 수 있어요.'
  };

  const FIELDS = ['debt', 'income', 'family', 'home', 'homeLoan', 'deposit', 'car', 'cash', 'land'];
  /** 남기기를 눌렀을 때 보낼 값. 이름·회원 번호는 없다. */
  function resultPayload(v, year, form) {
    const r = estimate(v, year);
    return { kind: form.kind, rate: Number(form.rate), appliedMonth: form.month || null, debt: Number(v.debt) || 0, income: Math.round((Number(v.income) || 0) / 12),
      family: Math.min(20, Math.max(1, Number(v.family) || 1)), weak: !!v.weak || Number(v.age) >= 70, region: BY_REGION[v.region] ? v.region : 'etc',
      asset: r ? Math.round((r.asset[0] + r.asset[1]) / 2) : 0, age: Number(v.age) || null };
  }

  const comma = (x) => x.toLocaleString('ko-KR');
  const range = (a) => (a[0] === a[1] ? comma(a[0]) : comma(a[0]) + '~' + comma(a[1]));

  if (typeof module !== 'undefined' && module.exports) module.exports = { estimate, resultPayload, range, WHY, KNOWN, HOW, RANGE, BY_AGE };
  if (typeof document === 'undefined' || !document.getElementById('rateForm')) return;
  const el = (id) => document.getElementById(id);
  const KEEP = 'codiMemberRate2', MINE = 'codiMemberRateKey', URL = '/api/dashboard/codi-agent/rate-results';
  const CHECKS = Object.keys(TABLE), OLD_AGE = { mid: '40', young: '20', old: '70' }; // 나이를 세 칸으로 묶었던 때 남긴 값
  const read = (key) => { try { return localStorage.getItem(key); } catch (_) { return null; } };
  const write = (key, value) => { try { if (value === null) localStorage.removeItem(key); else localStorage.setItem(key, value); } catch (_) { /* 이번에만 쓴다 */ } };
  const kstYear = () => new Date(Date.now() + 9 * 3600000).getUTCFullYear();
  const values = () => ({ ...Object.fromEntries(FIELDS.map((k) => [k, el('rate_' + k).value])), region: el('rate_region').value, age: el('rate_age').value,
    ...Object.fromEntries(CHECKS.map((k) => [k, el('rate_' + k).checked])) });

  try {
    const kept = JSON.parse(read(KEEP) || '{}');
    kept.age = OLD_AGE[kept.age] || kept.age;
    FIELDS.concat('region', 'age').forEach((k) => { if (kept[k]) el('rate_' + k).value = kept[k]; });
    CHECKS.forEach((k) => { el('rate_' + k).checked = !!kept[k]; });
  } catch (_) { /* 처음이다 */ }
  el('rateForm').addEventListener('input', () => { write(KEEP, JSON.stringify(values())); el('rateOut').hidden = true; });
  el('rateForm').addEventListener('submit', (event) => {
    event.preventDefault();
    const r = estimate(values(), kstYear());
    if (!r) { el('rate_debt').focus(); return; }
    el('rateBig').textContent = (r.rate[1] ? '약 ' : '') + range(r.rate) + '%';
    el('rateWhy').textContent = WHY[r.sixty ? 'sixty' : r.kind];
    el('rateAsset').textContent = (r.asset[1] ? '약 ' : '') + range(r.asset) + '만원';
    el('rateNet').textContent = '약 ' + range(r.net) + '만원';
    el('rateCut').textContent = '약 ' + range(r.cut) + '만원';
    const like = r.like || [];
    el('rateLike').hidden = !like.length;
    el('rateLikeList').replaceChildren(...like.map((c) => {
      const row = document.createElement('div'), left = document.createElement('dt'), right = document.createElement('dd');
      left.textContent = '소득 ' + comma(c.income) + '만원 · ' + c.family + '인' + (c.age ? ' · ' + c.age + '대' : '');
      right.textContent = Math.round(c.rate) + '% ' + (c.w === 2 ? '실제' : '운영자 예측');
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
