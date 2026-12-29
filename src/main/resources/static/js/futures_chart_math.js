/* 볼린저밴드 차트 계산. 1분봉을 개장 시각부터 n분씩 묶고, 전날 봉에 이어 20봉 평균과 표준편차 2배로 밴드를 그린다. */
(function (root) {
  'use strict';
  const LOOK = 20, WIDE = 2;

  /** days: [{date, bars:[[분, 시, 고, 저, 종]…]}]. 분은 개장부터 센다. done이 false인 마지막 봉은 아직 만들어지는 중이다. */
  function candles(days, step, finished) {
    const out = [];
    days.forEach((day, d) => {
      for (const b of day.bars) {
        const slot = Math.floor(b[0] / step), last = out[out.length - 1];
        if (last && last.day === d && last.slot === slot) {
          last.high = Math.max(last.high, b[2]); last.low = Math.min(last.low, b[3]); last.close = b[4]; last.until = b[0] + 1;
        } else out.push({ day: d, slot, from: slot * step, until: b[0] + 1, open: b[1], high: b[2], low: b[3], close: b[4] });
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
  function explain(all, open) {
    const steps = Object.keys(all).map(Number).sort((a, b) => a - b), s = steps.map(k => state(all[k]));
    const up = s.filter(x => x.side > 0).length, down = s.filter(x => x.side < 0).length, out = [];
    out.push(up === s.length ? '모든 봉이 가운데선 위에 있습니다.' : down === s.length ? '모든 봉이 가운데선 아래에 있습니다.'
      : `${s.length}개 봉 가운데 ${up}개는 가운데선 위, ${down}개는 아래에 있어 방향이 갈립니다.`);
    const five = all[5] || all[steps[0]], now = state(five), c = five[five.length - 1], w = width(five);
    if (now.out) out.push(`5분봉이 ${now.side > 0 ? '윗선 위로' : '아랫선 아래로'} 나가 있습니다.` + (c.done ? '' : ' 봉이 아직 끝나지 않아 다시 안으로 들어올 수 있습니다.'));
    else if (w !== null && w <= 0.3) out.push('5분봉 밴드가 요즘보다 좁습니다. 좁아진 뒤에는 한쪽으로 크게 움직이는 일이 있습니다.');
    else if (w !== null && w >= 0.7) out.push('5분봉 밴드가 요즘보다 넓습니다. 이미 크게 움직인 뒤입니다.');
    if (open && c) out.push(c.close > open ? '가격은 오늘 시가보다 위입니다.' : c.close < open ? '가격은 오늘 시가보다 아래입니다.' : '가격은 오늘 시가와 같습니다.');
    return out;
  }

  const api = { candles, bands, breaks, state, width, explain };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.FuturesChartMath = api;
})(typeof window === 'undefined' ? globalThis : window);
