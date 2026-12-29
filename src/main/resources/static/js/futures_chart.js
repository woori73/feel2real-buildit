(function () {
  'use strict';
  const M = window.FuturesChartMath, L = window.LightweightCharts, STEPS = [1, 3, 5, 10, 30, 60], KEY = 'f2r.futures.step';
  const $ = id => document.getElementById(id);
  const css = name => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  let data = null, step = Number(localStorage.getItem(KEY)) || 5, chart = null, parts = null, first = true;
  if (!STEPS.includes(step)) step = 5;

  // 시각은 한국 시각 그대로 보이도록 날짜와 분을 UTC 초로 적는다.
  function stamp(day, minute) {
    const [h, m] = day.start.split(':').map(Number);
    return Date.parse(day.date + 'T00:00:00Z') / 1000 + (h * 60 + m + minute) * 60;
  }
  function two(n) { return String(n).padStart(2, '0'); }
  function clock(sec) { const d = new Date(sec * 1000); return two(d.getUTCHours()) + ':' + two(d.getUTCMinutes()); }
  function dayText(sec) { const d = new Date(sec * 1000); return (d.getUTCMonth() + 1) + '/' + d.getUTCDate(); }

  function build() {
    chart = L.createChart($('fcChart'), {
      autoSize: true,
      layout: { background: { color: css('--card') }, textColor: css('--soft'), fontSize: 13, attributionLogo: true },
      grid: { vertLines: { visible: false }, horzLines: { color: css('--line') } },
      rightPriceScale: { borderVisible: false }, crosshair: { mode: 0 },
      localization: { timeFormatter: t => dayText(t) + ' ' + clock(t) + '~' + clock(t + step * 60) },
      timeScale: { borderVisible: false, timeVisible: true, rightOffset: 3, tickMarkFormatter: (t, kind) => kind < 3 ? dayText(t) : clock(t) }
    });
    const line = (color, width, style) => chart.addSeries(L.LineSeries, { color, lineWidth: width, lineStyle: style || 0, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false, priceFormat: { type: 'price', precision: 2, minMove: 0.05 } });
    parts = {
      up: line(css('--band'), 2), mid: line(css('--mid'), 1, 2), down: line(css('--band'), 2),
      price: chart.addSeries(L.CandlestickSeries, { priceFormat: { type: 'price', precision: 2, minMove: 0.05 }, upColor: css('--rise'), borderUpColor: css('--rise'), wickUpColor: css('--rise'), downColor: css('--fall'), borderDownColor: css('--fall'), wickDownColor: css('--fall') })
    };
    parts.lines = M.LINES.map(n => line(css('--line' + n), 1));
    parts.volume = chart.addSeries(L.HistogramSeries, { priceFormat: { type: 'volume' }, priceLineVisible: false, lastValueVisible: false }, 1);
    parts.rsi = chart.addSeries(L.LineSeries, { color: css('--ink'), lineWidth: 1, priceLineVisible: false, crosshairMarkerVisible: false,
      autoscaleInfoProvider: () => ({ priceRange: { minValue: 10, maxValue: 90 } }) }, 2);
    for (const v of [70, 30]) parts.rsi.createPriceLine({ price: v, color: css('--mid'), lineWidth: 1, lineStyle: 2, axisLabelVisible: false });
    parts.price.priceScale().applyOptions({ scaleMargins: { top: 0.06, bottom: 0.06 } });
    chart.panes().forEach((p, i) => p.setStretchFactor([6, 1.6, 1.4][i]));
    parts.marks = L.createSeriesMarkers(parts.price, []);
    parts.slants = [];
  }

  function draw() {
    const all = {};
    for (const s of STEPS) all[s] = M.extras(M.bands(M.candles(data.days, s, !data.live)));
    const list = all[step], time = c => stamp(data.days[c.day], c.from), today = data.days[data.days.length - 1];
    if (!chart) build();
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
      ...turns.map(d => ({ time: time(list[d.at]), position: d.side > 0 ? 'belowBar' : 'aboveBar', shape: d.side > 0 ? 'arrowUp' : 'arrowDown', size: 1.2, color: css('--turn') }))
    ].sort((a, b) => a.time - b.time));
    const open = today.bars[0][1], last = today.bars[today.bars.length - 1][4];
    if (parts.open) parts.price.removePriceLine(parts.open);
    parts.open = parts.price.createPriceLine({ price: open, color: css('--soft'), lineWidth: 1, lineStyle: 1, axisLabelVisible: true, title: '시가' });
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
    $('fcTell').replaceChildren(...M.explain(all, open).map(t => { const p = document.createElement('p'); p.textContent = t; return p; }));
  }

  // 다이버전스의 두 꼭대기(바닥)를 가격 칸과 RSI 칸에 선으로 잇는다. 선이 그대로면 다시 만들지 않는다.
  function slants(list, turns, time) {
    const key = JSON.stringify([step, turns]);
    if (parts.slantKey === key) return;
    parts.slantKey = key;
    parts.slants.splice(0).forEach(s => chart.removeSeries(s));
    const range = parts.rsi.options().autoscaleInfoProvider;
    for (const d of turns) for (const pane of [0, 2]) {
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
      data = next; $('fcNote').hidden = true; $('fcBody').hidden = false; draw();
    } catch (e) {
      $('fcNote').textContent = '시세를 불러오지 못했어요. 잠시 뒤 다시 불러올게요.'; $('fcNote').hidden = false;
    }
  }
  for (const id of ['fcLines', 'fcTurns']) $(id).addEventListener('change', () => { if (data) draw(); });
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { if (!data) return; if (chart) chart.remove(); chart = null; first = true; draw(); });
  load();
  setInterval(() => { if (!document.hidden && (!data || data.live)) load(); }, 10000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) load(); });
})();
