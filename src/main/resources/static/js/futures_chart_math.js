/* 볼린저밴드 차트 계산. 1분봉을 개장 시각부터 n분씩 묶고, 전날 봉에 이어 20봉 평균과 표준편차 2배로 밴드를 그린다. */
(function (root) {
  'use strict';
  const LOOK = 20, WIDE = 2, LINES = [5, 10, 30], RSI = 14, BURST = 2, SIDE = 3;

  /** days: [{date, bars:[[분, 시, 고, 저, 종, 거래량]…]}]. 분은 개장부터 센다. done이 false인 마지막 봉은 아직 만들어지는 중이다. */
  function candles(days, step, finished) {
    const out = [];
    days.forEach((day, d) => {
      for (const b of day.bars) {
        const slot = Math.floor(b[0] / step), last = out[out.length - 1];
        if (last && last.day === d && last.slot === slot) {
          last.high = Math.max(last.high, b[2]); last.low = Math.min(last.low, b[3]); last.close = b[4]; last.until = b[0] + 1; last.volume += b[5] || 0;
        } else out.push({ day: d, slot, from: slot * step, until: b[0] + 1, open: b[1], high: b[2], low: b[3], close: b[4], volume: b[5] || 0 });
      }
    });
    const tail = out[out.length - 1];
    out.forEach(c => { c.done = c !== tail || finished || c.until >= (c.slot + 1) * step; });
    return out;
  }

  /** 각 봉에 mid·up·down을 붙인다. 앞에 봉이 모자라면 붙이지 않는다. */
  function bands(list) {
    list.forEach((c, i) => {
      if (i < LOOK - 1) return;
      const w = list.slice(i - LOOK + 1, i + 1).map(x => x.close);
      const mid = w.reduce((a, b) => a + b, 0) / LOOK;
      const sd = Math.sqrt(w.reduce((a, b) => a + (b - mid) * (b - mid), 0) / LOOK);
      c.mid = mid; c.up = mid + WIDE * sd; c.down = mid - WIDE * sd;
    });
    return list;
  }

  /** 평균 가격선(line5·line10·line30), RSI, 거래량이 지난 날들 같은 시각의 몇 배인지(times)를 붙인다. */
  function extras(list) {
    const past = {};
    let up = 0, down = 0;
    list.forEach((c, i) => {
      for (const n of LINES) if (i >= n - 1) c['line' + n] = list.slice(i - n + 1, i + 1).reduce((a, x) => a + x.close, 0) / n;
      const d = i ? c.close - list[i - 1].close : 0;
      up = (up * (RSI - 1) + Math.max(d, 0)) / RSI; down = (down * (RSI - 1) + Math.max(-d, 0)) / RSI;
      if (i >= RSI) c.rsi = up + down ? 100 * up / (up + down) : 50;
      const h = past[c.slot] || (past[c.slot] = []);
      if (h.length >= 3 && c.volume) c.times = c.volume / (h.reduce((a, b) => a + b, 0) / h.length);
      if (c.done && c.volume) h.push(c.volume);
    });
    return list;
  }

  /** 가격선 셋이 짧은 것부터 위로 늘어서면 1, 아래로 늘어서면 -1, 섞이면 0. */
  function lined(c) {
    const v = LINES.map(n => c['line' + n]);
    if (v.some(x => x === undefined)) return 0;
    return v[0] > v[1] && v[1] > v[2] ? 1 : v[0] < v[1] && v[1] < v[2] ? -1 : 0;
  }

  /** 끝난 봉의 종가가 밴드 밖으로 처음 나간 자리. */
  function breaks(list) {
    const out = [];
    for (let i = 1; i < list.length; i++) {
      const a = list[i - 1], b = list[i];
      if (a.up === undefined || !b.done) continue;
      if (b.close > b.up && a.close <= a.up) out.push({ at: i, side: 1 });
      if (b.close < b.down && a.close >= a.down) out.push({ at: i, side: -1 });
    }
    return out;
  }

  /**
   * 다이버전스: 가격은 앞 꼭대기만큼 오르거나 더 올랐는데 RSI 꼭대기는 낮으면 -1, 바닥에서 거꾸로면 1.
   * 꼭대기와 바닥은 양옆 봉 3개로 정하므로 at(알게 된 봉)은 b(두 번째 꼭대기·바닥)보다 3봉 늦다. 끝난 봉만 본다.
   */
  function divergences(list) {
    const out = [], full = list.filter(c => c.done), seen = { '1': [], '-1': [] };
    for (let i = 2 * SIDE; i < full.length; i++) for (const side of [-1, 1]) {
      const p = i - SIDE, v = c => side < 0 ? c.high : -c.low, r = c => side < 0 ? c.rsi : 100 - c.rsi;
      if (full[p].rsi === undefined || full.slice(p - SIDE, i + 1).some(c => v(c) > v(full[p]))) continue;
      const q = [...seen[side]].reverse().find(x => p - x >= 5);
      if (q !== undefined && p - q <= 40 && r(full[q]) >= 55 && r(full[p]) <= r(full[q]) - 3
        && full.slice(q, p).every(c => v(full[p]) >= v(c) - 0.5)) out.push({ a: q, b: p, at: i, side });
      seen[side].push(p);
    }
    return out;
  }

  /**
   * 가격선 셋이 늘어선 채 모두 한쪽으로 움직이고, 그쪽 밴드 선도 함께 움직이며, 종가가 그쪽 선 가까이 있으면 1(위)·-1(아래), 아니면 0. 두 봉 전과 견준다.
   * near는 밴드 폭의 얼마만큼 그쪽 선에 다가서야 하는지이며 서버가 준다. 없으면 찾지 않는다.
   */
  function riding(list, i, near) {
    const c = list[i], b = list[i - 2];
    if (!near || !b || b.up === undefined || b.line30 === undefined) return 0;
    const half = c.up - c.mid, s = lined(c);
    if (!s || !(half > 0) || s * (c.close - c.mid) < near * half) return 0;
    if (s > 0 ? c.up <= b.up : c.down >= b.down) return 0;
    return LINES.every(n => s * (c['line' + n] - b['line' + n]) > 1e-9) ? s : 0;
  }
  /** 함께 움직이기 시작한 봉들. 끝난 봉만 본다. */
  function rides(list, near) {
    const out = [];
    let before = 0;
    list.forEach((c, i) => { if (!c.done) return; const s = riding(list, i, near); if (s && s !== before) out.push({ at: i, side: s }); before = s; });
    return out;
  }

  /** 마지막 봉의 상태. side 1 위, -1 아래, 0 가운데. */
  function state(list) {
    const c = list[list.length - 1];
    if (!c || c.up === undefined) return { side: 0, out: false, text: '봉이 모자람' };
    if (c.close > c.up) return { side: 1, out: true, text: '윗선 밖' };
    if (c.close < c.down) return { side: -1, out: true, text: '아랫선 밖' };
    if (c.close === c.mid) return { side: 0, out: false, text: '가운데' };
    return c.close > c.mid ? { side: 1, out: false, text: '위쪽' } : { side: -1, out: false, text: '아래쪽' };
  }

  /** 밴드 폭이 최근 100봉 가운데 얼마나 좁은가(0 가장 좁음 ~ 1 가장 넓음). 봉이 모자라면 null. */
  function width(list) {
    const w = list.filter(c => c.up !== undefined).slice(-101).map(c => c.up - c.down);
    if (w.length < 30) return null;
    const now = w.pop();
    return w.filter(x => x < now).length / w.length;
  }

  /** 지금 모습을 쉬운 말로. 사고팔라는 말은 하지 않는다. all: {step: list}, open: 오늘 시가. */
  function explain(all, open, near) {
    const steps = Object.keys(all).map(Number).sort((a, b) => a - b), s = steps.map(k => state(all[k]));
    const up = s.filter(x => x.side > 0).length, down = s.filter(x => x.side < 0).length, out = [];
    out.push(up === s.length ? '모든 봉이 가운데선 위에 있습니다.' : down === s.length ? '모든 봉이 가운데선 아래에 있습니다.'
      : `${s.length}개 봉 가운데 ${up}개는 가운데선 위, ${down}개는 아래에 있어 방향이 갈립니다.`);
    const five = all[5] || all[steps[0]], now = state(five), c = five[five.length - 1], w = width(five);
    if (now.out) out.push(`5분봉이 ${now.side > 0 ? '윗선 위로' : '아랫선 아래로'} 나가 있습니다.` + (c.done ? '' : ' 봉이 아직 끝나지 않아 다시 안으로 들어올 수 있습니다.'));
    else if (w !== null && w <= 0.3) out.push('5분봉 밴드가 요즘보다 좁습니다. 좁아진 뒤에는 한쪽으로 크게 움직이는 일이 있습니다.');
    else if (w !== null && w >= 0.7) out.push('5분봉 밴드가 요즘보다 넓습니다. 이미 크게 움직인 뒤입니다.');
    const s5 = c ? lined(c) : 0, full = [...five].reverse().find(x => x.done);
    const r5 = five.length > 2 ? riding(five, five.length - 1, near) : 0;
    if (r5) out.push(`5분봉 가격선들이 ${r5 > 0 ? '윗선과 함께 올라가고' : '아랫선과 함께 내려가고'} 있습니다.` + (c.done ? '' : ' 봉이 아직 끝나지 않았습니다.'));
    else if (s5) out.push(`5분봉 가격선 세 개가 모두 ${s5 > 0 ? '위' : '아래'}쪽으로 늘어서 있습니다.`);
    else if (c && c.line30 !== undefined) out.push('5분봉 가격선이 서로 섞여 뚜렷한 방향이 없습니다.');
    if (full && full.times) out.push(`방금 끝난 5분봉 거래량은 같은 시각 평소의 ${full.times.toFixed(1)}배입니다.` + (full.times >= BURST ? ' 거래가 크게 터졌습니다. 흐름이 세지거나 바뀌는 자리일 수 있습니다.' : ''));
    if (c && c.rsi !== undefined && (c.rsi >= 70 || c.rsi <= 30)) out.push(`RSI가 ${Math.round(c.rsi)}입니다. 최근 ${c.rsi >= 70 ? '오른' : '내린'} 힘이 한쪽으로 많이 쏠렸습니다.`);
    for (const k of [10, 30]) {
      const d = all[k] && divergences(all[k]).pop();
      if (d && d.at >= all[k].filter(x => x.done).length - 6) out.push(d.side < 0
        ? `${k}분봉에 하락 다이버전스가 나왔습니다. 가격은 앞 꼭대기만큼 올랐는데 RSI는 더 낮아, 오르는 힘이 약해진 모습입니다.`
        : `${k}분봉에 상승 다이버전스가 나왔습니다. 가격은 앞 바닥만큼 내렸는데 RSI는 더 높아, 내리는 힘이 약해진 모습입니다.`);
    }
    if (open && c) out.push(c.close > open ? '가격은 오늘 시가보다 위입니다.' : c.close < open ? '가격은 오늘 시가보다 아래입니다.' : '가격은 오늘 시가와 같습니다.');
    return out;
  }

  const api = { LINES, BURST, candles, bands, extras, lined, riding, rides, breaks, divergences, state, width, explain };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.FuturesChartMath = api;
})(typeof window === 'undefined' ? globalThis : window);
