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
