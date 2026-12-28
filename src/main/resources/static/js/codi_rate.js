// 감면율 예측(원장 지시 2026-12-28). AI를 부르지 않고 이 휴대폰에서 셈한다. 적은 내용은 회원이 「내 결과 남기기」를 누를 때만 보낸다.
(function () {
  'use strict';
  /** 기준 중위소득 60%(만원, 1~4인). 해가 바뀌면 여기에 새 줄을 더한다. */
  const LIVING = { 2026: [154, 252, 322, 390], 2027: [164, 269, 343, 416] };
  /** 지역별 공제 최대(만원). 실제로는 2천만 원 안팎만 빼 준 사례가 많아 범위로 셈한다. */
  const DEDUCT = { seoul: 5500, metro: 4800, city: 2800, etc: 2500 };
  const USUAL_DEDUCT = 2000, CAR_FREE = 4000;

  /**
   * 예상 범위. 공식 자료(금융위·캠코 2026-06-25)에 있는 것: 순부채의 60~80%, 변제가능률 100%를 넘으면 5~30%p 낮춤, 취약계층 최대 90%.
   * 변제가능률의 달 상환액을 정하는 법은 공개되지 않아 「60% 감면 뒤 10년」으로 셈하고, 100% 가까이면 범위를 넓게 보여 준다.
   */
  function estimate(v, year) {
    const n = (k) => Math.max(0, Number(v[k]) || 0);
    const debt = n('debt');
    if (!debt) return null;
    const living = LIVING[year] || LIVING[Math.max(...Object.keys(LIVING))];
    const home = Math.max(0, n('home') - n('homeLoan')) + n('deposit');
    const other = n('cash') + n('land') + Math.max(0, n('car') - CAR_FREE);
    const most = DEDUCT[v.region] || DEDUCT.etc;
    const asset = [Math.max(0, home - most) + other, Math.max(0, home - USUAL_DEDUCT) + other];
    const net = [Math.max(0, debt - asset[1]), Math.max(0, debt - asset[0])];
    if (!net[1]) return { kind: 'none', rate: [0, 0], asset, net, cut: [0, 0] };
    const spare = Math.max(0, n('income') - living[Math.min(4, Math.max(1, n('family') || 1)) - 1]);
    const ability = Math.round(spare / ((debt - net[1] * 0.6) / 120) * 100);
    const [kind, low, high] = v.weak ? ['weak', 60, 90] : ability > 130 ? ['able', 30, 75] : ability >= 70 ? ['edge', 30, 80] : ['basic', 60, 80];
    const rate = [net[0] ? low : 0, high];
    return { kind, ability, rate, asset, net, cut: [Math.round(net[0] * low / 100), Math.round(net[1] * high / 100)] };
  }

  const WHY = {
    basic: '갚을 여력이 크지 않은 경우의 공식 범위예요. 저소득층이고 빚이 1억 원 이하면 90%까지 될 수 있어요.',
    weak: '취약계층은 최대 90%까지 될 수 있어요.',
    edge: '소득이 기준에 가까워요. 심사에 따라 30%까지 낮아질 수 있어요.',
    able: '소득에 여유가 있으면 2026년 6월 바뀐 기준으로 30%까지 낮아질 수 있어요.',
    none: '재산이 빚보다 많게 계산돼요. 원금 감면이 없을 수 있어요.'
  };

  const FIELDS = ['debt', 'income', 'family', 'home', 'homeLoan', 'deposit', 'car', 'cash', 'land'];
  /** 남기기를 눌렀을 때 보낼 값. 이름·회원 번호는 없다. */
  function resultPayload(v, year, form) {
    const r = estimate(v, year);
    return { kind: form.kind, rate: Number(form.rate), appliedMonth: form.month || null, debt: Number(v.debt) || 0, income: Number(v.income) || 0,
      family: Math.min(20, Math.max(1, Number(v.family) || 1)), weak: !!v.weak, region: DEDUCT[v.region] ? v.region : 'etc', asset: r ? r.asset[1] : 0 };
  }

  const comma = (x) => x.toLocaleString('ko-KR');
  const range = (a) => (a[0] === a[1] ? comma(a[0]) : comma(a[0]) + '~' + comma(a[1]));

  if (typeof module !== 'undefined' && module.exports) module.exports = { estimate, resultPayload, range, WHY };
  if (typeof document === 'undefined' || !document.getElementById('rateForm')) return;
  const el = (id) => document.getElementById(id);
  const KEEP = 'codiMemberRate', MINE = 'codiMemberRateKey', URL = '/api/dashboard/codi-agent/rate-results';
  const read = (key) => { try { return localStorage.getItem(key); } catch (_) { return null; } };
  const write = (key, value) => { try { if (value === null) localStorage.removeItem(key); else localStorage.setItem(key, value); } catch (_) { /* 이번에만 쓴다 */ } };
  const kstYear = () => new Date(Date.now() + 9 * 3600000).getUTCFullYear();
  const values = () => ({ ...Object.fromEntries(FIELDS.map((k) => [k, el('rate_' + k).value])), region: el('rate_region').value, weak: el('rate_weak').checked });

  try {
    const kept = JSON.parse(read(KEEP) || '{}');
    FIELDS.concat('region').forEach((k) => { if (kept[k]) el('rate_' + k).value = kept[k]; });
    el('rate_weak').checked = !!kept.weak;
  } catch (_) { /* 처음이다 */ }
  el('rateForm').addEventListener('input', () => { write(KEEP, JSON.stringify(values())); el('rateOut').hidden = true; });
  el('rateForm').addEventListener('submit', (event) => {
    event.preventDefault();
    const r = estimate(values(), kstYear());
    if (!r) { el('rate_debt').focus(); return; }
    el('rateBig').textContent = range(r.rate) + '%';
    el('rateWhy').textContent = WHY[r.kind];
    el('rateAsset').textContent = range(r.asset) + '만원';
    el('rateNet').textContent = range(r.net) + '만원';
    el('rateCut').textContent = range(r.cut) + '만원';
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
