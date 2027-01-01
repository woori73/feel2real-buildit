(function () {
  'use strict';
  const M = window.FuturesChartMath, L = window.LightweightCharts, STEPS = [1, 3, 5, 10, 30, 60], KEY = 'f2r.futures.step';
  const $ = id => document.getElementById(id);
  const css = name => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  let data = null, step = Number(localStorage.getItem(KEY)) || 5, chart = null, parts = null, first = true, pair = null, hand = null;
  const PAIR = 'f2r.futures.pair';
  if (!STEPS.includes(step)) step = 5;

  // 시각은 한국 시각 그대로 보이도록 날짜와 분을 UTC 초로 적는다.
  function stamp(day, minute) {
    const [h, m] = day.start.split(':').map(Number);
    return Date.parse(day.date + 'T00:00:00Z') / 1000 + (h * 60 + m + minute) * 60;
  }
  function two(n) { return String(n).padStart(2, '0'); }
  function clock(sec) { const d = new Date(sec * 1000); return two(d.getUTCHours()) + ':' + two(d.getUTCMinutes()); }
  function dayText(sec) { const d = new Date(sec * 1000); return (d.getUTCMonth() + 1) + '/' + d.getUTCDate(); }

  const withPair = () => !!(pair && pair.call && (pair.call.days.length || pair.put.days.length) && $('fcOptions').checked);

  function build() {
    const at = withPair() ? 3 : 1; // 콜·풋 칸이 있으면 거래량은 네 번째 칸
    $('fcChart').classList.toggle('has-pair', at === 3);
    chart = L.createChart($('fcChart'), {
      autoSize: true,
      layout: { background: { color: css('--card') }, textColor: css('--soft'), fontSize: 13, attributionLogo: true },
      grid: { vertLines: { visible: false }, horzLines: { color: css('--line') } },
      rightPriceScale: { borderVisible: false }, crosshair: { mode: 0 },
      // 휴대폰에서 차트 위를 세로로 밀면 화면이 내려가게 한다. 가로 밀기와 두 손가락 확대는 차트가 받는다.
      handleScroll: { vertTouchDrag: false },
      localization: { timeFormatter: t => dayText(t) + ' ' + clock(t) + '~' + clock(t + step * 60) },
      timeScale: { borderVisible: false, timeVisible: true, rightOffset: 3, tickMarkFormatter: (t, kind) => kind < 3 ? dayText(t) : clock(t) }
    });
    const line = (color, width, style) => chart.addSeries(L.LineSeries, { color, lineWidth: width, lineStyle: style || 0, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, priceFormat: { type: 'price', precision: 2, minMove: 0.05 } });
    parts = {
      up: line(css('--band'), 2), mid: line(css('--mid'), 1, 2), down: line(css('--band'), 2),
      price: chart.addSeries(L.CandlestickSeries, { priceFormat: { type: 'price', precision: 2, minMove: 0.05 }, upColor: css('--rise'), borderUpColor: css('--rise'), wickUpColor: css('--rise'), downColor: css('--fall'), borderDownColor: css('--fall'), wickDownColor: css('--fall') })
    };
    parts.at = at;
    parts.lines = M.LINES.map(n => line(css('--line' + n), 1));
    // 칸은 차례대로 생기므로 거래량보다 먼저 만든다.
    parts.options = at === 3 ? ['call', 'put'].map((k, i) => {
      const edge = () => chart.addSeries(L.LineSeries, { color: css('--band'), lineWidth: 1, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false }, i + 1);
      return { key: k, up: edge(), down: edge(), mid: chart.addSeries(L.LineSeries, { color: css('--mid'), lineWidth: 1, lineStyle: 2, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false }, i + 1),
        price: chart.addSeries(L.CandlestickSeries, { title: i ? '풋' : '콜', priceFormat: { type: 'price', precision: 2, minMove: 0.01 }, upColor: css('--rise'), borderUpColor: css('--rise'), wickUpColor: css('--rise'), downColor: css('--fall'), borderDownColor: css('--fall'), wickDownColor: css('--fall') }, i + 1) };
    }) : [];
    parts.volume = chart.addSeries(L.HistogramSeries, { priceFormat: { type: 'volume' }, priceLineVisible: false, lastValueVisible: false }, at);
    parts.rsi = chart.addSeries(L.LineSeries, { color: css('--ink'), lineWidth: 1, priceLineVisible: false, crosshairMarkerVisible: false,
      autoscaleInfoProvider: () => ({ priceRange: { minValue: 10, maxValue: 90 } }) }, at + 1);
    for (const v of [70, 30]) parts.rsi.createPriceLine({ price: v, color: css('--mid'), lineWidth: 1, lineStyle: 2, axisLabelVisible: false });
    parts.price.priceScale().applyOptions({ scaleMargins: { top: 0.06, bottom: 0.06 } });
    chart.panes().forEach((p, i) => p.setStretchFactor((at === 3 ? [6, 2.4, 2.4, 1.2, 1.2] : [6, 1.6, 1.4])[i]));
    parts.marks = L.createSeriesMarkers(parts.price, []);
    parts.slants = [];
  }

  function draw() {
    const all = {};
    for (const s of STEPS) all[s] = M.extras(M.bands(M.candles(data.days, s, !data.live)));
    const list = all[step], time = c => stamp(data.days[c.day], c.from), today = data.days[data.days.length - 1];
    if (chart && parts.at !== (withPair() ? 3 : 1)) { chart.remove(); chart = null; first = true; }
    if (!chart) build();
    drawPair();
    parts.price.setData(list.map(c => ({ time: time(c), open: c.open, high: c.high, low: c.low, close: c.close })));
    for (const k of ['up', 'mid', 'down']) parts[k].setData(list.filter(c => c[k] !== undefined).map(c => ({ time: time(c), value: c[k] })));
    M.LINES.forEach((n, i) => {
      parts.lines[i].applyOptions({ visible: $('fcLines').checked });
      parts.lines[i].setData(list.filter(c => c['line' + n] !== undefined).map(c => ({ time: time(c), value: c['line' + n] })));
    });
    parts.volume.setData(list.map(c => ({ time: time(c), value: c.volume, color: css((c.close >= c.open ? '--rise' : '--fall') + (c.times >= M.BURST ? '' : '-pale')) })));
    parts.rsi.setData(list.filter(c => c.rsi !== undefined).map(c => ({ time: time(c), value: c.rsi })));
    const turns = $('fcTurns').checked ? M.divergences(list) : [];
    slants(list, turns.slice(-12), time); // 앞 봉 길이의 선이 남은 채 표시를 찍으면 자리가 밀린다
    parts.marks.setMarkers([
      ...M.breaks(list).map(b => ({ time: time(list[b.at]), position: b.side > 0 ? 'aboveBar' : 'belowBar', shape: 'circle', size: 0.7, color: css(b.side > 0 ? '--rise' : '--fall') })),
      ...M.rides(list, hand && hand.ride).map(b => ({ time: time(list[b.at]), position: b.side > 0 ? 'belowBar' : 'aboveBar', shape: 'square', size: 0.8, color: css('--ride') })),
      ...pressed(list, time),
      ...turns.map(d => ({ time: time(list[d.at]), position: d.side > 0 ? 'belowBar' : 'aboveBar', shape: d.side > 0 ? 'arrowUp' : 'arrowDown', size: 1.2, color: css('--turn') }))
    ].sort((a, b) => a.time - b.time));
    const open = today.bars[0][1], last = today.bars[today.bars.length - 1][4];
    if (parts.open) parts.price.removePriceLine(parts.open);
    parts.open = parts.price.createPriceLine({ price: open, color: css('--soft'), lineWidth: 1, lineStyle: 1, axisLabelVisible: true, title: '시가' });
    entryLine();
    if (first) { first = false; chart.timeScale().setVisibleLogicalRange({ from: list.length - Math.min(90, Math.max(65, $('fcChart').clientWidth / 8)), to: list.length + 2 }); }

    $('fcSteps').replaceChildren(...STEPS.map(s => {
      const st = M.state(all[s]), b = document.createElement('button');
      b.type = 'button'; b.className = 'fc-step' + (st.side > 0 ? ' is-up' : st.side < 0 ? ' is-down' : '') + (st.out ? ' is-out' : '');
      b.setAttribute('aria-pressed', String(s === step));
      const name = document.createElement('b'), text = document.createElement('span');
      name.textContent = s + '분'; text.textContent = st.text; b.append(name, text);
      b.onclick = () => { step = s; localStorage.setItem(KEY, s); first = true; draw(); };
      return b;
    }));
    $('fcPrice').textContent = last.toFixed(2);
    const gap = last - open;
    $('fcGap').textContent = '시가보다 ' + (gap > 0 ? '+' : gap < 0 ? '−' : '') + Math.abs(gap).toFixed(2);
    $('fcGap').className = gap > 0 ? 'is-up' : gap < 0 ? 'is-down' : '';
    $('fcWhen').textContent = dayText(stamp(today, 0)) + ' ' + clock(stamp(today, today.bars[today.bars.length - 1][0] + 1)) + (data.live ? ' 기준' : ' 마감');
    $('fcTell').replaceChildren(...M.explain(all, open, hand && hand.ride).map(t => { const p = document.createElement('p'); p.textContent = t; return p; }));
  }

  /** 콜·풋 칸. 선물과 같은 봉 길이로 묶고 같은 시각에 맞춘다. 5분마다 모은 가격이면 그보다 짧은 봉은 점처럼 보인다. */
  function drawPair() {
    for (const o of parts.options) {
      const side = pair[o.key], list = M.bands(M.candles(side.days, step, !data.live)), time = c => stamp(side.days[c.day], c.from);
      o.price.setData(list.map(c => ({ time: time(c), open: c.open, high: c.high, low: c.low, close: c.close })));
      for (const k of ['up', 'mid', 'down']) o[k].setData(list.filter(c => c[k] !== undefined).map(c => ({ time: time(c), value: c[k] })));
    }
    $('fcPair').hidden = !parts.options.length;
    if (!parts.options.length) return;
    $('fcExpiry').replaceChildren(...pair.choices.map(x => {
      const b = document.createElement('button'), [, m, d] = x.day.split('-').map(Number);
      b.type = 'button'; b.textContent = x.name + ' ' + m + '/' + d; b.setAttribute('aria-pressed', String(x.code === pair.expiry));
      b.onclick = () => { localStorage.setItem(PAIR, x.code); pair = { ...pair, expiry: x.code, strike: null }; loadPair(); };
      return b;
    }));
    const tell = (name, side) => {
      const day = side.days[side.days.length - 1];
      if (!day) return name + ' ' + pair.strike + ' 시세 없음';
      const now = day.bars[day.bars.length - 1][4], from = day.bars[0][1], gap = now - from;
      return name + ' ' + pair.strike + '  ' + now.toFixed(2) + ' (시가보다 ' + (gap > 0 ? '+' : gap < 0 ? '−' : '') + Math.abs(gap).toFixed(2) + ')';
    };
    $('fcCall').textContent = tell('콜', pair.call); $('fcPut').textContent = tell('풋', pair.put);
  }

  const won = n => (n > 0 ? '+' : n < 0 ? '−' : '') + Math.abs(n).toLocaleString('ko-KR') + '원';
  const tone = n => n > 0 ? 'is-up' : n < 0 ? 'is-down' : '';
  const holding = () => hand && hand.trades.find(t => !t.exitAt);
  /** 직접 누른 자리를 지금 보는 봉에 표시한다. */
  function pressed(list, time) {
    if (!hand) return [];
    const out = [], put = (clockText, text, above, color) => {
      const [h, m, s] = clockText.split(':').map(Number), at = Date.parse(hand.day + 'T00:00:00Z') / 1000 + h * 3600 + m * 60 + (s || 0);
      const c = [...list].reverse().find(x => time(x) <= at);
      if (c && at - time(c) < 86400 / 4) out.push({ time: time(c), position: above ? 'aboveBar' : 'belowBar', shape: above ? 'arrowDown' : 'arrowUp', size: 1, color, text });
    };
    for (const t of hand.trades) {
      put(t.entryAt, t.side > 0 ? '매수' : '매도', t.side < 0, css(t.side > 0 ? '--rise' : '--fall'));
      if (t.exitAt) put(t.exitAt, '청산', t.side > 0, css('--soft'));
    }
    return out;
  }
  function entryLine() {
    const h = holding();
    if (parts.entry) { parts.price.removePriceLine(parts.entry); parts.entry = null; }
    if (h) parts.entry = parts.price.createPriceLine({ price: h.entry, color: css(h.side > 0 ? '--rise' : '--fall'), lineWidth: 2, lineStyle: 0, axisLabelVisible: true, title: h.side > 0 ? '매수' : '매도' });
  }
  function drawHand(note) {
    const h = holding(), p = $('fcHeld');
    p.className = '';
    if (note) p.textContent = note;
    else if (h) {
      p.className = tone(h.won || 0);
      p.textContent = (h.side > 0 ? '모의 매수 ' : '모의 매도 ') + h.entry.toFixed(2) + ' 보유 · ' + (h.points === null ? '호가를 받는 중' : (h.points > 0 ? '+' : h.points < 0 ? '−' : '') + Math.abs(h.points).toFixed(2) + '포인트 ' + won(h.won));
    } else p.textContent = hand.open ? '모의 매매 · 들고 있는 계약 없음' : '모의 매매 · 장이 열리면 누를 수 있어요';
    $('fcBuy').disabled = $('fcSell').disabled = !hand.open || !!h;
    $('fcClose').disabled = !hand.open || !h;
    const row = (left, right, cls) => { const d = document.createElement('div'), a = document.createElement('span'), b = document.createElement('b'); d.className = 'fc-row'; a.textContent = left; b.textContent = right; b.className = cls || ''; d.append(a, b); return d; };
    const day = Number(hand.day.slice(5, 7)) + '/' + Number(hand.day.slice(8)), done = hand.trades.filter(t => t.exitAt), sum = done.reduce((a, t) => a + t.won, 0);
    $('fcTrades').replaceChildren(...done.map(t => row((t.side > 0 ? '매수 ' : '매도 ') + t.entryAt.slice(0, 5) + ' ' + t.entry.toFixed(2) + ' → ' + t.exitAt.slice(0, 5) + ' ' + t.exit.toFixed(2) + (t.reason === '장 마감' ? ' (장 마감)' : ''), won(t.won), tone(t.won))),
      row(day + ' 직접 · ' + done.length + '번', won(sum), tone(sum)));
    $('fcRivals').replaceChildren(...hand.rivals.map(r => row(day + ' ' + r.name + ' · ' + r.trades + '번' + (r.holding ? ' (보유 중)' : ''), won(r.won), tone(r.won))),
      ...(hand.total.trades ? [row('지금까지 직접 · ' + hand.total.trades + '번 중 ' + hand.total.wins + '번 이익', won(hand.total.won), tone(hand.total.won))] : []));
  }
  async function loadHand() {
    try {
      const r = await fetch('/api/admin/futures/hand', { headers: { Accept: 'application/json' }, cache: 'no-store' });
      if (!r.ok) throw new Error();
      const before = JSON.stringify(hand && hand.trades.map(t => [t.seq, t.exitAt]));
      hand = await r.json(); drawHand();
      if (data && before !== JSON.stringify(hand.trades.map(t => [t.seq, t.exitAt]))) draw();
    } catch (e) { $('fcHeld').textContent = '모의 매매 기록을 불러오지 못했어요. 다시 불러올게요.'; }
  }
  let busy = false;
  async function press(act) {
    if (busy) return;
    busy = true; for (const id of ['fcBuy', 'fcSell', 'fcClose']) $(id).disabled = true;
    try {
      const r = await fetch('/api/admin/futures/hand', { method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json' }, body: JSON.stringify({ act }) });
      const got = await r.json().catch(() => ({}));
      if (r.ok) { hand = got; drawHand(); if (data) draw(); } else { await loadHand(); if (hand) drawHand(got.message || '적지 못했어요. 한 번 더 눌러 주세요.'); }
    } catch (e) { await loadHand(); if (hand) drawHand('연결이 끊겼어요. 기록을 확인하고 다시 눌러 주세요.'); } finally { busy = false; }
  }
  $('fcBuy').onclick = () => press('BUY'); $('fcSell').onclick = () => press('SELL'); $('fcClose').onclick = () => press('CLOSE');

  /** 콜·풋. 못 받아도 선물 차트는 그대로 쓴다. */
  let asking = false;
  async function loadPair() {
    if (asking || !data || !$('fcOptions').checked) return;
    asking = true;
    const today = data.days[data.days.length - 1], want = localStorage.getItem(PAIR) || '';
    const q = new URLSearchParams({ price: today.bars[today.bars.length - 1][4] });
    if (want) q.set('expiry', want);
    if (pair && pair.strike && (!want || pair.expiry === want)) { q.set('strike', pair.strike); q.set('expiry', pair.expiry); }
    try {
      const r = await fetch('/api/admin/futures/pair?' + q, { headers: { Accept: 'application/json' }, cache: 'no-store' });
      if (!r.ok) throw new Error();
      const got = await r.json();
      if (got.call) { pair = got; draw(); }
    } catch (e) { /* 다음 차례에 다시 받는다 */ } finally { asking = false; }
    if ((localStorage.getItem(PAIR) || '') !== want) loadPair();
  }

  // 다이버전스의 두 꼭대기(바닥)를 가격 칸과 RSI 칸에 선으로 잇는다. 선이 그대로면 다시 만들지 않는다.
  function slants(list, turns, time) {
    const key = JSON.stringify([step, turns]);
    if (parts.slantKey === key) return;
    parts.slantKey = key;
    parts.slants.splice(0).forEach(s => chart.removeSeries(s));
    const range = parts.rsi.options().autoscaleInfoProvider;
    for (const d of turns) for (const pane of [0, parts.at + 1]) {
      const value = c => pane ? c.rsi : d.side > 0 ? c.low : c.high;
      const s = chart.addSeries(L.LineSeries, { color: css('--turn'), lineWidth: 2, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, autoscaleInfoProvider: pane ? range : () => null }, pane);
      s.setData([list[d.a], list[d.b]].map(c => ({ time: time(c), value: value(c) })));
      parts.slants.push(s);
    }
  }

  /** 처음에는 30거래일을 받고, 그 뒤로는 마지막 날만 받아 바꿔 끼운다. */
  async function load() {
    try {
      const r = await fetch('/api/admin/futures/chart?days=' + (data ? 1 : 30), { headers: { Accept: 'application/json' }, cache: 'no-store' });
      if (!r.ok) throw new Error();
      const next = await r.json();
      if (!next.days.length) { $('fcNote').textContent = '아직 받은 시세가 없어요.'; $('fcNote').hidden = false; return; }
      if (data) next.days = [...data.days.filter(d => d.date < next.days[0].date), ...next.days];
      data = next; $('fcNote').hidden = true; $('fcBody').hidden = false; draw(); loadPair();
    } catch (e) {
      $('fcNote').textContent = '시세를 불러오지 못했어요. 잠시 뒤 다시 불러올게요.'; $('fcNote').hidden = false;
    }
  }
  for (const id of ['fcLines', 'fcTurns']) $(id).addEventListener('change', () => { if (data) draw(); });
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { if (!data) return; if (chart) chart.remove(); chart = null; first = true; draw(); });
  $('fcOptions').addEventListener('change', () => { if (data) { draw(); loadPair(); } });
  load(); loadHand();
  setInterval(() => { if (!document.hidden && !busy && hand && hand.open) loadHand(); }, 3000);
  setInterval(() => { if (!document.hidden && !busy && !(hand && hand.open)) loadHand(); }, 30000);
  setInterval(() => { if (!document.hidden && (!data || data.live)) load(); }, 10000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { load(); loadHand(); } });
})();
