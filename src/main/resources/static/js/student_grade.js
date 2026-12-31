/**
 * 학생 학년을 한국식 이름(초6·중2·고1)으로 보여 준다(원장 지시 2026-12-28). 서버 쪽 같은 규칙은 StudentGrade.java.
 * 브라우저는 window.StudentGrade, 테스트(Node)는 module.exports.
 */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.StudentGrade = api;
})(typeof self !== 'undefined' ? self : this, function () {
  const OPTIONS = ['초1', '초2', '초3', '초4', '초5', '초6', '중1', '중2', '중3', '고1', '고2', '고3']
    .map((name, i) => [i + 1, name]);

  /** 저장된 학년(1~12 또는 학교 안 학년 1~3)을 1~12로 맞춘다. 비었으면 0, 학교를 몰라 정할 수 없으면 적힌 그대로. */
  function value(school, grade) {
    const n = Number(grade);
    if (!(n > 0)) return 0;
    if (n > 3) return n;
    const name = String(school || '').trim();
    if (/고$|고등/.test(name)) return n + 9;
    if (/중$|중학/.test(name)) return n + 6;
    return n;
  }

  /** 중2·고1. 비었으면 '', 학교를 모르는 1~3은 「N학년」. */
  function label(school, grade) {
    const n = value(school, grade);
    if (!n) return '';
    if (n > 12 || (n <= 3 && !/초$|초등/.test(String(school || '').trim()))) return n + '학년';
    return OPTIONS[n - 1][1];
  }

  return { OPTIONS, value, label };
});
