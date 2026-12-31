const test = require('node:test');
const assert = require('node:assert');
const { fileTitle, drawScale } = require('../../main/resources/static/js/pdf_view.js');

test('given 한글 파일 이름 when 제목을 얻으면 then 확장자를 뺀 이름이다', () => {
  const header = "attachment; filename=\"=?UTF-8?Q?x?=\"; filename*=UTF-8''" + encodeURIComponent('고3 수학 수열 해설지.pdf');
  assert.equal(fileTitle(header), '고3 수학 수열 해설지');
});
test('given 이름이 없거나 깨짐 when 제목을 얻으면 then 기본 제목이다', () => {
  assert.equal(fileTitle(null), '자료 보기');
  assert.equal(fileTitle("attachment; filename*=UTF-8''%E0%A4%A"), '자료 보기');
});
test('given 휴대폰과 큰 화면 when 배율을 구하면 then 선명하되 그림 폭이 1800을 넘지 않는다', () => {
  assert.equal(Math.round(drawScale(595, 360, 3) * 595), 1728);
  assert.equal(Math.round(drawScale(595, 880, 2) * 595), 1800);
});
