const assert = require('node:assert/strict');
const test = require('node:test');
const { complaint, elsewhere, phoneParts, plan, fundPlan, receipt, helpText, run, FSS } = require('../../main/resources/static/js/codi_filing.js');

const BASE = 'https://www.fss.or.kr/fss/cvpl/ctrbsUnlawFncdl/';
const radio = (ref, field, choice, value = '') => ({ ref, role: 'radio', field, choice, value, name: '' });
const button = (ref, name) => ({ ref, role: 'button', name });
const page = (url, elements, text = '') => ({ url, text, elements, loading: false });
const agree = (extra = []) => page(BASE + 'forInsertAgre.do', [...['agreechkYn', 'sinfoSndYn', 'agreechkRgnoYn'].flatMap((f, i) => [radio('y' + i, f, 'Y'), radio('n' + i, f, 'N')]), button('go', '다음'), ...extra]);
const person = (more = {}) => page(BASE + 'forInsertStep1.do', [radio('a', 'receiveYn', 'Y'), radio('b', 'receiveYn', 'N'), radio('c', 'rsltReceiveYn', 'N'),
  { ref: 'name', role: 'textbox', field: 'inquiManNm', value: '' }, button('id', '본인인증받기'), { ref: 'p1', role: 'combobox', field: 'pHp1', value: '선택', name: '휴대폰번호 앞 자리' },
  { ref: 'mid', role: 'textbox', field: 'emailId', value: '' }, { ref: 'mcd', role: 'textbox', field: 'emailCd', value: '' },
  { ref: 'ml', role: 'combobox', field: 'sr-email-more', value: '메일주소선택', options: '메일주소선택 | naver.com | 직접입력' },
  { ref: 'h1', role: 'combobox', field: 'ddd2', value: '선택' }, { ref: 'h2', role: 'textbox', field: 'mobile1', value: '' }, { ref: 'h3', role: 'textbox', field: 'mobile2', value: '' },
  { ref: 'zip', role: 'textbox', field: 'zip1', value: more.zip || '' }, { ref: 'find', role: 'link', name: '주소 찾기' }, { ref: 'pw', role: 'textbox', type: 'password', name: '비밀번호', value: '' }, button('go', '다음')]);

test('given 고른 사실 when 민원 글을 만들면 then 그 사실만 들어가고 위법이라고 단정하지 않는다', () => {
  // given / when
  const made = complaint({ company: '가나카드', stage: 'after', how: ['call', 'law'], when: '12월 20일부터 하루 3번' });
  const least = complaint({ company: '' });
  // then
  assert.equal(made.title, '가나카드 채권추심 중단 요청');
  assert.match(made.body, /심사를 기다리고 있습니다[^]*1\. 추심한 곳: 가나카드\n2\. 받은 연락: 12월 20일부터 하루 3번 · 전화, 법적 조치/);
  assert.doesNotMatch(made.body + least.body, /불법|위법|undefined/);
  assert.match(least.body, /신청하려고 준비/);
  for (const text of [made.body, least.body]) assert.match(text, /몸과 마음이 많이 지쳐[^]*가슴이 뛰고[^]*채무조정을 무사히 마치고 다시 일상에 전념/);
  assert.ok(complaint({ company: '가'.repeat(20) }).gist.length <= 200);
  assert.ok(complaint({ company: '아주긴이름'.repeat(20) }).title.length <= 40);
});

test('given 회사와 전화번호 when 보면 then 금감원 소관이 아닌 곳과 번호 세 칸을 가려낸다', () => {
  // given / when / then
  assert.ok(elsewhere('서울신용보증재단'));
  assert.ok(!elsewhere('가나카드'));
  assert.deepEqual(phoneParts('010-1234-5678'), ['010', '1234', '5678']);
  assert.equal(phoneParts('02-123-4567'), null);
});

test('given 앞쪽 화면 when 할 일을 정하면 then 안내대로 고르고 넘어간다', () => {
  // given
  const search = page('https://www.fss.or.kr/fss/minwon/search.jsp', [button('go', '민원신청 버튼'), button('no', '민원신청 취소 버튼')]);
  const select = page(BASE + 'forInsertSelect.do', [radio('y', 'minwonChk', 'Y'), radio('n', 'minwonChk', 'N'), button('go', '다음')]);
  // when / then
  assert.deepEqual(plan(search, {}).acts, [{ click: 'go' }]);
  assert.deepEqual(plan(select, {}).acts, [{ click: 'n' }, { click: 'go' }]);
});

test('given 개인정보 동의 화면 when 사용자가 누르기 전이면 then 동의를 대신 고르지 않는다', () => {
  // given / when / then
  assert.equal(plan(agree(), {}).acts, undefined);
  assert.match(plan(agree(), {}).action, /동의/);
  assert.deepEqual(plan(agree(), {}, true).acts, [{ click: 'y0' }, { click: 'y1' }, { click: 'y2' }, { click: 'go' }]);
  assert.deepEqual(plan(agree([{ ref: 'r', role: 'link', name: '재설정' }, { ref: 's', role: 'link', name: '민원신청' }]), {}).acts, [{ click: 's' }]);
});

test('given 개인정보 화면 when 채우면 then 적은 값만 본인 칸에 넣고 직접 할 일을 한 가지씩 알려 준다', () => {
  // given
  const mine = { name: '홍길동', phone: '01012345678', email: 'me@naver.com', reply: 'N', before: 'N' };
  // when
  const first = plan(person(), mine, false, false);
  // then
  assert.deepEqual(first.acts, [{ click: 'b' }, { click: 'c' }, { type: 'name', text: '홍길동' }, { type: 'h1', text: '010' }, { type: 'h2', text: '1234' }, { type: 'h3', text: '5678' },
    { type: 'mid', text: 'me' }, { type: 'ml', text: 'naver.com' }]);
  assert.equal(first.show, 'id');
  assert.equal(plan(person(), {}, false, true).show, 'find');
  assert.equal(plan(person({ zip: '06000' }), {}, false, true).show, 'pw');
  assert.deepEqual(plan(person(), {}).acts, []);
  assert.deepEqual(plan(person(), { email: 'me@my.kr' }).acts, [{ type: 'mid', text: 'me' }, { type: 'ml', text: '직접입력' }, { type: 'mcd', text: 'me@my.kr'.split('@')[1] }]);
  assert.deepEqual(plan(person({ zip: '1' }), mine, true, true).acts, [{ click: 'go' }]);
});

test('given 인증·주소 창과 뒤쪽 화면 when 할 일을 정하면 then 창에는 쓰지 않고 등록은 누르지 않는다', () => {
  // given
  const mine = { title: '제목글', gist: '요지글', body: '본문글' };
  const boxes = [{ ref: 't', role: 'textbox', name: '제목', value: '' }, { ref: 'b', role: 'textbox', name: '민원내용', value: '' }];
  // when
  const popup = plan(page('https://nice.checkplus.co.kr/', boxes), mine);
  const write = plan(page(BASE + 'forInsertStep2.do', [...boxes, button('send', '등록')]), mine);
  // then
  assert.equal(popup.acts, undefined);
  assert.deepEqual(write.acts, [{ type: 't', text: '제목글' }, { type: 'b', text: '본문글' }]);
  assert.match(write.say, /직접 누르세요/);
  assert.match(plan(page('https://t1.daumcdn.net/postcode', []), mine).say, /주소/);
});

test('given 접수 화면 when 읽으면 then 접수번호를 알려 준다', () => {
  // given / when / then
  assert.equal(receipt('민원이 접수되었습니다. 접수번호 : 202612270001'), '202612270001');
  assert.equal(receipt('민원이 정상적으로 접수되었습니다.'), '');
  assert.equal(receipt('민원 신청을 계속하시겠습니까?'), null);
});

test('given 새출발기금 화면 when 할 일을 정하면 then 누르지 않고 순서만 알려 준다', () => {
  // given / when / then
  assert.equal(fundPlan(page('https://www.newstartfund.or.kr/', []), {}).acts, undefined);
  assert.equal(fundPlan(page('https://www.newstartfund.or.kr/500.html', [], '서비스 중단 안내'), {}, true).end, true);
});

test('given 사이트 when 끝까지 가면 then 동의는 기다렸다가 고르고 접수를 숫자로 남기며, 닫으면 멈춘다', async () => {
  // given
  const at = [page('https://www.fss.or.kr/fss/minwon/search.jsp', [button('go', '민원신청 버튼')]), agree(), page(BASE + 'forInsertEnd.do', [], '접수번호: 202612270001')];
  const ears = {}; const steps = []; const bars = []; let now = 0; let ticks = 0;
  const browser = {
    addListener: async (name, fn) => { ears[name] = fn; return { remove() {} }; },
    open: async () => at[now], read: async () => at[now], type: async () => at[now], finish: async () => { bars.push('finish'); },
    click: async ({ ref }) => { if (ref === 'go') now++; return at[now]; }, guide: async ({ text, action }) => { bars.push(text + '|' + action); },
  };
  // when
  const end = await run(browser, {}, FSS, { step: (k) => steps.push(k), wait: async () => { ticks++; ears.guideNext(); } });
  const shut = await run({ ...browser, open: async () => agree() }, {}, FSS, { wait: async () => ears.closed() });
  // then
  assert.equal(end, 'done');
  assert.equal(ticks, 2);
  assert.deepEqual(steps, ['FSS_START', 'FSS_SUBMIT', 'FSS_DONE']);
  assert.ok(bars.some((b) => b.includes('접수번호 202612270001|마치기')));
  assert.equal(shut, 'closed');
});

test('given 막힌 화면 when 코디를 부르면 then 어느 단계인지 담고 적은 개인정보는 담지 않으며 나눠 보기로 바꾼다', async () => {
  // given
  const ears = {}; const bars = []; let sent = '';
  const stuck = { ...person(), notice: '본인인증 진행 바랍니다.' };
  const browser = { addListener: async (name, fn) => { ears[name] = fn; return { remove() {} }; }, open: async () => stuck, read: async () => stuck, click: async () => stuck, type: async () => stuck,
    guide: async (bar) => { bars.push(bar.text); } };
  // when
  const end = await run(browser, { name: '홍길동' }, FSS, { help: (text) => { sent = text; }, wait: async () => ears.guideHelp() });
  // then
  assert.equal(end, 'help');
  assert.match(sent, /「개인정보 입력과 본인인증」에서 막혔어요.*본인인증 진행 바랍니다/);
  assert.doesNotMatch(sent, /홍길동/);
  assert.match(sent, /확인된 방법: 「본인인증받기」를 눌러/);
  assert.equal(bars.at(-1), '');
  assert.match(helpText('금감원 민원', null), /금감원 민원/);
});
