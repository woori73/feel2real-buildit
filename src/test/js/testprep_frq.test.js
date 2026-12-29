const test = require('node:test');
const assert = require('node:assert');
const F = require('../../main/resources/static/js/testprep_frq.js');
const PNG = 'data:image/png;base64,AAAA', JPG = 'data:image/jpeg;base64,BBBB';

test('given 글·그래프·사진 when 저장했다가 읽으면 then 그래프와 사진이 제자리로 돌아온다', () => {
  // given
  const state = { text: '(a) See graph.', boards: [[['line', [[0, 0], [9, 9]], '']], []], graphs: [PNG], photos: [JPG] };
  // when
  const back = F.parse(F.stringify(state));
  // then
  assert.deepStrictEqual(back, state);
  assert.ok(F.stringify(state).startsWith('{"frq":')); // 서버 ApFrq.ANSWER_PREFIX와 같다
});

test('given 빈 답 when 저장하면 then 빈 글자라서 답하지 않은 문항으로 센다', () => {
  // given / when / then
  assert.strictEqual(F.stringify({ text: '  ', boards: [[]], graphs: [], photos: [] }), '');
  assert.strictEqual(F.parse(null).text, '');
  assert.strictEqual(F.parse('plain').text, 'plain');
  assert.strictEqual(F.parse('{"frq":1,').text, '');
});

test('given 이상한 그림 주소와 태그 when 해설에 그리면 then 그림은 버리고 글자는 안전하게 바꾼다', () => {
  // given
  const saved = JSON.stringify({ frq: 1, text: '<b>x</b>', images: ['javascript:alert(1)', PNG + '" onerror="x', PNG], boards: [[['line', [], '']]] });
  // when
  const html = F.viewHtml(saved);
  // then
  assert.ok(!html.includes('<b>') && !html.includes('javascript:') && !html.includes('onerror'));
  assert.strictEqual(html.split('<img').length, 2);
});

test('given 빈 판 when 축을 두 번 그리면 then 나란한 그래프 두 개의 축이 되고 더 늘지 않는다', () => {
  // given / when
  const one = F.axes([]), two = F.axes(one), three = F.axes(two);
  // then
  assert.strictEqual(one.length, 2);
  assert.strictEqual(two.length, 4);
  assert.strictEqual(three.length, 4);
});

test('given 항목별 채점 when 보여 주면 then 1점과 0점이 구별된다', () => {
  // given / when
  const html = F.pointsHtml([{ part: '(a)(i)', got: 1, why: '축 이름이 있습니다' }, { part: '(b)', got: 0, why: '<까닭>이 없습니다' }]);
  // then
  assert.match(html, /is-got"><b>\(a\)\(i\) 1점/);
  assert.match(html, /is-lost"><b>\(b\) 0점/);
  assert.ok(!html.includes('<까닭>'));
});

test('given 글로만 답하는 시험 when 답 칸을 그리면 then 그래프 판 없이 큰 글 칸과 사진 올리기가 있다', () => {
  // given / when
  const writing = F.html(true), graph = F.html();
  // then
  assert.ok(writing.includes('answer-frq-long') && writing.includes('data-frq-file'));
  assert.ok(!writing.includes('data-frq-add') && !writing.includes('data-frq-boards'));
  assert.ok(graph.includes('data-frq-add') && graph.includes('data-frq-boards'));
});
