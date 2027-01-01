const assert = require('node:assert/strict');
const test = require('node:test');
const SC = require('../../main/resources/static/js/student_codi.js');

test('given 시험 날짜 when 시험까지 며칠? then AI 없이 D-n으로 바로 답한다', () => {
  // given / when / then
  assert.equal(SC.examDaysText('하늘', 12, '기말고사'), '하늘, 기말고사까지 12일 남았어(D-12).');
  assert.match(SC.examDaysText('하늘', 0, null), /오늘이 시험이야/);
  assert.equal(SC.examDaysText('하늘', null, null), null);
});

test('given 시험 제목·날짜 when 캘린더 파일을 만들면 then 하루 종일 일정 + 하루 전 알림', () => {
  // given
  const now = new Date('2026-12-10T01:02:03.000Z');
  // when
  const ics = SC.ics('기말;고사', '2027-01-09', now);
  // then
  assert.match(ics, /DTSTART;VALUE=DATE:20270109/);
  assert.match(ics, /DTEND;VALUE=DATE:20270110/);
  assert.match(ics, /DTSTAMP:20261210T010203Z/);
  assert.match(ics, /SUMMARY:기말 고사/);
  assert.match(ics, /TRIGGER:-P1D/);
  assert.equal(SC.ics('시험', '1월 9일', now), null);
});

test('given 긴 대화 when 보낼 기록을 고르면 then 최근 6턴만', () => {
  // given
  const h = Array.from({ length: 9 }, (_, i) => ({ q: 'q' + i, a: 'a' + i }));
  // when
  const out = SC.trimHistory(h);
  // then
  assert.equal(out.length, 6);
  assert.equal(out[0].q, 'q3');
});

test('given 오류 상태 when 안내를 고르면 then 짧은 안내(결제 안내 없음)', () => {
  // given / when / then
  assert.match(SC.failureText(429), /오늘은 여기까지/);
  assert.match(SC.failureText(0), /인터넷/);
  assert.equal(SC.failureText(500), '잠깐 문제가 생겼어.');
  for (const s of [0, 401, 429, 500, 503]) assert.doesNotMatch(SC.failureText(s), /결제|구매/);
});

test('given 휴대폰 안내 when 단계를 보면 then 5단계이고 각 단계 기능 이름이 정해져 있다', () => {
  // given / when / then
  assert.deepEqual(SC.PHONE_STEPS.map(s => s.id),
    ['PHONE_HOME', 'PHONE_NOTIFY', 'PHONE_ASSISTANT', 'PHONE_FOCUS', 'PHONE_CALENDAR']);
  assert.equal(SC.esc('<b>"x"</b>'), '&lt;b&gt;&quot;x&quot;&lt;/b&gt;');
});

test('given 학생 도구 링크 카드 when 버튼을 만들면 then 같은 사이트·https 주소만 링크가 된다', () => {
  // given
  const card = { type: 'STUDENT_LINKS', summary: '내 디지털 모의고사', links: [
    { label: '3회 · 시험 보기', url: '/naesintest/app' },
    { label: '해설', url: '/naesintest/app/review?attempt=41' },
    { label: '나쁜 링크', url: 'javascript:alert(1)' },
    { label: '다른 사이트', url: '//evil.example' },
    { label: 'http', url: 'http://example.com' }] };
  // when
  const out = SC.cardButtons(card, false);
  // then
  assert.deepEqual(out.map(b => b.url), ['/naesintest/app', '/naesintest/app/review?attempt=41']);
});

test('given 휴대폰 카드 when 버튼을 만들면 then 기본 기능은 직접 실행·일정 파일, 보내기·맡기기는 공유(누르는 것이 승인)', () => {
  // given
  const alarm = { type: 'PHONE_ACTION', phone: { app: 'ALARM', action: 'SET', when: '07:30' } };
  const calendar = { type: 'PHONE_ACTION', phone: { app: 'CALENDAR', action: 'ADD', target: '단어 시험', when: '2026-12-28T19:00', minutes: '30' } };
  const kakao = { type: 'PHONE_ACTION', phone: { app: 'KAKAOTALK', action: 'SEND', target: '나와의 채팅', message: '단어 외우기' } };
  const delegate = { type: 'PHONE_ACTION', phone: { app: 'ASSISTANTS', action: 'DELEGATE', message: '기말 범위 조사' } };
  const link = { type: 'PHONE_ACTION', phone: { app: 'LINK', action: 'OPEN', url: 'https://www.ebsi.co.kr' } };
  // when / then
  assert.equal(SC.cardButtons(alarm, true)[0].kind, 'intent');
  assert.equal(SC.cardButtons(alarm, false)[0].kind, 'none');
  assert.equal(SC.cardButtons(calendar, false)[0].kind, 'ics');
  assert.deepEqual(SC.cardButtons(kakao, false)[0], { kind: 'share', label: '공유로 보내기', text: '단어 외우기' });
  assert.equal(SC.cardButtons(delegate, false)[0].label, '비서 앱에 맡기기(공유)');
  assert.equal(SC.cardButtons(link, false)[0].url, 'https://www.ebsi.co.kr');
  assert.deepEqual(SC.cardButtons({ type: 'PHONE_ACTION', phone: { app: 'LINK', url: 'http://x.com' } }, false), []);
});

test('given 시각이 있는 일정 when 일정 파일을 만들면 then 시작·끝 시각이 들어간다', () => {
  // when
  const ics = SC.eventIcs('단어;시험', '2026-12-28T19:00', 30, new Date('2026-12-10T00:00:00Z'));
  // then
  assert.match(ics, /DTSTART:20261228T190000/);
  assert.match(ics, /DTEND:20261228T193000/);
  assert.match(ics, /SUMMARY:단어 시험/);
  assert.equal(SC.eventIcs('x', '내일', 30), null);
});

test('given 서버가 준 초대 경로 when 링크를 만들면 then /i/{10자}만 받고 문구에 개인정보가 없다', () => {
  // given / when / then
  assert.equal(SC.inviteLink('https://f2r.example', '/i/k7m2p9x4qa'), 'https://f2r.example/i/k7m2p9x4qa');
  assert.equal(SC.inviteLink('https://f2r.example', '/i/k7m2p9x4qa?name=하늘'), '');
  assert.equal(SC.inviteLink('https://f2r.example', '//evil.example/i/k7m2p9x4qa'), '');
  assert.equal(SC.inviteLink('https://f2r.example', null), '');
  assert.doesNotMatch(SC.INVITE_TEXT, /학원|학교|\d{3}/);
});

test('given 기기 기능 when 처음 안내 카드를 고르면 then 앱에서는 알람, 웹에서는 일정, 공유가 되면 초대까지', () => {
  // when
  const app = SC.guideCards({ intents: true, share: true });
  const web = SC.guideCards({ intents: false, share: false });
  // then
  assert.deepEqual(app.map(g => g.id), ['MOCK', 'COMPARE', 'ALARM', 'INVITE']);
  assert.match(app[2].text, /알람/);
  assert.deepEqual(web.map(g => g.id), ['MOCK', 'COMPARE', 'ALARM']);
  assert.match(web[2].text, /일정/);
  for (const g of app) assert.ok(g.label.length <= 20, g.label);
});

test('given 두 AI 답 when 답 비교 요청을 만들면 then 둘 다 있고 4000자 이내일 때만 비서 A·B로 보낸다', () => {
  // when
  const ok = SC.compareRequest(' 답 하나 ', '답 둘');
  const missing = SC.compareRequest('답 하나', '  ');
  const long = SC.compareRequest('x'.repeat(4001), '답 둘');
  // then
  assert.deepEqual(ok.body, { answers: [{ source: '비서 A', text: '답 하나', ok: true }, { source: '비서 B', text: '답 둘', ok: true }] });
  assert.match(missing.error, /모두/);
  assert.match(long.error, /4000자/);
});

test('given 등록된 AI 앱 when 보낼 곳을 고르면 then 앞의 두 곳이 첫째·둘째 답 칸이 된다', () => {
  // given
  const list = [{ source: '비서 1', label: '공부 AI', slot: 1 }, { source: '비서 2', slot: 2 }, { source: '비서 3', slot: 3 }, {}];
  // when
  const out = SC.assistantChoices(list);
  // then
  assert.deepEqual(out, [{ source: '비서 1', label: '공부 AI', box: 0 }, { source: '비서 2', label: '비서 2', box: 1 }]);
  assert.deepEqual(SC.assistantChoices(undefined), []);
});

test('given 공유로 돌아온 답 when 넣을 칸을 고르면 then 물어본 앱의 칸, 없으면 빈 칸, 다 차면 null', () => {
  // given
  const sentTo = { '비서 2': 1 };
  // when / then
  assert.equal(SC.answerSlot('비서 2', sentTo, ['', '']), 1);
  assert.equal(SC.answerSlot('비서 9', sentTo, ['', '']), 0);
  assert.equal(SC.answerSlot(null, sentTo, ['첫 답', '']), 1);
  assert.equal(SC.answerSlot('비서 2', sentTo, ['', '이미 있음']), 0);
  assert.equal(SC.answerSlot(null, {}, ['a', 'b']), null);
});

test('given 질문 when 전화번호·메일이 있으면 then AI 앱으로 보내기 전에 막는다', () => {
  // given / when / then
  assert.equal(SC.hasContact('010-1234-5678로 연락해'), true);
  assert.equal(SC.hasContact('메일 test@example.com'), true);
  assert.equal(SC.hasContact('광합성 설명해 줘 2026년'), false);
});

test('given 배정 시험(안 봄·푸는 중·기간 외·TOEIC 세트) when 내 시험 목록을 만들면 then 기존 학생 앱 시험 화면으로 여는 버튼이 나온다', () => {
  // given
  const me = { exams: [
    { examCode: 'TP-TOEIC-07', title: 'TOEIC Set 07', questionCount: 30, attempts: 0, kind: 'TOEIC', available: true },
    { examCode: 'TP-IBT-07', title: 'iBT Set 07', questionCount: 20, attempts: 0, kind: 'PRACTICE', inProgressAttemptId: 55, available: true },
    { examCode: 'TP-NAESIN-A', title: '모의고사 1회', questionCount: 25, attempts: 0, kind: 'NAESIN', assignmentId: 9, available: false },
    { examCode: 'TP-NAESIN-B', title: '모의고사 2회', questionCount: 25, attempts: 1, kind: 'NAESIN', assignmentId: 10, available: false }
  ], results: [] };
  // when
  const rows = SC.examRows(me);
  // then
  assert.equal(rows.length, 3);
  assert.deepEqual(rows[0].action, { kind: 'start', label: '시험 보기', examCode: 'TP-TOEIC-07', assignmentId: null, examKind: 'TOEIC' });
  assert.equal(rows[0].meta, 'TOEIC · 30문항');
  assert.equal(rows[1].action.url, '/naesintest/app/tp-run?attempt=55');
  assert.equal(rows[2].action.kind, 'none');
});

test('given 제출한 시험 when 기록 줄을 만들면 then 해설 화면 주소와 코디에게 물을 말이 나온다', () => {
  // given
  const me = { exams: [], results: [{ attemptId: 41, examTitle: 'SAT Set 02', kind: 'SAT', score: 600, maxScore: 800,
    correctCount: 20, totalCount: 27 }] };
  // when
  const rows = SC.resultRows(me);
  // then
  assert.equal(rows[0].reviewUrl, '/naesintest/app/tp-review?attempt=41');
  assert.equal(rows[0].meta, '600/800점 · 20/27 정답');
  assert.equal(rows[0].ask, 'SAT Set 02 틀린 문제 같이 보자');
});

test('given 예비고1 모의고사 회차(PREHIGH- 코드) when 내 시험 목록을 만들면 then 「예비고1 모의고사」로 표시된다', () => {
  // given
  const me = { exams: [
    { examCode: 'PREHIGH-P1-R01', title: '예비고1 1회', questionCount: 30, attempts: 0, kind: 'PREHIGH', available: true },
    { examCode: 'PREHIGH-P2-R01', title: '예비고1 2회', questionCount: 30, attempts: 0, available: true }
  ], results: [] };
  // when
  const rows = SC.examRows(me);
  // then
  assert.equal(rows[0].meta, '예비고1 모의고사 · 30문항');
  assert.equal(rows[1].meta, '예비고1 모의고사 · 30문항');
  assert.equal(SC.examLabel({ examCode: 'TP-X', kind: 'UNKNOWN' }), '시험');
});

test('given 해설 화면의 「이 문제 코디에게 묻기」 주소 when 질문을 만들면 then 응시·문항 번호를 담아 묻고 화면엔 짧게 보인다', () => {
  // given
  const search = '?attempt=41&q=07';
  // when
  const item = SC.itemAsk(search);
  // then
  assert.match(item.text, /응시 번호 41/);
  assert.match(item.text, /7번 문제/);
  assert.equal(item.shown, '7번 문제 같이 보자');
});

test('given q가 없거나 숫자가 아닌 주소 when 질문을 만들면 then 묻지 않는다', () => {
  // given / when / then
  assert.equal(SC.itemAsk(''), null);
  assert.equal(SC.itemAsk('?attempt=41'), null);
  assert.equal(SC.itemAsk('?attempt=41&q=7번'), null);
  assert.equal(SC.itemAsk('?attempt=abc&q=7'), null);
});

// 코디 답 그리기: 원장 코디와 같은 렌더러(codi_message_markup.js)를 가짜 DOM에 그려 본다.
function fakeNode(tag) {
  return {
    nodeType: 1, tag, childNodes: [], attrs: {}, className: '',
    append(...items) { this.childNodes.push(...items); },
    replaceChildren(...items) { this.childNodes = items; },
    setAttribute(k, v) { this.attrs[k] = String(v); },
    get textContent() { return this._text != null ? this._text : this.childNodes.map(c => c.nodeType === 3 ? c.nodeValue : c.textContent).join(''); },
    set textContent(v) { this._text = String(v); }
  };
}
function renderWithFakeDom(text) {
  globalThis.document = { createElement: fakeNode, createTextNode: t => ({ nodeType: 3, nodeValue: String(t) }) };
  require('../../main/resources/static/js/codi_message_markup.js');
  return SC.renderAnswer(fakeNode('li'), text);
}
function all(node, tag) {
  return (node.childNodes || []).flatMap(c => (c.tag === tag ? [c] : []).concat(all(c, tag)));
}
function texts(node) {
  return (node.childNodes || []).flatMap(c => c.nodeType === 3 ? [c.nodeValue] : texts(c));
}

test('given **굵게**가 있는 답 when 그리면 then strong 요소가 되고 별표는 보이지 않는다', () => {
  // given
  const answer = '험학생, **구하는 식 부분이 잘 안 보여.** 다시 찍어 줘.';
  // when
  const el = renderWithFakeDom(answer);
  // then
  const [strong] = all(el, 'strong');
  assert.equal(strong.textContent, '구하는 식 부분이 잘 안 보여.');
  assert.ok(texts(el).every(t => !t.includes('**')));
});

test('given ### 제목 줄 when 그리면 then h3 제목이 되고 # 기호는 보이지 않는다', () => {
  // given / when
  const el = renderWithFakeDom('### ① 힌트\n인수분해를 떠올려 봐.');
  // then
  const [h3] = all(el, 'h3');
  assert.equal(h3.textContent, '① 힌트');
  assert.ok(texts(el).every(t => !t.includes('#')));
});

test('given - 목록 when 그리면 then ul/li 목록이 된다', () => {
  // given / when
  const el = renderWithFakeDom('- 첫째: 식 세우기\n- 둘째: 인수분해');
  // then
  const items = all(el, 'li').filter(li => li !== el);
  assert.equal(all(el, 'ul').length, 1);
  assert.deepEqual(items.map(li => li.textContent), ['첫째: 식 세우기', '둘째: 인수분해']);
});

test('given 글 속 수식 \\( \\)·$…$ when 그리면 then 수식 칸(data-tex)에 원래 TeX가 남아 수식 렌더러가 그릴 수 있다', () => {
  // given / when
  const el = renderWithFakeDom('방정식 \\(x^2-5x+6=0\\)의 근은 $x=2$ 또는 \\(3\\)이야. 값은 $5와 $10.');
  // then
  const spans = all(el, 'span');
  assert.deepEqual(spans.map(s => s.attrs['data-tex']), ['x^2-5x+6=0', 'x=2', '3']);
  assert.ok(spans.every(s => s.className === 'sc-math'));
  assert.equal(all(el, 'p').length, 1, '글 속 수식은 문단을 나누지 않는다');
  const plain = texts(el).join('');
  assert.ok(!plain.includes('\\(') && !plain.includes('\\)'));
  assert.match(plain, /\$5와 \$10/, '돈 표기는 수식으로 보지 않는다');
});

test('given 따로 한 줄 수식 \\[ \\]·$$ $$ when 그리면 then 블록 수식 칸이 되고 *·_가 마크다운으로 바뀌지 않는다', () => {
  // given
  const answer = '인수분해하면\n\\[ x^2-5x+6=(x-2)(x-3)=0 \\]\n$$a_1*b_2*c$$\n끝.';
  // when
  const el = renderWithFakeDom(answer);
  // then
  const spans = all(el, 'span');
  assert.deepEqual(spans.map(s => [s.className, s.attrs['data-tex']]),
    [['sc-math is-display', 'x^2-5x+6=(x-2)(x-3)=0'], ['sc-math is-display', 'a_1*b_2*c']]);
  assert.equal(all(el, 'strong').length, 0);
  assert.ok(texts(el).every(t => !t.includes('\\[') && !t.includes('$$')));
});

test('given <script>가 섞인 답 when 그리면 then 요소가 되지 않고 글자로만 남는다', () => {
  // given
  const answer = '<script>alert(1)</script> **<img src=x onerror=alert(1)>** \\(<b>x</b>\\)';
  // when
  const el = renderWithFakeDom(answer);
  // then
  assert.equal(all(el, 'script').length, 0);
  assert.equal(all(el, 'img').length, 0);
  assert.equal(all(el, 'b').length, 0);
  assert.ok(texts(el).join('').includes('<script>alert(1)</script>'));
  assert.equal(all(el, 'span')[0].attrs['data-tex'], '<b>x</b>');
});

test('given TeX when 수식 렌더러 전 글로 바꾸면 then 자주 쓰는 기호는 읽을 수 있게, \\·{}는 지운다', () => {
  // given / when / then
  assert.equal(SC.texText('\\frac{1}{2} \\times 3 \\le \\sqrt{x}'), '(1)/(2) × 3 ≤ √(x)');
  assert.equal(SC.texText('5\\text{cm}'), '5cm');
  assert.deepEqual(SC.mathParts('a\uE0009\uE001b'), { text: 'a9b', math: [] }, '원래 글의 표시 글자는 지워서 수식으로 바뀌지 않는다');
});

test('given 연습 문제 when 답을 채점하면 then 객관식은 번호 표기가 달라도 같고 주관식은 빈칸·$를 무시한다', () => {
  // given
  const choice = { choices: ['a', 'b', 'c', 'd', 'e'], answer: '③' };
  const short = { choices: [], answer: '$x = 2$' };
  // when / then
  assert.equal(SC.practiceCorrect(choice, '3'), true);
  assert.equal(SC.practiceCorrect(choice, '2'), false);
  assert.equal(SC.practiceCorrect(short, 'x=2'), true);
  assert.equal(SC.practiceCorrect(short, ''), false);
  assert.equal(SC.choiceIndex('(5)'), 5);
  assert.equal(SC.choiceIndex('7'), null);
});

test('given 오답노트 when 틀린 문제를 넣으면 then 맨 앞에, 같은 문제는 하나만, 최대 개수까지', () => {
  // given
  const list = [{ question: 'q1' }, { question: 'q2' }];
  // when
  const out = SC.addWrongNote(list, { question: 'q2', mine: '1' }, 2);
  const capped = SC.addWrongNote(out, { question: 'q3' }, 2);
  // then
  assert.deepEqual(out.map(w => w.question), ['q2', 'q1']);
  assert.deepEqual(capped.map(w => w.question), ['q3', 'q2']);
});

test('given 입시 뉴스 글 when 한 줄로 보이면 then [시리즈 회차] 제목 (월 일)', () => {
  // given
  const item = { label: '바뀌는 입시 14-②', title: '수시 원서 6장', publishedOn: '2026-12-20' };
  // when / then
  assert.equal(SC.newsLine(item), '[바뀌는 입시 14-②] 수시 원서 6장 (12월 20일)');
  assert.equal(SC.newsLine({ title: '제목' }), '제목');
});

test('given 학년 when 입시상담 학년도를 고르면 then 고3은 2027, 나머지는 2028', () => {
  // given / when / then
  assert.equal(SC.admissionsYear(3), '2027');
  assert.equal(SC.admissionsYear(2), '2028');
  assert.equal(SC.admissionsYear(null), '2028');
});

test('given 원장이 끈 기능 when featureOn then 끈 것만 false, 정보가 없으면 켜짐', () => {
  // given
  const home = { features: { STUDY: false, ADMISSIONS: true } };
  // when / then
  assert.equal(SC.featureOn(home, 'STUDY'), false);
  assert.equal(SC.featureOn(home, 'ADMISSIONS'), true);
  assert.equal(SC.featureOn({}, 'STUDY'), true);
});

test('given 내가 보낸 자료 when materialLine then 머리표를 떼고 상태를 한국어로', () => {
  // given
  const item = { title: '[학생 자료] 고2 압구정고 · 영어 · 시험지 · 홍*동', state: 'PENDING' };
  // when / then
  assert.equal(SC.materialLine(item), '고2 압구정고 · 영어 · 시험지 · 홍*동 · 학원 확인 전');
});

test('given 탭 이름 when tabName then 아는 탭만, 모르면 홈', () => {
  // given / when / then
  assert.equal(SC.tabName('admissions'), 'admissions');
  assert.equal(SC.tabName('nope'), 'home');
  assert.equal(SC.tabName(null), 'home');
});

test('given 붙인 사진 수 when attachLabel then 한 장은 사진, 여러 장은 순번', () => {
  // given / when / then
  assert.equal(SC.attachLabel(1, 1), '사진');
  assert.equal(SC.attachLabel(2, 3), '사진 2/3');
});

test('given 내 스크립트 주소와 서버 페이지 when 버전을 비교하면 then 다를 때만 새 버전', () => {
  // given
  const mine = SC.assetVersion('/js/student_codi.js?v=20261220-cost');
  const page = '<script defer src="/js/student_codi.js?v=20261221-update"></script>';
  // when / then
  assert.equal(mine, '20261220-cost');
  assert.equal(SC.assetVersion(page), '20261221-update');
  assert.equal(SC.hasNewVersion(mine, SC.assetVersion(page)), true);
  assert.equal(SC.hasNewVersion(mine, mine), false);
  assert.equal(SC.hasNewVersion(mine, SC.assetVersion('<html>로그인</html>')), false);
});

test('given 비서 앱 목록 when 설치 주소를 만들면 then 8개 모두 휴대폰에 맞는 공식 스토어로 간다', () => {
  // given
  const apps = SC.ASSISTANTS;
  // when
  const android = apps.map(a => SC.installUrl(a, false));
  const ios = apps.map(a => SC.installUrl(a, true));
  // then
  assert.equal(new Set(apps.map(a => a.id)).size, 8);
  android.forEach(u => assert.match(u, /^https:\/\/play\.google\.com\/store\/apps\/details\?id=[a-z][\w.]+$/));
  ios.forEach(u => assert.match(u, /^https:\/\/apps\.apple\.com\/kr\/app\/id\d{10}$/));
});

test('given 기기 이름 when 아이폰인지 보면 then 맥으로 보이는 아이패드도 앱스토어로 보낸다', () => {
  // given / when / then
  assert.equal(SC.isApple('Mozilla/5.0 (iPhone; CPU iPhone OS 19_0)', 5), true);
  assert.equal(SC.isApple('Mozilla/5.0 (Macintosh; Intel Mac OS X)', 5), true);
  assert.equal(SC.isApple('Mozilla/5.0 (Macintosh; Intel Mac OS X)', 0), false);
  assert.equal(SC.isApple('Mozilla/5.0 (Linux; Android 16)', 5), false);
});

test('given 나이와 보호자 표시 when 시작하기를 누르면 then 빠진 것을 말해 준다', () => {
  // given / when / then
  assert.match(SC.consentMissing(null, false), /나이/);
  assert.match(SC.consentMissing('under14', false), /보호자/);
  assert.equal(SC.consentMissing('under14', true), '');
  assert.equal(SC.consentMissing('14plus', false), '');
});

test('given 로그인이 풀림 when 안내를 고르면 then 받은 링크를 누르라고 말하고 코드는 찾지 않게 한다', () => {
  // given / when
  const text = SC.failureText(401);
  // then
  assert.equal(text, SC.LOGIN_LOST);
  assert.match(text, /링크를 한 번 눌러/);
  assert.ok(!/코드/.test(text));
});

test('given 기기별 브라우저 when 아이콘 안내를 고르면 then 그 기기에서 되는 방법만 말한다', () => {
  // given
  const android = 'Mozilla/5.0 (Linux; Android 15) Chrome/140 Mobile';
  const iphone = 'Mozilla/5.0 (iPhone; CPU iPhone OS 19_0) Safari/604';
  // when / then
  assert.equal(SC.installKind(android, true), 'installed');
  assert.equal(SC.installKind(android, false), 'android');
  assert.equal(SC.installKind(iphone, false), 'ios');
  assert.equal(SC.installKind(android + ' KAKAOTALK/11', false), 'kakao');
  assert.equal(SC.installKind('Windows NT 10.0', false), 'other');
  assert.match(SC.installText('ios', false), /공유 버튼/);
  assert.match(SC.installText('android', true), /설치/);
  assert.match(SC.installText('android', false), /메뉴/);
  assert.match(SC.installText('kakao', false), /크롬/);
});

test('given 아이폰용 주소 조각 when 링크 열쇠를 꺼내면 then 정해진 모양만 받는다', () => {
  // given
  const key = 'A'.repeat(43);
  // when / then
  assert.equal(SC.inviteKey('#i=' + key), key);
  assert.equal(SC.inviteKey('#i=' + key + '/x'), '');
  assert.equal(SC.inviteKey(''), '');
});

test('given 오늘 출결 when 한 줄로 만들면 then 누른 시각만 보인다', () => {
  // given / when / then
  assert.equal(SC.attendanceText({ checkIn: null, checkOut: null }), '');
  assert.equal(SC.attendanceText({ checkIn: '16:05', checkOut: null }), '등원 16:05');
  assert.equal(SC.attendanceText({ checkIn: '16:05', checkOut: '18:00' }), '등원 16:05 · 하원 18:00');
});

test('given 지난 공부 when 한 줄로 만들면 then 날짜·배운 것·숙제만 보인다', () => {
  // given / when / then
  assert.equal(SC.logLine({ date: '2026-12-23', learned: '관계대명사', homework: '워크북 40쪽' }), '12월 23일 · 관계대명사 · 숙제: 워크북 40쪽');
  assert.equal(SC.logLine({ date: '2026-12-02', learned: '분사', homework: null }), '12월 2일 · 분사');
});

test('given 채점 기록 when 한 줄로 만들면 then 날짜·과목·점수를 보이고 점수가 없으면 뺀다', () => {
  // given / when / then
  assert.equal(SC.gradingLine({ date: '2026-12-23', subject: '영어 문법', correct: 37, total: 50 }), '12월 23일 · 영어 문법 · 37/50');
  assert.equal(SC.gradingLine({ date: '2026-12-02', subject: '영어' }), '12월 2일 · 영어');
});

test('given 알림 열쇠 when 바이트로 바꾸면 then base64url 글자도 그대로 풀린다', () => {
  // given / when / then
  assert.deepEqual([...SC.keyBytes('-_8')], [251, 255]);
});

test('given 주소 조각이나 입력한 접속 코드 when 읽으면 then 8글자 코드만 받고 틀린 글자·길이는 빈 값', () => {
  // given / when / then
  assert.equal(SC.loginCode('#code=ab2c-de3f'), 'AB2CDE3F');
  assert.equal(SC.loginCode(' ab2c de3f '), 'AB2CDE3F');
  assert.equal(SC.loginCode('#code=AB0CDE3F'), '');
  assert.equal(SC.loginCode(''), '');
});

test('given 아이폰·아이패드 when 말하기 방식을 고르면 then 어디서 열든 녹음으로, 다른 기기는 음성 인식으로 한다', () => {
  // given
  const ipad = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';
  const galaxy = 'Mozilla/5.0 (Linux; Android 15) Chrome/130 Mobile';
  // when / then
  assert.equal(SC.listenMode(ipad, true, true), 'record');
  assert.equal(SC.listenMode(ipad, true, false), 'none');
  assert.equal(SC.listenMode('Mozilla/5.0 (iPhone; CPU iPhone OS 26_0 like Mac OS X) Version/26.0 Mobile/15E148 Safari/604.1', true, true), 'record');
  assert.equal(SC.listenMode(galaxy, true, true), 'speech');
  assert.equal(SC.listenMode(galaxy, false, true), 'record');
});

test('given mp4만 되는 아이패드 when 녹음하고 멈추면 then mp4 녹음 하나를 돌려주고 마이크를 끈다', async () => {
  // given
  let stopped = 0;
  class Recorder {
    static isTypeSupported(type) { return type === 'audio/mp4'; }
    constructor(stream, options) { this.mimeType = options.mimeType; }
    start() {}
    stop() { this.ondataavailable({ data: new Blob(['abc']) }); this.onstop(); }
  }
  const rec = SC.recording(async () => ({ getTracks: () => [{ stop() { stopped++; } }] }), Recorder);
  // when
  await rec.start();
  const blob = await rec.stop();
  // then
  assert.equal(blob.type, 'audio/mp4');
  assert.equal(blob.size, 3);
  assert.equal(stopped, 1);
});

test('given 맥으로 알리는 실제 아이패드 when 기기를 고르면 then 아이패드로 보고 녹음으로 듣고, 진짜 맥은 그대로 둔다', () => {
  // given
  const mac = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';
  // when
  const ipad = SC.deviceAgent(mac, 5);
  // then
  assert.equal(SC.installKind(ipad, false), 'ios');
  assert.equal(SC.listenMode(ipad, true, true), 'record');
  assert.equal(SC.deviceAgent(mac, 0), mac);
  assert.equal(SC.listenMode(mac, true, true), 'speech');
});

test('given 사파리 mp4 녹음 when 보낼 파일로 바꾸면 then 16kHz WAV가 되고, 풀지 못하면 원래 녹음을 보낸다', async () => {
  // given
  const mp4 = new Blob(['abc'], { type: 'audio/mp4' });
  class Offline { decodeAudioData() { return Promise.resolve({ length: 3, sampleRate: 16000, getChannelData: () => Float32Array.of(0, 1, -2) }); } }
  class Broken { decodeAudioData(bytes, done, failed) { failed(new Error('no')); } }
  // when
  const wav = await SC.speechFile(mp4, Offline);
  const same = await SC.speechFile(mp4, Broken);
  // then
  const view = new DataView(await wav.arrayBuffer());
  assert.equal(wav.type, 'audio/wav');
  assert.equal(wav.size, 50);
  assert.equal(view.getUint32(24, true), 16000);
  assert.deepEqual([0, 1, 2].map(i => view.getInt16(44 + i * 2, true)), [0, 32767, -32767]);
  assert.equal(same, mp4);
});

test('given 녹음기를 만들지 못함 when 시작하면 then 오류를 알리고 마이크를 끈다', async () => {
  // given
  let stopped = 0;
  class Broken { constructor() { throw new Error('no'); } }
  const rec = SC.recording(async () => ({ getTracks: () => [{ stop() { stopped++; } }] }), Broken);
  // when / then
  await assert.rejects(rec.start());
  assert.equal(stopped, 1);
});

test('given 음성 인식이 막힘 when 안내하면 then 자판 마이크를 알려 주고, 못 들은 때는 다시 누르게 한다', () => {
  // given / when / then
  assert.match(SC.speechError('service-not-allowed'), /자판에 있는 마이크/);
  assert.match(SC.speechError('unsupported'), /자판에 있는 마이크/);
  assert.match(SC.speechError('no-speech'), /다시 눌러/);
  assert.match(SC.speechError('denied'), /마이크를 허용/);
});

test('given 아이폰·아이패드 when 설치 안내를 쓰면 then 공유 버튼 자리를 둘 다 알려 준다', () => {
  // given / when
  const text = SC.installText('ios', false);
  // then
  assert.match(text, /아이폰은 아래쪽/);
  assert.match(text, /아이패드는 오른쪽 위/);
});

test('given 개념 정리, when 카드 글을 만들면, then 핵심어는 굵게, 표는 표로 나오고 O·X의 답은 들어가지 않는다', () => {
  // given
  const topic = { title: '기본량', line: '한 줄', points: ['곱은 [[$a^3$]]이다'], table: [['양', '단위'], ['넓이', '$\\frac{|a|}{6}$']], traps: ['K이다'],
    ox: [{ text: '맞다?', right: true, why: '비밀' }], example: { q: '문제', step: '풀이', answer: '$52$' } };
  // when
  const text = SC.topicText(topic);
  // then
  assert.match(text, /- 곱은 \*\*\$a\^3\$\*\*이다/);
  assert.match(text, /\| 양 \| 단위 \|\n\| --- \| --- \|\n\| 넓이 \| \$/);
  assert.strictEqual(SC.mathParts(text).math.filter(m => m.tex === '\\frac{|a|}{6}').length, 1); // 표 안 절댓값 기호가 그대로
  assert.ok(text.includes('답 $52$') && text.includes('자주 틀리는 곳') && !text.includes('비밀'));
});

test('given 배정받은 자료, when 보기 단추를 만들면, then 서버가 열어 준 화면만 나온다', () => {
  assert.deepStrictEqual(SC.sheetButtons({ packId: 'p1', guide: true, workbook: false, wide: true }),
    [{ label: '해설서 보기', url: '/api/naesintest/app/packs/p1' }]);
  assert.deepStrictEqual(SC.sheetButtons({ packId: 'p1', guide: true, workbook: true, wide: true }).map(b => b.url),
    ['/api/naesintest/app/packs/p1', '/api/naesintest/app/packs/p1/workbook']);
  assert.deepStrictEqual(SC.sheetButtons({ packId: 'p1', guide: true, workbook: false, wide: false }).map(b => b.label), ['해설·정답 보기']);
});

test('given 하루의 여러 때 when 지금 할 것을 정하면 then 그때 필요한 것이 맨 앞에 온다', () => {
  // given
  const hw = { text: '워크북 40쪽' };
  const first = s => SC.nowQueue(s)[0];
  // when / then
  assert.equal(first({ classDay: true, homework: hw }), 'attendance'); // 수업 날 학원에 왔을 때
  assert.equal(first({ classDay: false, homework: hw }), 'homework'); // 수업 없는 날 집에서
  assert.equal(first({ classDay: true, checkIn: '16:05', homework: hw }), 'homework');
  assert.equal(first({ classDay: true, checkIn: '16:05' }), 'attendance'); // 하원
  assert.equal(first({ checkIn: '16:05', checkOut: '18:00', homework: hw }), 'daylog');
  assert.equal(first({ letter: { id: 3 }, classDay: true, homework: hw }), 'letter');
  assert.equal(first({ classDay: false, homework: hw, asked: true }), 'attendance'); // 학생이 직접 연 때
  assert.deepEqual(SC.nowQueue({ classDay: null, homework: hw }), ['homework', 'attendance']); // 요일을 모르면 둘 다 닿게
  assert.deepEqual(SC.nowQueue({ classDay: false }), []);
});

test('given 선생님 글 when 새 글을 고르면 then 확인했거나 내가 답한 뒤에는 뜨지 않는다', () => {
  // given
  const theirs = { id: 7, mine: false, body: '잘했어!' }, mine = { id: 8, mine: true, body: '네' };
  // when / then
  assert.equal(SC.newLetter([theirs], null), theirs);
  assert.equal(SC.newLetter([theirs], '7'), null);
  assert.equal(SC.newLetter([theirs, mine], null), null);
  assert.equal(SC.newLetter([], null), null);
  assert.equal(SC.newLetter([theirs, { id: 9, mine: false, codi: true }], null), theirs); // 코디 글은 선생님 글이 아니다
  assert.equal(SC.newLetter([mine, { id: 9, mine: false, codi: true }], null), null);
});

test('given 선생님과 나눈 글 when 홈 대화창에 섞으면 then 오늘 글만 보이고 새 글은 카드에만 있다', () => {
  // given
  const list = [{ id: 1, at: '2026-12-23T18:00:00' }, { id: 2, at: '2026-12-24T17:00:00' }, { id: 3, at: '2026-12-24T17:40:00' }];
  // when / then
  assert.deepEqual(SC.chatLetters(list, '2026-12-24', 3).map(m => m.id), [2]);
  assert.deepEqual(SC.chatLetters(list, '2026-12-24', null).map(m => m.id), [2, 3]);
  assert.deepEqual(SC.chatLetters(null, '2026-12-24', null), []);
});

test('given 먼저 알리기 카드 when 하나를 권하면 then 두 주 안의 시험이 먼저고 사진 찍기는 권하지 않는다', () => {
  // given
  const exam = { kind: 'EXAM' }, weak = { kind: 'WEAKNESS' }, start = { kind: 'START' }, homework = { kind: 'HOMEWORK' };
  // when / then
  assert.equal(SC.nowCard([exam, homework, weak], 14, []), exam);
  assert.equal(SC.nowCard([exam, homework, weak], 15, []), weak);
  assert.equal(SC.nowCard([exam, weak], 3, ['EXAM']), weak);
  assert.equal(SC.nowCard([start, homework], null, []), null);
});

test('given 시험 목록 when 홈에서 권할 시험을 고르면 then 학원이 배정하고 아직 안 낸 것만', () => {
  // given
  const free = { examCode: 'A', title: '연습', kind: 'PRACTICE', questionCount: 10, available: true, attempts: 0 };
  const given = { examCode: 'B', title: '배정 시험', kind: 'NAESIN', questionCount: 5, assignmentId: 12, available: true, attempts: 0 };
  // when / then
  assert.equal(SC.nowExam({ exams: [free, given] }).title, '배정 시험');
  assert.equal(SC.nowExam({ exams: [{ ...free, attempts: 1 }, { ...given, attempts: 1 }, { ...given, available: false }] }), null);
  assert.equal(SC.nowExam({ exams: [free] }).title, '연습'); // 묶음이 아닌 배정(토플 세트 등)도 선생님이 낸 것이다
  assert.equal(SC.nowExam({ exams: [{ ...given, attempts: 1, inProgressAttemptId: 9 }] }).action.label, '이어서 풀기');
  assert.equal(SC.nowExam(null), null);
});

test('given 학생이 한 말 when 받을 사람을 가리면 then 선생님께 하는 말만 보낼지 묻는다', () => {
  // given / when / then
  for (const t of ['선생님 3번 같이 풀고 싶어요', '지금 가고 있어요', '원장님께 여쭤볼 게 있어요']) assert.ok(SC.forTeacher(t), t);
  for (const t of ['관계대명사가 뭐야', '약점 문제 줘', '시험 며칠 남았어?']) assert.ok(!SC.forTeacher(t), t);
});

test('given 학생이 한 말 when 숨은 기능을 찾으면 then 맞는 것 하나만 권하고 꺼진 기능은 권하지 않는다', () => {
  // given
  const label = (t, on) => (SC.suggestFor(t, on) || {}).label;
  // when / then
  assert.equal(label('약점 문제 줘'), '약점 3문제 풀기');
  assert.equal(label('시험 며칠 남았어?'), '시험까지 며칠?');
  assert.equal(label('숙제 다 했어', () => true), '숙제 다 했다고 알리기');
  assert.equal(label('학원 왔어'), '등원·하원 표시하기');
  assert.equal(label('수시가 뭐야', () => false), undefined);
  assert.equal(label('관계대명사가 뭐야'), undefined);
  for (const s of SC.SUGGESTIONS) assert.ok(s.feature || SC.TABS.includes(s.go), s.label);
});

test('given 코디가 쓴 글 when 대화방에 그리면 then 「코디」라고 표시하고, 표시 값이 없는 글은 그대로다', () => {
  // given: 화면 없이 확인하려고 필요한 만큼만 흉내 낸 요소
  const el = () => ({ kids: [], textContent: '', append(...k) { this.kids.push(...k); }, prepend(...k) { this.kids.unshift(...k); }, replaceChildren(...k) { this.kids = k; }, addEventListener() {} });
  const before = global.document;
  global.document = { createElement: el };
  const box = el(), at = '2026-12-24T18:05:00';
  // when
  try { SC.drawLetters(box, [{ id: 1, mine: false, codi: true, body: '도와줄게', at }, { id: 2, mine: false, body: '좋아', at }], () => {}); } finally { global.document = before; }
  // then
  assert.equal(box.kids[0].kids[0].textContent, '코디');
  assert.ok(!box.kids[1].kids.some(k => k.textContent === '코디'));
});

test('given 덜 한 숙제 when 글 아래 줄을 쓰면 then 학생에게는 부정적인 말을 쓰지 않는다', () => {
  // given
  const m = { at: '2026-12-24T18:05:00', task: 'HOMEWORK', result: 'PARTIAL' };
  // when / then
  assert.match(SC.letterMeta({ ...m, mine: true }), /조금 더 해 오기$/);
  assert.match(SC.letterMeta({ ...m, mine: false }), /숙제 덜 함$/);
});

test('given 학생 앱 화면 when 읽으면 then 아래 탭은 둘이고 숨긴 화면마다 더보기에 여는 단추가 있다', () => {
  // given
  const html = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../main/resources/templates/student/app.html'), 'utf8');
  const css = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../main/resources/static/css/student_codi.css'), 'utf8');
  // when / then
  assert.equal(css.split('{').length, css.split('}').length); // 괄호가 하나라도 빠지면 그 아래 모양이 통째로 사라진다
  assert.deepEqual([...html.matchAll(/class="sc-tab" data-go="(\w+)"/g)].map(m => m[1]), ['home', 'more']);
  for (const view of SC.TABS) {
    assert.ok(html.includes('data-tab="' + view + '"'), view);
    assert.ok(css.includes('#scHome[data-on="' + view + '"] [data-tab]'), view);
    if (view === 'sheets') assert.match(html, /is-line" data-go="sheets"/); // 진학 진단 안에서 연다
    else if (view !== 'home' && view !== 'more') assert.match(html, new RegExp('class="(only-\\w+ (also-connected )?)?sc-tile" data-go="' + view + '"'), view);
  }
});

test('코디 얼굴을 누르면 코디를 부르는 글이 된다', () => {
  // given·when·then: 쓴 글, 이미 부른 글, 빈칸
  assert.equal(SC.callCodi(' 수학 과제 뭐부터 해? '), '코디야, 수학 과제 뭐부터 해?');
  assert.equal(SC.callCodi('코디 생각은 어때?'), '코디 생각은 어때?');
  assert.match(SC.callCodi(''), /^코디야, /);
  assert.equal(SC.callCodi('가'.repeat(1000)).length, 1000);
});

test('회원 학생에게는 등원·하원을 묻지 않고, 새로 온 예상문제를 맨 앞에 보인다', () => {
  // given
  const day = { checkIn: null, checkOut: null, classDay: null };
  // when / then
  assert.deepEqual(SC.nowQueue({ ...day, member: true }), []);
  assert.deepEqual(SC.nowQueue({ ...day, member: true, card: true, order: { id: 1 } }), ['order', 'card']);
  assert.deepEqual(SC.nowQueue(day), ['attendance']);
});

test('무료를 다 쓰고 포인트가 없으면 충전하면 된다고 알려 준다', () => {
  // given / when / then
  assert.match(SC.failureText(402), /포인트가 모자라.*충전.*10포인트.*50포인트.*100포인트/);
});

test('given 여러 배정 시험 when 오늘 할 일을 고르면 then 풀던 것, 마감이 가까운 것 차례고 이어 풀 번호가 나온다', () => {
  // given
  const day = '2026-12-29';
  const e = (title, more) => ({ examCode: title, title, kind: 'NAESIN', questionCount: 20, assignmentId: 1, available: true, attempts: 0, ...more });
  const later = e('나중', { closesAt: '2027-01-10T18:00:00' }), soon = e('내일', { closesAt: '2026-12-30T18:00:00' });
  const going = e('풀던 것', { inProgressAttemptId: 9, answered: 12, nextNo: 13, closesAt: '2027-01-10T18:00:00' });
  // when
  const first = SC.nowExam({ exams: [later, soon] }, day), resumed = SC.nowExam({ exams: [later, soon, going] }, day);
  // then
  assert.deepEqual([first.title, first.due, first.urgent, first.meta, first.action.label], ['내일', '내일까지', true, '20문항 · 선생님이 내준 시험', '시작하기']);
  assert.deepEqual([resumed.title, resumed.percent, resumed.meta, resumed.action.label], ['풀던 것', 60, '12문항 풀었어 · 8문항 남음', '13번부터 이어서 풀기']);
  assert.match(resumed.action.url, /attempt=9&at=13$/);
  assert.equal(SC.nowExam({ exams: [later] }, day).urgent, false);
});

test('given 시험과 숙제 when 차례를 정하면 then 급한 시험만 숙제보다 먼저고 이다음 이름이 나온다', () => {
  // given
  const homework = { text: '워크북 40쪽' }, base = { classDay: false, homework };
  // when / then
  assert.deepEqual(SC.nowQueue({ ...base, exam: { urgent: true }, practice: {} }), ['exam', 'homework', 'practice']);
  assert.deepEqual(SC.nowQueue({ ...base, exam: { urgent: false } }), ['homework', 'exam']);
  assert.equal(SC.nowTitle('homework', base), '워크북 40쪽 숙제');
  assert.equal(SC.nowTitle('attendance', { checkIn: '16:00' }), '하원 표시');
});

test('given 마감과 숙제 날짜 when 말로 바꾸면 then 오늘·내일·요일로 보인다', () => {
  // given
  const day = '2026-12-31';
  // when / then
  assert.equal(SC.dueText('2026-12-31T18:30:00', day), '오늘 18:30까지');
  assert.equal(SC.dueText('2027-01-01T18:30:00', day), '내일까지');
  assert.equal(SC.dueText('2027-01-04T18:30:00', day), '1월 4일까지');
  assert.equal(SC.dueText(null, day), '');
  assert.equal(SC.homeworkWhen('2026-12-29', day), '화요일 수업 숙제');
  assert.equal(SC.homeworkWhen('2026-12-20', day), '12월 20일 수업 숙제');
});

test('given 보낸 연습 when 지금 풀 단원을 고르면 then 하던 것, 다시 볼 것, 새것 차례다', () => {
  // given
  const t = (id, state, due) => ({ id, title: id, state, due }), units = topics => ({ units: [{ unit: '중3 수학', topics }] });
  // when / then
  assert.equal(SC.nowPractice(units([t('a', 'NEW', 0), t('b', 'DONE', 1), t('c', 'ING', 0)])).id, 'c');
  assert.equal(SC.nowPractice(units([t('a', 'NEW', 0), t('b', 'DONE', 1)])).id, 'b');
  assert.equal(SC.nowPractice(units([t('d', 'DONE', 0)])), null);
  assert.equal(SC.nowPractice(null), null);
});

test('given 숙제에서 찍은 문제의 풀이 when 선생님께 남길 글을 만들면 then 숙제 이름과 풀이 첫 줄만 남는다', () => {
  // given / when / then
  assert.equal(SC.stuckText('워크북 40쪽', '\n**관계대명사 which** 문제야.\n답은 2번'), '워크북 40쪽 · 관계대명사 which 문제야.');
  assert.equal(SC.stuckText(null, ''), '사진으로 물어본 문제');
});

test('given 네이버·카카오톡 앱 안 when 앱 첫 화면을 열면 then 설치와 구글 로그인은 바깥 브라우저로 잇는다', () => {
  // given
  const naver = 'Mozilla/5.0 (Linux; Android 14) NAVER(inapp; search; 2000; 12.1.0)';
  const naverIos = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0) NAVER(inapp; search; 2000; 12.1.0)';
  const page = kind => {
    const form = { hidden: false, addEventListener(name, run) { this.submit = run; } };
    const win = { location: { origin: 'https://x', pathname: '/teacher' } };
    SC.googleOutside({ querySelector: () => form }, win, kind);
    return { form, win };
  };
  // when
  const inside = page('naver-android'), chrome = page('android');
  inside.form.submit({ preventDefault() {} });
  // then
  assert.equal(SC.installKind(naver, false), 'naver-android');
  assert.equal(SC.installKind(naverIos, false), 'naver-ios');
  assert.match(SC.installText('naver-ios', false), /Safari로 열기/);
  assert.match(inside.win.location.href, /^intent:\/\/x\/teacher#Intent;scheme=https;package=com\.android\.chrome;end$/);
  assert.equal(page('naver-ios').form.hidden, true);
  assert.equal(chrome.form.submit, undefined);
});
