// 소상공인 앱 「급여·월세 계산」(원장 지시 2027-01-02 「주휴수당, 급여명세서, 적정 임대료」): 말로 적은 한 줄을 읽어 바로 계산한다.
// AI를 부르지 않으므로 무료 횟수와 비용을 쓰지 않는다. 적은 내용은 어디로도 보내지 않는다.
// 소득세 표와 보험료 끝수 처리는 finance-ai-skills(MIT, vendor/finance-ai-skills)에서 가져왔다.
(function () {
  'use strict';
  /** 2027년 기준. 최저임금 고시 제2026-60호, 국민건강보험법 시행령 제44조, 장기요양보험법 시행령 제4조, 고용보험료징수법 시행령 제12조. */
  const YEAR = { year: 2027, minimum: 10700, pensionLow: 410000, pensionHigh: 6590000, healthHigh: 4715790, jobFrom: 800000, mealFree: 200000 };
  const MONTH_WEEKS = 365 / 7 / 12;
  const TABLE = '/vendor/finance-ai-skills/gani_2026-03-01.json';

  /* ── 말에서 숫자 읽기 ── */
  const UNIT = { 억: 1e8, 천만: 1e7, 백만: 1e6, 십만: 1e5, 만: 1e4, 천: 1e3, 백: 100, '': 1 };
  const PIECE = '(?:\\d[\\d,]*(?:\\.\\d+)?(?![\\d,.]*\\s*(?:%|프로|퍼센트|시간|일|명|인|세))\\s*(?:억|천만|백만|십만|만|천|백)?\\s*|만\\s*)';
  /** 「1만1천」「2,000만」「11000」 → 원. */
  function money(text) {
    let sum = 0;
    for (const m of text.matchAll(/(\d[\d,]*(?:\.\d+)?)?\s*(억|천만|백만|십만|만|천|백)?/g)) {
      if (!m[0].trim()) continue;
      sum += (m[1] ? Number(m[1].replace(/,/g, '')) : 1) * UNIT[m[2] || ''];
    }
    return Math.round(sum);
  }
  /** 이름 뒤의 금액. big이면 「월세 200」처럼 단위 없이 적은 작은 수를 만원으로 읽는다. 없으면 null. */
  function amount(text, names, big) {
    const m = text.match(new RegExp('(?:' + names + ')\\s*(?:은|는|이|가|을|를|도|만|:)?\\s*(?:약\\s*)?(' + PIECE + '+)'));
    if (!m) return null;
    const won = money(m[1]);
    return big && won < 10000 && !/[만천백억]/.test(m[1]) ? won * 10000 : won;
  }
  function number(text, pattern) { const m = text.match(pattern); return m ? Number(m[1].replace(/,/g, '')) + (m[2] ? Number(m[2]) / 60 : 0) : null; }
  const HOURS = '(\\d+(?:\\.\\d+)?)\\s*시간(?:\\s*(\\d+)\\s*분)?';
  const hours = (text, before) => number(text, new RegExp(before + '\\s*' + HOURS));

  /** 급여를 묻는 말 → 계산에 쓸 값. 시급도 월급도 없으면 null. */
  function readPay(text) {
    const wage = amount(text, '시급|시간당');
    const salary = wage ? null : amount(text, '월급|급여|월\\s*보수', true);
    if (!wage && !salary) return null;
    const days = number(text, /주\s*(\d)\s*일/) || (/이틀|주말/.test(text) ? 2 : /사흘/.test(text) ? 3 : null);
    const month = hours(text, '(?:이번\\s*달|지난\\s*달|한\\s*달|월)(?:에|\\s*총)?');
    const extra = hours(text, '(?:연장|초과|추가)(?:\\s*근무|\\s*근로)?(?:\\s*수당)?') || 0;
    let week = hours(text, '(?:일주일|주)(?:에|당|\\s*총)?');
    const rest = text.replace(new RegExp('(?:연장|초과|추가|이번\\s*달|지난\\s*달|한\\s*달|월)[^\\d]{0,6}' + HOURS, 'g'), '');
    const day = hours(text, '(?:하루|매일|일)(?:에|\\s*총)?') || (days && !week ? number(rest, new RegExp(HOURS)) : null);
    if (!week && days && day) week = days * day;
    const age = number(text, /(\d{2})\s*세/);
    return { wage, salary, week, day: day || (days && week ? week / days : null), days, month, extra,
      meal: amount(text, '식대|식비', true) || 0, bonus: amount(text, '상여금?|보너스|성과급', true) || 0,
      family: number(text, /가족\s*(?:이|은)?\s*(\d+)\s*명/) || 1, kids: number(text, /(?:자녀|아이)\s*(?:가|는)?\s*(\d+)\s*명/) || 0, age,
      five: (number(text, /(?:직원|상시)\s*(?:이|은)?\s*(\d+)\s*(?:명|인)/) || number(text, /(\d+)\s*인\s*이상/) || 0) >= 5,
      mode: /3\.3/.test(text) ? 'freelance' : /공제\s*(?:없|안)|보험\s*(?:없|안|미가입)/.test(text) ? 'none' : 'insured' };
  }

  /* ── 급여 ── */
  const cut10 = (won) => Math.floor(won / 10 + 1e-9) * 10;
  /** 주휴시간: 주 15시간 미만이면 없고, 40시간이면 8시간, 그 사이는 비례. */
  const holidayHours = (week) => (week < 15 ? 0 : Math.min(week, 40) / 40 * 8);

  /** 근로자가 낼 보험료. monthHours는 주휴를 뺀 소정근로시간이다(월 60시간 미만이면 국민연금·건강보험에서 빠진다). */
  function insurance(pay, monthHours, age) {
    const full = monthHours >= 60;
    const pension = full && !(age >= 60) ? cut10(Math.min(Math.max(Math.floor(pay / 1000) * 1000, YEAR.pensionLow), YEAR.pensionHigh) * 5 / 100) : 0;
    const health = full ? Math.min(cut10(pay * 3595 / 100000), YEAR.healthHigh) : 0;
    const care = cut10(health * 139 / 1000);
    const job = pay >= YEAR.jobFrom && !(age >= 65) ? cut10(pay / 100) : 0;
    return { pension, health, care, job };
  }

  /** 간이세액표의 소득세. 표는 천원 단위 구간이고, 월 1,000만원이 넘으면 계산하지 않는다(null). */
  function incomeTax(table, pay, family, kids) {
    if (pay > 10000000) return null;
    const at = Math.min(Math.max(family, 1), 11) - 1;
    const row = pay === 10000000 ? table.base_10000 : (table.brackets.find(([low, high]) => pay >= low * 1000 && pay < high * 1000) || [0, 0, []])[2];
    const credit = !kids ? 0 : kids === 1 ? table.child_credit.one : table.child_credit.two + (kids - 2) * table.child_credit.extra;
    return Math.max(0, (row[at] || 0) - credit);
  }

  /** 급여명세서. need가 있으면 아직 계산할 수 없고, 무엇을 물어야 하는지 들어 있다. */
  function payslip(f, table) {
    if (!f.salary && !f.week && !f.month) return { need: 'week' };
    const week = f.week || (f.month ? f.month / MONTH_WEEKS : 40);
    const over = f.week ? Math.max(0, week - 40, f.days && f.day ? f.days * Math.max(0, f.day - 8) : 0) : 0; // 주 40시간·하루 8시간을 넘은 시간
    const normal = week - over;
    const rest = holidayHours(normal);
    const base = f.month || Math.ceil(normal * MONTH_WEEKS - 1e-9), restMonth = Math.ceil(rest * MONTH_WEEKS - 1e-9);
    const hourly = f.wage || f.salary / (base + restMonth);
    const rate = f.five ? 1.5 : 1;
    const extraHours = f.extra || Math.ceil(over * MONTH_WEEKS - 1e-9);
    const won = (n) => Math.round(n).toLocaleString('ko-KR') + '원';
    const items = f.wage ? [
      { name: '기본급', won: Math.round(f.wage * base), how: won(f.wage) + ' × ' + tidy(base) + '시간' },
      { name: '주휴수당', won: Math.round(f.wage * restMonth), how: won(f.wage) + ' × ' + restMonth + '시간' }
    ] : [{ name: '기본급', won: f.salary, how: '주휴수당 포함' }];
    if (extraHours) items.push({ name: '연장근로수당', won: Math.round(hourly * extraHours * rate), how: won(hourly) + ' × ' + tidy(extraHours) + '시간' + (f.five ? ' × 1.5' : '') });
    if (f.bonus) items.push({ name: '상여금', won: f.bonus, how: '' });
    if (f.meal) items.push({ name: '식대', won: f.meal, how: '' });
    const paid = items.filter((i) => i.won > 0);
    const total = paid.reduce((sum, i) => sum + i.won, 0);
    const taxable = total - Math.min(f.meal, YEAR.mealFree);
    let cuts = [], owner = 0, taxLeft = false;
    if (f.mode === 'freelance') {
      const tax = cut10(total * 3 / 100);
      cuts = [{ name: '소득세(3%)', won: tax }, { name: '지방소득세(0.3%)', won: cut10(tax / 10) }];
    } else if (f.mode === 'insured') {
      const i = insurance(taxable, f.salary && !f.week ? 174 : normal * MONTH_WEEKS, f.age);
      const tax = incomeTax(table, taxable, f.family, f.kids);
      taxLeft = tax === null;
      cuts = [{ name: '국민연금', won: i.pension }, { name: '건강보험', won: i.health }, { name: '장기요양보험', won: i.care }, { name: '고용보험', won: i.job },
        { name: '소득세', won: tax || 0 }, { name: '지방소득세', won: cut10((tax || 0) / 10) }];
      owner = i.pension + i.health + i.care + (i.job ? i.job + cut10(taxable * 25 / 10000) : 0);
    }
    cuts = cuts.filter((c) => c.won > 0);
    const cut = cuts.reduce((sum, c) => sum + c.won, 0);
    return { items: paid, total, cuts, cut, net: total - cut, owner, taxLeft, week: normal, over, rest, restMonth, hourly,
      weekPay: f.wage ? Math.round(f.wage * rest) : 0, low: Math.round(hourly) < YEAR.minimum && !(f.salary && !f.week), mode: f.mode, five: f.five, hourlyPaid: !!f.wage };
  }
  const tidy = (n) => String(Math.round(n * 10) / 10);
  const won = (n) => Math.round(n).toLocaleString('ko-KR') + '원';

  /** 월세처럼 큰 돈은 만원으로 짧게. */
  const man = (n) => Math.round(n / 10000).toLocaleString('ko-KR') + '만원';

  /** 직원에게 보낼 글. 근로기준법 시행령 제27조의2가 정한 것(누구·지급일·총액·항목별 금액과 계산 방법·공제 내역)을 모두 담는다. */
  function slipText(p, name, date) {
    const line = (i) => '- ' + i.name + ' ' + won(i.won) + (i.how ? ' (' + i.how + ')' : '');
    return ['[급여명세서]', '이름: ' + name, '지급일: ' + date, '', '지급 합계 ' + won(p.total), ...p.items.map(line), '',
      '공제 합계 ' + won(p.cut), ...p.cuts.map(line), '', '받는 금액 ' + won(p.net)].join('\n');
  }

  /* ── 월세 ── */
  /** 월세를 묻는 말 → 값. 매출이 없으면 null. 재료비·인건비는 금액이나 퍼센트로 적는다. */
  function readRent(text) {
    const yearly = amount(text, '연\\s*매출|년\\s*매출|일\\s*년\\s*매출', true), daily = amount(text, '(?:하루|일)\\s*매출', true);
    const open = number(text, /(?:한\s*달|월)\s*(\d+)\s*일/) || 26;
    const sales = yearly ? yearly / 12 : daily ? daily * open : amount(text, '매출액?', true);
    if (!sales) return null;
    const part = (names) => { const m = text.match(new RegExp('(?:' + names + ')\\s*(?:은|는|이|가|도)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:%|프로|퍼센트)')); return m ? sales * m[1] / 100 : amount(text, names, true); };
    return { sales, days: daily ? open : 0, rent: amount(text, '월세|임대료|임차료', true), care: amount(text, '관리비', true) || 0,
      goods: part('재료비|식자재비?|원가|매입'), staff: part('인건비|직원\\s*월급|알바비'), other: part('배달비|공과금|기타') || 0,
      take: amount(text, '생활비|가져갈\\s*돈|남길\\s*돈|남기고\\s*싶은\\s*돈', true) || 0 };
  }
  /** 비율의 잣대(매출의 10%·15%)는 업계에서 흔히 쓰는 어림이며 정부 기준이 아니다. */
  function rent(f) {
    const known = f.goods !== null || f.staff !== null;
    const left = known ? f.sales - (f.goods || 0) - (f.staff || 0) - f.other : null;
    const burden = f.rent === null ? null : f.rent + f.care;
    const ratio = burden === null ? null : burden / f.sales * 100;
    return { easy: f.sales * 0.1, limit: f.sales * 0.15, ratio, level: ratio === null ? '' : ratio <= 10 ? '감당할 만해요' : ratio <= 15 ? '조금 부담돼요' : '많이 부담돼요',
      left, max: left === null ? null : Math.max(0, left - f.take - f.care), best: left === null ? f.sales * 0.1 : Math.min(f.sales * 0.1, Math.max(0, left - f.take - f.care)), after: left === null || burden === null ? null : left - burden };
  }

  /** 첫 화면의 묻기 칸에 적은 말이 계산으로 끝나는가. 다른 질문을 가로채지 않게 낱말이 분명할 때만 그렇다고 한다. */
  function wants(text) {
    if (/주휴|(?:급여|임금)\s*명세/.test(text)) return !!readPay(text);
    return /적정\s*(?:월세|임대료)/.test(text) && !!readRent(text);
  }

  const api = { money, amount, readPay, readRent, holidayHours, insurance, incomeTax, payslip, slipText, rent, wants, YEAR };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document === 'undefined') return;
  window.codiMemberPay = api;
  const el = (id) => document.getElementById(id);
  const form = el('calcForm');
  if (!form) return;
  let facts = null, slip = null, table = null;

  const pair = (name, value, small) => { const row = document.createElement('div'), dt = document.createElement('dt'), dd = document.createElement('dd'); dt.textContent = name; dd.textContent = value;
    if (small) { const s = document.createElement('small'); s.textContent = small; dt.append(s); } row.append(dt, dd); return row; };
  const say = (text) => { el('calcSay').textContent = text; };
  const notes = (box, lines) => box.replaceChildren(...lines.filter(Boolean).map((t) => { const li = document.createElement('li'); li.textContent = t; return li; }));

  function paintPay() {
    slip = payslip(facts, table);
    el('calcPay').hidden = !!slip.need; el('calcWeeks').hidden = !slip.need;
    if (slip.need) { say('일주일에 몇 시간 일하나요?'); return; }
    form.elements.mode.value = slip.mode;
    el('payNet').textContent = won(slip.net);
    el('payItems').replaceChildren(pair('지급 합계', won(slip.total)), ...slip.items.map((i) => pair(i.name, won(i.won), i.how)));
    el('payCuts').replaceChildren(pair('공제 합계', won(slip.cut)), ...slip.cuts.map((c) => pair(c.name, won(c.won))));
    el('payLow').hidden = !slip.low;
    el('payLow').textContent = slip.low ? '시간당 ' + won(slip.hourly) + '이라 2027년 최저임금 ' + won(YEAR.minimum) + '보다 적어요.' : '';
    notes(el('payNotes'), [
      slip.hourlyPaid ? (slip.rest ? '주휴수당은 일주일에 ' + won(slip.weekPay) + '(' + tidy(slip.rest) + '시간)이에요. 정한 날을 모두 나온 주에만 줘요.' : '일주일에 15시간보다 적게 일하면 주휴수당이 없어요.') : '월급에는 주휴수당이 들어 있는 것으로 계산했어요.',
      slip.hourlyPaid && !facts.month ? '한 달은 평균 4.345주로 계산했어요. 실제로 일한 시간이 다르면 「이번 달 86시간」처럼 적어 주세요.' : '',
      slip.items.some((i) => i.name === '연장근로수당') ? (slip.five ? '직원이 5명 이상이라 연장근로를 1.5배로 계산했어요.' : '연장근로는 1배로 계산했어요. 직원이 5명 이상이면 「직원 5명」이라고 적어 주세요. 1.5배로 계산해요.') : '',
      slip.owner ? '사장님이 따로 낼 보험료는 약 ' + won(slip.owner) + '이에요. 산재보험은 업종마다 달라서 뺐어요.' : '',
      slip.mode === 'insured' ? '소득세는 가족 ' + facts.family + '명 기준이에요. 가족이 더 있으면 「가족 3명」처럼 적어 주세요.' : '',
      slip.mode === 'freelance' ? '정해진 시간에 나와 사장님 지시로 일하면 3.3%가 아니라 직원으로 보는 경우가 많아요.' : '',
      slip.taxLeft ? '월 1,000만원이 넘으면 소득세를 계산하지 않아요. 홈택스 간이세액표를 봐 주세요.' : '']);
    say('');
  }
  function paintRent(f) {
    const r = rent(f);
    el('rentMax').textContent = man(r.best);
    el('rentPairs').replaceChildren(...[
      pair('한 달 매출', man(f.sales), f.days ? '한 달 ' + f.days + '일 영업으로 계산' : ''), pair('많아도', man(r.limit), '매출의 15%. 넘으면 많이 부담돼요'),
      r.max === null ? null : pair('비용을 빼고 낼 수 있는 월세', man(r.max), f.take ? '가져갈 돈 ' + man(f.take) + '을 남기고' : ''),
      r.ratio === null ? null : pair('지금 월세', tidy(r.ratio) + '%', r.level + (f.care ? ' (관리비 포함)' : '')), r.after === null ? null : pair('월세를 내고 남는 돈', man(r.after))].filter(Boolean));
    notes(el('rentNotes'), [r.max === null ? '「재료비 35%, 인건비 400만원」도 적으면 남는 돈으로 다시 계산해요.' : '', '적정 월세는 매출의 10%로 봤어요. 10%와 15%는 가게에서 흔히 쓰는 어림이고, 정부 기준은 아니에요.', '부가세와 카드 수수료는 빼지 않았어요.']);
    say('');
  }
  async function run() {
    const text = el('calcText').value;
    el('calcPay').hidden = el('calcRent').hidden = el('calcWeeks').hidden = true;
    const pay = readPay(text), place = pay ? null : readRent(text);
    if (!pay && !place) { say('금액을 찾지 못했어요. 「시급 11,000원, 주 20시간」이나 「매출 2,000만원, 월세 200만원」처럼 적어 주세요.'); return; }
    if (place) { el('calcRent').hidden = false; paintRent(place); el('calcRent').scrollIntoView({ block: 'start', behavior: 'smooth' }); return; }
    facts = pay;
    try { table = table || await fetch(TABLE).then((r) => { if (!r.ok) throw new Error(); return r.json(); }); }
    catch (_) { say('지금은 계산하지 못했어요. 인터넷을 확인하고 다시 눌러 주세요.'); return; }
    paintPay();
  }
  form.addEventListener('submit', (event) => { event.preventDefault(); run(); });
  document.querySelectorAll('[data-calc]').forEach((b) => b.addEventListener('click', () => { el('calcText').value = b.dataset.calc; run(); }));
  document.querySelectorAll('[data-week]').forEach((b) => b.addEventListener('click', () => { el('calcText').value = el('calcText').value.trim() + ', 주 ' + b.dataset.week + '시간'; run(); }));
  form.addEventListener('change', (event) => { if (event.target.name === 'mode' && facts) { facts.mode = event.target.value; paintPay(); } });
  const today = new Date();
  el('payDate').value = [today.getFullYear(), String(today.getMonth() + 1).padStart(2, '0'), String(today.getDate()).padStart(2, '0')].join('-');
  el('paySend').addEventListener('click', async () => {
    const name = el('payName').value.trim();
    if (!name || !el('payDate').value) { el('paySaid').textContent = '직원 이름과 지급일을 적어 주세요.'; el(name ? 'payDate' : 'payName').focus(); return; }
    const text = slipText(slip, name, el('payDate').value.replace(/-/g, '.'));
    const native = window.Capacitor?.isPluginAvailable?.('CodiShare') && window.Capacitor.Plugins.CodiShare;
    el('paySaid').textContent = '';
    try {
      if (native?.open) await native.open({ text });
      else if (navigator.share) await navigator.share({ text });
      else { await navigator.clipboard.writeText(text); el('paySaid').textContent = '복사했어요. 문자나 카톡에 붙여 넣으세요.'; }
    } catch (e) { if (e.name !== 'AbortError') el('paySaid').textContent = '보내는 화면을 열지 못했어요. 다시 눌러 주세요.'; }
  });
  /** 첫 화면의 묻기 칸에서 넘어온 말을 바로 계산한다. */
  api.open = (text) => { el('calcText').value = text.trim(); location.hash = '#calc'; run(); };
})();
