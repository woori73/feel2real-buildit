/**
 * 사례로 예측하는 공용 셈(원장 지시 2026-12-28). 감면율 예측이 첫 쓰임이고, 학생 앱 진단·예측은 사례 자료만 바꿔 쓴다. AI를 부르지 않는다.
 * 사례 = { x: 기준 숫자(소득, 지난 점수 등), y: 실제 결과, w: 믿는 정도 }.
 * 공개 모델에서 가져온 생각(코드는 옮기지 않음): 비슷한 사례를 찾아 보여 주기(cbrkit), 한쪽으로만 움직이기(scikit-learn 단조 회귀), 하나씩 빼고 맞혀 정확도 재기(MAPIE).
 */
(function (root) {
  'use strict';
  /** 가까운 사례일수록 크게 반영한 평균. near = 가깝다고 보는 거리, stretch = x가 클수록 넓히는 정도. */
  function average(cases, x, { near, stretch = 0 }) {
    let sum = 0, all = 0;
    for (const c of cases) {
      const w = (c.w || 1) * Math.exp(-(((c.x - x) / (near + Math.abs(x) * stretch)) ** 2) / 2) + 1e-9;
      sum += w * c.y; all += w;
    }
    return sum / all;
  }

  /** 예측값. falling이면 x가 커질 때 결과가 오르지 않게, 아니면 내리지 않게 한다. from = x의 가장 작은 값, step = 훑는 간격. */
  function predict(cases, x, options) {
    const { from = 0, step, falling = false } = options;
    const pick = falling ? Math.min : Math.max;
    let best = average(cases, x, options);
    for (let at = from; at < x; at += step) best = pick(best, average(cases, at, options));
    return best;
  }

  /** 예측값을 품는 폭. unit 단위로 맞추고 min~max를 벗어나지 않는다. */
  function band(value, { width = 10, min = 0, max = 100, unit = 5 } = {}) {
    const low = Math.min(max - width, Math.max(min, Math.round((value - width / 2) / unit) * unit));
    return [low, low + width];
  }

  /** x가 가장 가까운 사례. */
  const similar = (cases, x, count) => [...cases].sort((a, b) => Math.abs(a.x - x) - Math.abs(b.x - x) || (b.w || 1) - (a.w || 1)).slice(0, count);

  /** 하나씩 빼고 맞혀 본 정확도. */
  function check(cases, options, range) {
    const hits = cases.filter((c) => {
      const [low, high] = band(predict(cases.filter((o) => o !== c), c.x, options), range);
      return c.y >= low && c.y <= high;
    });
    return { count: cases.length, hit: hits.length };
  }

  const api = { predict, band, similar, check };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.F2RCasePredict = api;
})(typeof window === 'undefined' ? globalThis : window);
