const test = require('node:test'), assert = require('node:assert/strict');
const page = require('../../main/resources/static/js/academy_page.js');
const T = 'a'.repeat(32), spec = { look: 'NOTE', color: 'NAVY', title: '틀린 문제는\n다시 읽습니다', mark: '다시', lead: '소개', heroPhoto: T, order: ['steps', 'programs', 'faq'], programs: [{ who: '중등부', name: '수학', text: '설명' }],
  steps: [{ name: '풀기', text: '혼자', photo: '' }], faq: [{ q: '언제?', a: '월수금' }], gallery: [T], phone: '02-000-0000', legal: '신고 제1호' };
const academy = { name: '견본 학원', pageSettings: { builderDraft: { pageJson: JSON.stringify(spec) } } };

test('저장된 홈페이지가 없거나 깨졌으면 예전 화면을 쓴다', () => {
  // given / when / then
  assert.equal(page.read({}), null);
  assert.equal(page.read({ pageSettings: { builderDraft: { pageJson: '{깨짐' } } }), null);
  assert.equal(page.read(academy).title, spec.title);
});
test('세 모양이 모두 제목, 상담 단추, 전화, 신고번호를 보인다', () => {
  for (const look of ['NOTE', 'POSTER', 'CALM']) {
    // given / when
    const html = page.html(academy, { ...spec, look });
    // then
    assert.ok(html.includes('pg-' + look.toLowerCase()));
    for (const part of ['견본 학원', 'pg-mark', 'requestConsult()', 'tel:02-000-0000', '신고 제1호', '/api/academies/page-photos/' + T]) assert.ok(html.includes(part), part);
  }
});
test('구획은 정한 차례로 나오고 내용이 없는 구획은 없다', () => {
  // given / when
  const html = page.html(academy, spec);
  // then
  const at = ['pg-steps', 'pg-programs', 'pg-gallery', 'pg-faq'].map(c => html.indexOf('class="' + c));
  assert.deepEqual([...at].sort((a, b) => a - b), at);
  assert.ok(!html.includes('pg-teacher') && !html.includes('pg-info'));
});
test('글에 든 태그와 이상한 사진 주소는 화면을 바꾸지 못한다', () => {
  // given
  const bad = { ...spec, title: '<script>x</script>', mark: '', lead: '"><img onerror=1>', heroPhoto: '../x" onerror="1', gallery: ['x'], phone: '"><b>' };
  // when
  const html = page.html(academy, bad);
  // then
  assert.ok(!html.includes('<script>') && !html.includes('<img') && !html.includes('onerror="1'));
});
