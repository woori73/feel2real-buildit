const { test } = require('node:test');
const assert = require('node:assert/strict');
const { claudeUrl, CLAUDE_NEW } = require('../../main/resources/static/js/codi_quick.js');

test('given 한글·특수문자 시작 문구 when 클로드 주소 생성 then q로 인코딩되고 원문 복원', () => {
  // given
  const prompt = 'F2R 출결 기록을 도와줘. 학생 이름과 출석·결석·지각을 물어봐 줘 & 초안 → 승인';
  // when
  const url = claudeUrl(prompt);
  // then
  assert.ok(url.startsWith(CLAUDE_NEW + '?q='));
  assert.equal(decodeURIComponent(new URL(url).searchParams.get('q') === null ? '' : url.split('?q=')[1]), prompt);
  assert.equal(new URL(url).searchParams.get('q'), prompt);
});

test('given 빈 문구·공백·문자열 아님 when 클로드 주소 생성 then 새 대화 주소만', () => {
  // given / when / then
  assert.equal(claudeUrl(''), CLAUDE_NEW);
  assert.equal(claudeUrl('   '), CLAUDE_NEW);
  assert.equal(claudeUrl(null), CLAUDE_NEW);
});
