const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');

const source = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/wiki.js'), 'utf8');

/** wiki.js 안의 목록 함수 하나를 꺼내 가짜 화면·서버 답으로 돌린다. */
async function run(name, boxId, rows, subject) {
  const body = source.match(new RegExp('  async function ' + name + '\\(\\) \\{[\\s\\S]*?\\n  \\}\\n'))[0];
  const box = { innerHTML: '' };
  const make = new Function('document', 'window', 'fetch', 'grade', 'originalSubject', 'hubOriginalsById',
    'escapeHtml', 'escapeAttr', 'fileMeta', 'LEARNING_TYPE_LABEL', body + 'return ' + name + ';');
  await make({ getElementById: id => (id === boxId ? box : null) }, {}, async () => ({ ok: true, json: async () => rows }),
    1, subject, {}, String, String, () => 'PDF', {})();
  return box.innerHTML;
}

test('given 과목 칸이 없는 학습 자료 when 어느 과목을 골라 두었어도 then 학습 자료는 모두 보인다', async () => {
  // given
  const rows = [{ wikiLearningMaterialId: 1, title: '구문 정리', grade: 1 }];
  // when
  const html = await run('loadLearningMaterials', 'learningList', rows, 'ENGLISH');
  // then
  assert.match(html, /구문 정리/);
});

test('given 여러 과목 원본 when 전체와 수학을 고르면 then 전체는 다 보이고 수학은 수학만 보인다', async () => {
  // given
  const rows = [{ wikiExamOriginalId: 1, title: '영어 문제지', subject: 'ENGLISH' }, { wikiExamOriginalId: 2, title: '수학 문제지', subject: 'MATH' }];
  // when
  const all = await run('loadOriginals', 'originalList', rows, '');
  const math = await run('loadOriginals', 'originalList', rows, 'MATH');
  // then
  assert.ok(all.includes('영어 문제지') && all.includes('수학 문제지'));
  assert.ok(!math.includes('영어 문제지') && math.includes('수학 문제지'));
});
