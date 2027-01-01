const assert = require('node:assert/strict');
const test = require('node:test');
const M = require('../../main/resources/static/js/futures_chart_math.js');

const flat = (n, at = 0) => Array.from({ length: n }, (_, i) => { const c = 100 + ((i + at) % 2) * 0.1; return [i, c, c, c, c]; });

test('개장 시각부터 묶고 날이 바뀌면 새 봉을 시작한다', () => {
  // given 첫날 7분, 둘째 날 6분
  const days = [{ bars: [[0, 1, 2, 0.5, 1.5], [1, 1.5, 3, 1, 2], ...[2, 3, 4, 5, 6].map(m => [m, 2, 2, 2, 2])] }, { bars: [0, 1, 2, 3, 4, 5].map(m => [m, 5, 5, 5, 5]) }];
  // when
  const c = M.candles(days, 5, false);
  // then
  assert.deepEqual(c.map(x => [x.day, x.from]), [[0, 0], [0, 5], [1, 0], [1, 5]]);
  assert.deepEqual([c[0].open, c[0].high, c[0].low, c[0].close], [1, 3, 0.5, 2]);
  assert.deepEqual(c.map(x => x.done), [true, true, true, false]);
  assert.equal(M.candles(days, 5, true)[3].done, true);
});

test('스무 봉이 차야 밴드가 생기고 평균에서 표준편차 두 배 떨어진다', () => {
  // given / when
  const c = M.bands(M.candles([{ bars: flat(20) }], 1, true));
  // then
  assert.equal(c[18].mid, undefined);
  assert.ok(Math.abs(c[19].mid - 100.05) < 1e-9);
  assert.ok(Math.abs(c[19].up - 100.15) < 1e-9);
  assert.ok(Math.abs(c[19].down - 99.95) < 1e-9);
});

test('끝난 봉이 처음 밖으로 나간 자리만 표시하고 만들어지는 봉은 표시하지 않는다', () => {
  // given 마지막 두 봉이 크게 오른다
  const bars = [...flat(30), [30, 100, 103, 100, 103], [31, 103, 106, 103, 106]];
  // when
  const list = M.bands(M.candles([{ bars }], 1, true)), growing = M.bands(M.candles([{ bars: bars.slice(0, 31) }], 2, false));
  // then
  assert.deepEqual(M.breaks(list), [{ at: 30, side: 1 }]);
  assert.equal(M.breaks(growing).length, 0);
  assert.equal(M.state(list).text, '윗선 밖');
});

test('설명은 상태만 말하고 사고팔라고 하지 않는다', () => {
  // given
  const days = [{ bars: [...flat(300), [300, 100, 104, 100, 104]] }], all = {};
  for (const s of [1, 3, 5]) all[s] = M.bands(M.candles(days, s, false));
  // when
  const text = M.explain(all, 100).join(' ');
  // then
  assert.match(text, /모든 봉이 가운데선 위/);
  assert.match(text, /5분봉이 윗선 위로 나가/);
  assert.match(text, /아직 끝나지 않아/);
  assert.match(text, /시가보다 위/);
  assert.doesNotMatch(text, /사세요|파세요|매수|매도/);
});

test('가격선이 늘어선 방향과 같은 시각 평소보다 몇 배 거래됐는지, RSI를 붙인다', () => {
  // given 나흘 동안 같은 시각 거래량 10, 마지막 날만 30이고 계속 오른다
  let p = 100;
  const days = [10, 10, 10, 30].map(v => ({ bars: Array.from({ length: 12 }, (_, i) => { p += 0.5; return [i, p, p, p, p, v]; }) }));
  // when
  const c = M.extras(M.bands(M.candles(days, 1, true))), last = c[c.length - 1];
  // then
  assert.equal(last.times, 3);
  assert.equal(M.lined(last), 1);
  assert.ok(last.rsi > 99);
  assert.equal(c[0].times, undefined);
  assert.equal(M.lined(c[3]), 0);
  assert.match(M.explain({ 5: c }, 90).join(' '), /평소의 3\.0배/);
});

/** 꼭대기 두 개(10번, 20번 봉)를 가진 끝난 봉들. */
function tops(high2, rsi2) {
  return Array.from({ length: 24 }, (_, i) => {
    const h = i <= 10 ? 90 + i : i <= 15 ? 110 - i : i <= 20 ? 95 + (i - 15) * (high2 - 95) / 5 : high2 - (i - 20);
    return { high: h, low: h - 1, close: h, done: true, rsi: i === 10 ? 70 : i === 20 ? rsi2 : 50 };
  });
}

test('가격은 앞 꼭대기만큼 올랐는데 RSI가 낮으면 3봉 뒤에 하락 다이버전스로 알린다', () => {
  // given 더 높은 두 번째 꼭대기와 더 낮은 RSI, 그리고 위아래를 뒤집은 것
  const list = tops(101, 60), flipped = list.map(c => ({ high: 200 - c.low, low: 200 - c.high, close: 200 - c.close, done: true, rsi: 100 - c.rsi }));
  // when
  const down = M.divergences(list), up = M.divergences(flipped), early = M.divergences(list.slice(0, 23));
  // then
  assert.deepEqual(down, [{ a: 10, b: 20, at: 23, side: -1 }]);
  assert.deepEqual(up, [{ a: 10, b: 20, at: 23, side: 1 }]);
  assert.equal(early.length, 0);
});

test('RSI도 함께 높아졌거나 가격이 앞 꼭대기에 못 미치면 다이버전스가 아니다', () => {
  // given // when // then
  assert.equal(M.divergences(tops(101, 72)).length, 0);
  assert.equal(M.divergences(tops(98, 60)).length, 0);
});

test('설명은 방금 나온 10분봉 다이버전스를 알린다', () => {
  // given
  const five = M.bands(M.candles([{ bars: flat(30) }], 1, true));
  // when
  const text = M.explain({ 5: five, 10: tops(101, 60) }, 0).join(' ');
  // then
  assert.match(text, /10분봉에 하락 다이버전스/);
});

test('가격선 셋과 윗선이 함께 올라가기 시작한 봉만 표시하고, 뒤집으면 아래로 표시한다', () => {
  // given 오래 잔잔하다가 이어서 오른다
  const bars = flat(60), up = Array.from({ length: 15 }, (_, i) => { const c = 100.2 + i * 0.3; return [60 + i, c, c, c, c]; });
  const turn = b => b.map(([m, o, h, l, c]) => [m, 200 - o, 200 - l, 200 - h, 200 - c]);
  const make = b => M.extras(M.bands(M.candles([{ bars: b }], 1, true)));
  // when
  const rising = M.rides(make([...bars, ...up]), 0.6).filter(x => x.at >= 60), falling = M.rides(make(turn([...bars, ...up])), 0.6).filter(x => x.at >= 60);
  // then
  assert.deepEqual(rising.map(x => x.side), [1]);
  assert.deepEqual(falling.map(x => x.side), [-1]);
  assert.ok(rising[0].at < 66);
});

test('설명은 함께 움직이는 상태를 말하고, 앞선 봉이 모자라면 표시하지 않는다', () => {
  // given
  const bars = [...flat(60), ...Array.from({ length: 10 }, (_, i) => { const c = 100.2 + i * 0.3; return [60 + i, c, c, c, c]; })];
  const list = M.extras(M.bands(M.candles([{ bars }], 1, true)));
  // when
  const text = M.explain({ 5: list }, 0, 0.6).join(' ');
  // then
  assert.match(text, /윗선과 함께 올라가고/);
  assert.equal(M.riding(list, 1, 0.6), 0);
  assert.equal(M.rides(list).length, 0);
});

test('차트 위를 세로로 밀면 화면이 내려가도록 차트가 세로 밀기를 가로채지 않는다', () => {
  // given 휴대폰에서는 차트가 화면보다 길다
  const source = require('node:fs').readFileSync(require.resolve('../../main/resources/static/js/futures_chart.js'), 'utf8');
  // when
  const options = source.slice(source.indexOf('L.createChart('), source.indexOf('const line ='));
  // then
  assert.match(options, /handleScroll: \{ vertTouchDrag: false \}/);
});
