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
