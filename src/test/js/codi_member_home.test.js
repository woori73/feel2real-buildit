const assert = require('node:assert/strict');
const test = require('node:test');
const { browserKind, fundAnswer, fundQuestion, CALL_TEXTS, smsUrl, STORES, storeUrl, sendFeedback, viewOf, fundClosed, toJipijigi, debtText, debtPayload, taxShown } = require('../../main/resources/static/js/codi_member_home.js');
const student = require('../../main/resources/static/js/student_codi.js');

test('given 재원생 앱 비서 목록 when 회원 앱과 견주면 then 설치 링크가 모두 같다', () => {
  // given
  const links = (list, url) => list.flatMap((s) => [url(s, true), url(s, false)]).sort();
  // when / then
  assert.deepEqual(links(STORES, storeUrl), links(student.ASSISTANTS, student.installUrl));
});

test('given 의견 when 보내면 then 됐을 때만 ok이고 실패하면 까닭을 알려 준다', async () => {
  // given
  let sent;
  const good = async (url, options) => { sent = { url, body: JSON.parse(options.body) }; return { ok: true, status: 200 }; };
  // when
  const ok = await sendFeedback('글씨가 작아요', 'r1', good);
  const out = await sendFeedback('글', 'r1', async () => ({ ok: false, status: 401 }));
  const broken = await sendFeedback('글', 'r1', async () => { throw new Error(); });
  // then
  assert.equal(ok.ok, true);
  assert.deepEqual(sent, { url: '/api/dashboard/codi-agent/member-feedback', body: { text: '글씨가 작아요', requestId: 'r1' } });
  assert.match(out.note, /로그인/);
  assert.equal(broken.ok, false);
});

test('given 주소의 #이름 when 칸을 고르면 then 아는 이름만 열고 나머지는 첫 화면', () => {
  // given / when / then
  assert.deepEqual(['#talk', '#debt', '', '#codiMemberConnect'].map(viewOf), ['talk', 'debt', 'home', 'home']);
});

test('given 회원 질문 when 보내면 then 서버가 지피지기를 찾게 하는 표시가 붙는다', () => {
  // given / when / then
  assert.equal(toJipijigi('  가게를 접고 싶어요 '), '지피지기: 가게를 접고 싶어요');
});

test('given 사진에서 읽은 채무 when 글로 바꾸면 then 한 줄에 하나씩, 흐린 것은 확인 필요', () => {
  // given
  const debts = [{ creditor: '가은행', debtType: '신용대출', balance: '2,000만원', overdueInfo: '3개월 연체', confidence: 'high' },
    { creditor: '나카드', confidence: 'low' }, {}];
  // when / then
  assert.equal(debtText(debts), '- 가은행 · 신용대출 · 잔액 2,000만원 · 3개월 연체\n- 나카드 (확인 필요)');
  assert.equal(debtText(undefined), '');
});

test('given 전에 저장한 확인 칸 when 단계와 메모만 고쳐 저장하면 then 확인 칸은 그대로', () => {
  // given
  const saved = { credit4uChecked: true, creditorConfirmed: false, stage: '기타', debtSummary: '옛 글' };
  // when / then
  assert.deepEqual(debtPayload(saved, '신청 완료', '새 글'), { credit4uChecked: true, creditorConfirmed: false, stage: '신청 완료', debtSummary: '새 글' });
});

test('given 추심 멘트 when 문자 주소를 만들면 then 바꾼 글이 들어가고 비우면 기본 멘트', () => {
  // given / when / then
  assert.equal(smsUrl('문자로 보내 주세요', false), 'sms:?body=' + encodeURIComponent('문자로 보내 주세요'));
  assert.equal(smsUrl('', false, 'after'), 'sms:?body=' + encodeURIComponent(CALL_TEXTS.after));
  assert.equal(smsUrl(' ', true), 'sms:&body=' + encodeURIComponent(CALL_TEXTS.before));
});

test('given 상황별 기본 멘트 when 읽으면 then 날짜·금액을 약속하지 않고 문자 연락을 부탁한다', () => {
  // given / when / then
  for (const text of Object.values(CALL_TEXTS)) {
    assert.doesNotMatch(text, /\d|오늘|내일|까지 (갚|입금)/);
    assert.match(text, /문자로/);
    assert.ok(text.length <= 300);
  }
});

test('given 1월 10일까지 평일 9~18시 when 새출발기금을 누르면 then 닫힌 때만 다시 여는 때를 알려 준다', () => {
  // given
  const at = (kst) => fundClosed(new Date(kst + '+09:00'));
  // when / then
  assert.equal(at('2026-12-28T09:00:00'), '');
  assert.equal(at('2026-12-28T17:59:00'), '');
  assert.match(at('2026-12-27T06:40:00'), /12월 28일\(월\) 오전 9시/);
  assert.match(at('2026-12-28T08:59:00'), /12월 28일\(월\)/);
  assert.match(at('2026-12-31T18:00:00'), /1월 4일\(월\)/); // 1월 1일은 쉬는 날, 2·3일은 주말
  assert.match(at('2027-01-08T19:00:00'), /1월 11일\(월\)/);
  assert.equal(at('2027-01-11T03:00:00'), '');
});

test('given 많이 묻는 질문 when 누르면 then AI에게 묻지 않고 정해 둔 답이 펼쳐진다', () => {
  // given
  const page = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../main/resources/templates/codi_member_home.html'), 'utf8');
  const faq = page.slice(page.indexOf('<h2>많이 묻는 질문</h2>'), page.indexOf('지난 대화'));
  // when / then
  assert.equal((faq.match(/<details class="cmh-faq"/g) || []).length, 4);
  assert.doesNotMatch(faq, /cmh-ask|data-ask/);
  assert.equal((faq.match(/class="cmh-src"/g) || []).length, 4);
  assert.doesNotMatch(page, /class="cmh-ask/); // 금감원·새출발기금도 눌러서 바로 AI에게 보내지 않는다
});

test('given 앱 종류 when 함께 채울 수 있는지 보면 then 옛 앱과 앱이 아닌 곳을 가려낸다', () => {
  // given
  const app = (methods) => ({ isPluginAvailable: () => true, PluginHeaders: [{ name: 'CodiBrowser', methods: methods.map((name) => ({ name })) }] });
  // when / then
  assert.equal(browserKind(app(['open', 'guide'])), 'ready');
  assert.equal(browserKind(app(['open'])), 'old');
  assert.equal(browserKind(undefined), 'none');
});

test('given 새출발기금 두 질문 when 고르면 then 정해 둔 답이 나온다', () => {
  // given / when / then
  assert.equal(fundAnswer('90', '', new Date('2027-01-04T01:00:00Z')), '');
  assert.match(fundAnswer('90', 'yes', new Date('2027-01-04T01:00:00Z')), /해당할 수 있어요/);
  assert.match(fundAnswer('some', 'yes', new Date('2027-01-04T01:00:00Z')), /90일 이상/);
  assert.match(fundAnswer('', 'no', new Date('2027-01-04T01:00:00Z')), /6개월 이상 영업했어야/);
});

test('given 2026년 마지막 순간과 2027년 첫 순간(한국 시각) when 새출발기금을 물으면 then 그날 기준으로 묻고 답한다', () => {
  // given
  const before = new Date('2026-12-31T14:59:59Z'); const after = new Date('2026-12-31T15:00:00Z');
  // when / then
  assert.match(fundQuestion(before), /2025년 6월 사이에 사업을 했나요/);
  assert.doesNotMatch(fundQuestion(before), /6개월/);
  assert.match(fundQuestion(after), /2026년 6월.*6개월/);
  assert.match(fundAnswer('', 'no', before), /12월 31일까지는 .*2025년 6월/);
  assert.match(fundAnswer('', 'no', after), /6개월 이상 영업했어야/);
});

test('given 두 답이 모두 맞음 when 답하면 then 신청할 수 있다고 단정하지 않는다', () => {
  // given
  const days = [new Date('2026-12-28T08:00:00Z'), new Date('2027-01-04T01:00:00Z')];
  // when
  const said = days.map((d) => fundAnswer('90', 'yes', d));
  // then
  said.forEach((s) => { assert.doesNotMatch(s, /바로 신청/); assert.match(s, /심사해요/); assert.match(s, /1660-1378/); });
});

test('given 내 가게 유형 when 세금 날짜를 거르면 then 맞는 날짜만 남는다', () => {
  // given
  const all = ['general', 'simple', 'exempt', 'staff', 'all'];
  const shown = (type, staff) => all.filter((who) => taxShown(who, type, staff));
  // when / then
  assert.deepEqual(shown('', false), all);
  assert.deepEqual(shown('general', false), ['general', 'all']);
  assert.deepEqual(shown('exempt', true), ['exempt', 'staff', 'all']);
  assert.equal(viewOf('#support'), 'support');
  assert.equal(viewOf('#tax'), 'tax');
});
