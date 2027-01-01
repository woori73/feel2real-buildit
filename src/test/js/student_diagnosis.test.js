const test = require('node:test');
const assert = require('node:assert');
const X = require('../../main/resources/static/js/student_diagnosis.js');
const RULES = require('../../main/resources/static/js/student_diagnosis_rules.js');

const g = (k, m, e, s, c, h) => ({ k, m, e, s, c, h });
const ALL = { field: 'A', women: true, essay: true };
const rule = (u, name, field) => RULES.schools.filter(s => s.u === u).flatMap(s => s.list).find(t => t[1] === name && (!field || t[2] === field))[3];

test('규칙 파일: 모든 기준이 쓸 수 있는 모양이다', () => {
  // given
  const rows = RULES.schools.flatMap(s => s.list.map(t => [s.u, ...t]));
  // when·then
  assert.ok(new Set(RULES.schools.map(s => s.u)).size >= 30, '대학 30곳 이상');
  rows.forEach(([u, type, name, field, r, page]) => {
    const at = u + ' ' + name;
    assert.ok(['교과', '종합', '논술'].includes(type) && ['A', 'H', 'S'].includes(field), at);
    assert.match(r.from, /^[kmetsch]+$/, at);
    assert.ok(!(r.from.includes('t') && /[sc]/.test(r.from)), at + ': 탐구를 두 번 세지 않는다');
    assert.ok(r.n >= 1 && r.n <= r.from.length && !r.sum !== !r.each, at);
    [...(r.must || '') + (r.one || '')].forEach(a => assert.ok(r.from.includes(a), at));
    assert.ok(Number.isInteger(page) && page > 0, at + ': 원문 쪽');
    assert.ok(X.meets(r, g(1, 1, 1, 1, 1, 1)), at + ': 모두 1등급이면 맞춘다');
    assert.ok(!X.meets(r, g(9, 9, 9, 9, 9, 9)), at + ': 모두 9등급이면 못 맞춘다');
  });
});

test('합·각 등급·탐구 좋은 쪽·한국사', () => {
  // given 2개 영역 합 6, 3개 영역 각 3, 4개 영역 합 9 + 한국사 4
  const kookmin = rule('국민대', '논술전형'), sogang = rule('서강대', '지역균형'), korea = rule('고려대', '학업우수전형');
  // when·then
  assert.ok(X.meets(kookmin, g(9, 9, 3, 5, 3, 9)), '통합과학 3을 탐구로 쓴다');
  assert.ok(!X.meets(kookmin, g(9, 9, 4, 3, 3, 9)), '탐구는 한 과목만');
  assert.ok(X.meets(sogang, g(3, 3, 3, 9, 9, 4)));
  assert.ok(!X.meets(sogang, g(1, 1, 4, 9, 9, 4)));
  assert.ok(X.meets(korea, g(2, 3, 2, 2, 5, 4)));
  assert.ok(!X.meets(korea, g(2, 3, 2, 2, 5, 5)), '한국사 5등급');
});

test('꼭 넣을 과목과 영어를 빼는 연세대', () => {
  // given
  const liberal = rule('연세대', '추천형', 'H'), science = rule('연세대', '추천형', 'S'), essay = rule('연세대', '논술전형');
  // when·then
  assert.ok(X.meets(liberal, g(2, 5, 3, 2, 9, 4)));
  assert.ok(!X.meets(liberal, g(4, 5, 3, 2, 2, 4)), '사회와 과학만으로는 안 된다');
  assert.ok(!X.meets(liberal, g(2, 5, 4, 2, 9, 4)), '영어 4등급');
  assert.ok(!X.meets(science, g(1, 5, 1, 1, 1, 1)), '수학이 들어가야 한다');
  assert.ok(X.meets(essay, g(2, 2, 3, 2, 9, 4)));
  assert.ok(!X.meets(essay, g(1, 5, 3, 1, 1, 4)));
});

test('등급을 올려 봐 주는 대학: 중앙대 인문 과학, 경기대 영어, 가천대 논술', () => {
  // given
  const human = rule('중앙대', '최저 있는 학종(Up)', 'H'), nature = rule('중앙대', '최저 있는 학종(Up)', 'S');
  const kgu = rule('경기대', '교과성적우수자전형'), gachon = rule('가천대', '논술전형'), record = rule('가천대', '학생부우수자전형');
  // when·then
  assert.ok(X.meets(human, g(2, 3, 9, 9, 2, 4)) && !X.meets(nature, g(2, 3, 9, 9, 2, 4)));
  assert.ok(X.meets(kgu, g(6, 9, 2, 9, 9, 6)) && !X.meets(kgu, g(5, 9, 3, 9, 9, 6)));
  assert.ok(X.meets(gachon, g(4, 9, 3, 9, 9, 9)) && !X.meets(record, g(4, 9, 3, 9, 9, 9)));
  assert.ok(!X.meets(gachon, g(9, 9, 4, 3, 9, 9)), '국어·수학을 쓰지 않으면 그대로');
});

test('건국대는 한국사도 한 영역으로 센다', () => {
  assert.ok(X.meets(rule('건국대', 'KU논술'), g(3, 9, 4, 9, 9, 1)));
  assert.ok(!X.meets(rule('건국대', 'KU논술'), g(3, 9, 4, 9, 9, 2)));
});

test('계열·여대·논술을 고르면 목록이 줄고, 계열마다 기준이 다른 전형은 하나로 묶인다', () => {
  // given
  const all = X.tracks(RULES, ALL);
  // when
  const science = X.tracks(RULES, { ...ALL, field: 'S' }), men = X.tracks(RULES, { ...ALL, women: false }), noEssay = X.tracks(RULES, { ...ALL, essay: false });
  // then
  assert.strictEqual(all.filter(t => t.school === '명지대' && t.name === '학교장추천전형').length, 1);
  assert.strictEqual(all.length, new Set(all.map(t => t.key)).size);
  assert.ok(science.every(t => t.rules.every(r => r.field !== 'H')) && science.length === all.length);
  assert.ok(men.length < all.length && !men.some(t => /여대/.test(t.school)));
  assert.ok(noEssay.length < all.length && !noEssay.some(t => t.type === '논술'));
});

test('등급을 올려서 전형이 줄어드는 일은 없다', () => {
  // given
  const tracks = X.tracks(RULES, ALL);
  // when·then 1~7등급을 두 칸씩 모두
  const v = [1, 3, 5, 7];
  v.forEach(k => v.forEach(m => v.forEach(e => v.forEach(s => v.forEach(c => [2, 5].forEach(h => {
    X.gains(tracks, g(k, m, e, s, c, h)).forEach(x => assert.ok(x.n >= 0));
  }))))));
});

test('많이 느는 과목부터, 같으면 영어 먼저', () => {
  // given
  const tracks = X.tracks(RULES, ALL);
  // when
  const gains = X.gains(tracks, g(3, 4, 3, 3, 4, 3)), tip = X.advice(tracks, g(3, 4, 3, 3, 4, 3), 76);
  // then
  assert.ok(gains.every((x, i) => !i || gains[i - 1].n >= x.n));
  assert.strictEqual(tip.s, 'e');
  assert.match(tip.why, /영어는 80점만 넘으면 2등급이야\. 최근 평균 76점, 4점 남았어\./);
});

test('한 과목으로 늘지 않으면 두 과목을, 모두 맞추면 내신을 말한다', () => {
  // given 2개 영역 합 6만 있는 목록
  const one = [{ key: 'a', rules: [{ rule: { n: 2, sum: 6, from: 'kmet' } }] }];
  // when
  const both = X.advice(one, g(4, 4, 9, 9, 9, 9), null), far = X.advice(one, g(9, 8, 9, 9, 9, 9), null), done = X.advice(one, g(1, 1, 1, 1, 1, 1), null);
  // then
  assert.strictEqual(both.title, '국어와 수학을 같이 올리자');
  assert.strictEqual(far.s, 'm');
  assert.strictEqual(done.s, null);
});

test('내 거울: 영어 모의고사 등급만 쓰고, 가장 많이 틀린 유형으로 문제를 만든다', () => {
  // given
  const mirror = { goals: [{ subject: '영어', kind: 'NAESIN', recentGrade: null, recent: 95 }, { subject: '영어', kind: 'MOCK', recentGrade: 3, recent: 76 }],
    repeats: [{ subject: '영어', tag: '관계사', wrong: 2 }, { subject: '영어', tag: '순서', wrong: 5 }, { subject: '과학', tag: '힘', wrong: 3 }] };
  // when·then
  assert.deepStrictEqual(X.english(mirror), { grade: 3, recent: 76 });
  assert.strictEqual(X.english({ goals: [mirror.goals[0]] }), null);
  assert.deepStrictEqual(X.practice(mirror, 'e'), { subject: '영어', tag: '순서' });
  assert.deepStrictEqual(X.practice(mirror, 'c'), { subject: '과학', tag: '힘' });
  assert.deepStrictEqual(X.practice(null, 'e'), { subject: '영어', tag: '빈칸 추론' });
});

test('저장한 값이 이상하면 처음부터, 기준은 사람이 읽는 말로', () => {
  // given
  const good = JSON.stringify({ g: g(3, 4, 3, 3, 4, 3), field: 'S', women: false, essay: true });
  // when·then
  assert.deepStrictEqual(X.saved(good), { g: g(3, 4, 3, 3, 4, 3), est: [], n: null, field: 'S', women: false, essay: true });
  ['', 'x', '{}', JSON.stringify({ g: g(0, 4, 3, 3, 4, 3) })].forEach(v => assert.strictEqual(X.saved(v), null));
  assert.strictEqual(X.ruleText(rule('고려대', '학업우수전형')), '4개 영역 합 9 · 한국사 4');
  assert.strictEqual(X.ruleText(rule('연세대', '추천형', 'S')), '수학 포함 2개 영역 합 5(영어 빼고) · 영어 3 · 한국사 4');
  assert.match(X.yearText('고1'), /2028학년도 기준으로 미리/);
  assert.strictEqual(X.yearText('고2'), '');
});

const avg = (k, m, e, s, c) => ({ k, m, e, s, c });

test('내신 점수표: 실제 교과전형과 짝이 맞고, 등급이 나쁠수록 점수가 오르지 않는다', () => {
  // given
  const keys = X.tracks(RULES, ALL).filter(t => t.type === '교과').map(t => t.school + '|' + t.name);
  // when·then
  assert.strictEqual(Object.keys(RULES.naesin).length, 19);
  Object.entries(RULES.naesin).forEach(([key, r]) => {
    assert.ok(keys.includes(key), key);
    assert.ok(Number.isInteger(r.p), key + ': 원문 쪽');
    ['H', 'S'].forEach(f => assert.ok(typeof r.use[f] === 'string' || Object.values(r.use[f]).reduce((a, b) => a + b) === 100, key));
    assert.strictEqual(X.naesinPoint(r, 1), 100, key);
    for (let v = 1; v < 5; v += 0.1) assert.ok(X.naesinPoint(r, v) >= X.naesinPoint(r, v + 0.1) - 1e-9, key + ' ' + v);
  });
});

test('내신 점수: 등급 사이는 잇고, 계열마다 쓰는 과목과 비율이 다르다', () => {
  // given 국민대(인문은 사회, 자연은 과학), 인천대(교과별 비율), 한양대(점수표 없음)
  const find = u => X.tracks(RULES, ALL).find(t => t.school === u && t.type === '교과'), n = avg(2, 3, 2, 1, 4);
  // when·then
  assert.strictEqual(X.naesinPoint(RULES.naesin['국민대|교과우수자(학교장추천)'], 2.5), 93.5);
  assert.strictEqual(X.naesinScore(RULES, find('국민대'), n, 'H'), (97 + 90 + 97 + 100) / 4);
  assert.strictEqual(X.naesinScore(RULES, find('국민대'), n, 'S'), (97 + 90 + 97 + 70) / 4);
  assert.strictEqual(X.naesinScore(RULES, find('국민대'), n, 'A'), 96, '계열을 정하지 않으면 높은 쪽');
  assert.ok(Math.abs(X.naesinScore(RULES, find('인천대'), n, 'H') - (338 * 30 + 317 * 20 + 338 * 30 + 350 * 20) / 350) < 1e-9);
  assert.strictEqual(X.naesinScore(RULES, find('한양대'), n, 'H'), null);
  assert.strictEqual(X.naesinScore(RULES, find('국민대'), null, 'H'), null);
});

test('내신 순서: 높은 점수부터, 점수표 없는 곳은 이름만, 종합·논술은 넣지 않는다', () => {
  // given
  const tracks = X.tracks(RULES, ALL);
  // when
  const { rows, unknown } = X.byNaesin(RULES, tracks, avg(3, 3, 3, 3, 3), 'A');
  // then
  assert.strictEqual(rows.length + unknown.length, tracks.filter(t => t.type === '교과').length);
  assert.ok(rows.every((v, i) => !i || rows[i - 1].score >= v.score) && rows.every(v => v.track.type === '교과'));
  assert.ok(unknown.includes('한양대') && !unknown.includes('국민대'));
});

test('내신 넣기: 모두 비우면 없음, 하나라도 빠지거나 1~5가 아니면 다시', () => {
  // given·when·then
  assert.strictEqual(X.naesin({}), null);
  assert.deepStrictEqual(X.naesin({ k: '2.3', m: ' 3 ', e: '1,5', s: 2, c: '5' }), avg(2.3, 3, 1.5, 2, 5));
  [{ k: '2' }, { k: '0', m: '1', e: '1', s: '1', c: '1' }, { k: '5.1', m: '1', e: '1', s: '1', c: '1' }, { k: '가', m: '1', e: '1', s: '1', c: '1' }]
    .forEach(v => assert.strictEqual(X.naesin(v), false));
  // 예전에 내신 없이 저장한 값과 내신이 이상한 값도 그대로 열린다
  assert.strictEqual(X.saved(JSON.stringify({ g: g(3, 4, 3, 3, 4, 3), n: { k: 9 } })).n, null);
  assert.deepStrictEqual(X.saved(JSON.stringify({ g: g(3, 4, 3, 3, 4, 3), n: avg(2, 2, 2, 2, 2) })).n, avg(2, 2, 2, 2, 2));
});

test('확인 시험 등급은 전형 수를 폭으로 세고 한 문항 더 맞히면 폭 전체가 움직인다', () => {
  // given 세 문항 시험: 맞은 수 1이면 3등급(2~4), 2이면 2등급(1~3)
  const table = [{ grade: 5, low: 4, high: 6 }, { grade: 3, low: 2, high: 4 }, { grade: 2, low: 1, high: 3 }];
  const est = X.estimates({ grades: { 수학: { right: 1, table }, 한국사: { right: 1, table } } });
  const g = { k: 3, m: 3, e: 3, s: 3, c: 3, h: 3 };
  const tracks = [1, 2, 3, 4].map(each => ({ rules: [{ rule: { n: 1, from: 'm', each } }] }));
  // when
  const now = X.span(tracks, g, ['m'], est), more = X.span(tracks, g, ['m'], est, 'm');
  // then
  assert.deepEqual(Object.keys(est), ['m']);
  assert.deepEqual(now, [1, 3]);
  assert.deepEqual(more, [2, 4]);
  assert.equal(X.spanText(now), '1~3개');
  assert.equal(X.spanText([2, 2]), '2개');
  assert.equal(X.edge(g, ['m'], { m: { right: 2, table } }, 'low', 'm').m, 1); // 다 맞혔으면 더 오르지 않는다
});
test('채점 기록이 있으면 먼저 할 유형을 권하고 옛 저장값도 읽는다', () => {
  // given
  const sheets = { skills: [{ subject: '수학', tag: '나머지정리', first: '항등식' }] };
  // when·then
  assert.deepEqual(X.practice(null, 'm', sheets), { subject: '수학', tag: '항등식' });
  assert.equal(X.practice(null, 'k', sheets).tag, X.START.k);
  assert.deepEqual(X.saved(JSON.stringify({ g: { k: 3, m: 3, e: 3, s: 3, c: 3, h: 3 } })).est, []);
});

test('정시 자료: 공식 발표가 있는 곳만 점수를 갖고, 가나다순이다', () => {
  // given
  const { ready, waiting } = RULES.jeongsi, names = ready.map(r => r[0]);
  // when·then
  assert.equal(new Set(names.concat(waiting)).size, names.length + waiting.length);
  assert.deepEqual(names, names.slice().sort());
  ready.forEach(([name, value, basis, source]) => assert.ok(value > 50 && value < 100 && basis && source, name));
});

test('내 위치: 국어·수학·탐구만 쓰고 확인 시험이면 폭을 넓힌다', () => {
  // given
  const est = { m: { right: 0, table: [{ grade: 2, low: 1, high: 3 }] } };
  // when·then
  assert.deepEqual(X.place(g(2, 2, 9, 2, 2, 9), [], {}), [89, 96], '영어·한국사는 상관없다');
  assert.deepEqual(X.place(g(2, 2, 1, 1, 3, 1), [], {}), [88, 96], '탐구는 두 과목 평균');
  assert.deepEqual(X.place(g(2, 2, 2, 2, 2, 4), ['m'], est), [85, 97]);
});

test('정시 견주기: 세 무리로 나누고 여대를 뺄 수 있다', () => {
  // given
  const rules = { jeongsi: { ready: [['가대', 80, '', ''], ['나대', 89, '', ''], ['다여대', 90, '', ''], ['라대', 97, '', '']], waiting: ['마여대', '바대'] } };
  // when
  const all = X.jeongsi(rules, [89, 96], true), men = X.jeongsi(rules, [89, 96], false);
  // then
  assert.deepEqual([all.under, all.same, all.over].map(v => v.map(r => r[0])), [['가대'], ['나대', '다여대'], ['라대']]);
  assert.deepEqual([men.same.length, men.waiting], [1, ['바대']]);
});
