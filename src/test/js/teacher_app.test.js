const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { studentLine } = require('../../main/resources/static/js/teacher_app.js');
const SC = require('../../main/resources/static/js/student_codi.js');

test('given 안 읽은 글이 있는 학생 when 목록 줄을 만들면 then 학년·마지막 글·개수를 보인다', () => {
  // given / when
  const line = studentLine({ name: '하늘', grade: '고1', last: '질문 있어요', unread: 2 });
  // then
  assert.deepEqual(line, { name: '하늘 · 고1', last: '질문 있어요', unread: '2개' });
  assert.equal(studentLine({ name: '바다', grade: null, unread: 0 }).name, '바다');
});

test('given 내가 보낸 글 when 시각 줄을 만들면 then 읽었을 때만 「읽음」이 붙는다', () => {
  // given
  const at = '2026-12-24T18:05:30';
  // when / then
  assert.equal(SC.letterMeta({ at, mine: true, read: true }), '12월 24일 18:05 · 읽음');
  assert.equal(SC.letterMeta({ at, mine: true, read: false }), '12월 24일 18:05');
  assert.equal(SC.letterMeta({ at, mine: false, read: true }), '12월 24일 18:05');
});

test('given 원장용 앱 설치 정보 when 읽으면 then 학생 앱과 다른 앱으로 설치되고 로그인으로 바로 열린다', () => {
  // given / when
  const manifest = JSON.parse(fs.readFileSync('src/main/resources/static/manifest-teacher.json', 'utf8'));
  // then
  assert.equal(manifest.id, '/teacher');
  assert.equal(manifest.start_url, '/teacher?app=1');
});

test('given homework told and a graded test, when opening a student, then short lines come out and empty ones are left out', () => {
  // given
  const { glanceLines } = require('../../main/resources/static/js/teacher_app.js');
  const g = { homework: { text: '워크북 12쪽', state: 'TOLD' }, study: null, attendance: [],
    grading: { date: '2026-12-23', subject: '문법', correct: 18, total: 20, wrong: [{ no: '3', topic: '관계사' }, { no: '7' }] } };
  // when
  const lines = glanceLines(g);
  // then
  assert.deepEqual(lines, [['숙제', '워크북 12쪽 (다 했다고 알렸어요)'], ['틀린 문제', '12/23 문법 18/20: 3번 관계사, 7번']]);
  assert.deepEqual(glanceLines({}), []);
});

test('given an iPhone that records, when the mic is pressed twice, then the recording becomes text for the box', async () => {
  // given
  const { MIC_WORDS } = require('../../main/resources/static/js/teacher_app.js');
  const said = [], hints = [], on = new Set();
  const button = { classList: { add: c => on.add(c), remove: c => on.delete(c) } };
  const keep = { navigator: Object.getOwnPropertyDescriptor(globalThis, 'navigator'), recording: SC.recording, speechFile: SC.speechFile };
  Object.defineProperty(globalThis, 'navigator', { configurable: true, value: { userAgent: 'iPhone Mobile/15E148', maxTouchPoints: 5, mediaDevices: { getUserMedia() {} } } });
  globalThis.window = { MediaRecorder: function () {} };
  SC.recording = () => ({ start: async () => {}, stop: async () => 'tape' });
  SC.speechFile = async tape => ({ type: 'audio/wav', tape });
  try {
    const mic = SC.mic(t => hints.push(t), async blob => ({ text: blob.tape === 'tape' ? ' 내일 봐요 ' : '' }), MIC_WORDS);
    // when
    mic.listen(button, {}, t => said.push(t));
    await new Promise(r => setImmediate(r));
    assert.equal(on.has('is-on'), true);
    mic.listen(button, {}, t => said.push(t));
    await new Promise(r => setImmediate(r));
    // then
    assert.equal(mic.usable, true);
    assert.deepEqual(said, ['내일 봐요']);
    assert.deepEqual(hints, [MIC_WORDS.listening, MIC_WORDS.writing, '']);
    assert.equal(on.has('is-on'), false);
  } finally {
    SC.recording = keep.recording; SC.speechFile = keep.speechFile; delete globalThis.window;
    if (keep.navigator) Object.defineProperty(globalThis, 'navigator', keep.navigator); else delete globalThis.navigator;
  }
});

test('원장용 앱은 서버의 새 버전을 알아본다', () => {
  // given: 켜 둔 앱의 스크립트와 새로 받은 페이지
  const { version } = require('../../main/resources/static/js/teacher_app.js');
  const SC = require('../../main/resources/static/js/student_codi.js');
  const mine = version('/js/teacher_app.js?v=20261224-push');
  // when·then: 버전이 다르면 새 버전, 같거나 읽지 못하면 아니다
  assert.equal(SC.hasNewVersion(mine, version('<script src="/js/teacher_app.js?v=20261224-room">')), true);
  assert.equal(SC.hasNewVersion(mine, version('<script src="/js/teacher_app.js?v=20261224-push">')), false);
  assert.equal(SC.hasNewVersion(mine, version('<html>로그인</html>')), false);
});

test('given 학생 이름 when 링크 보낼 줄과 이름 찾기를 만들면 then 사용 중인지 보이고 띄어 써도 찾는다', () => {
  // given
  const { linkLine, nameMatches } = require('../../main/resources/static/js/teacher_app.js');
  // when / then
  assert.deepEqual(linkLine({ name: '하늘', grade: '중2', entered: false }), { name: '하늘 · 중2', state: '아직 안 들어왔어요' });
  assert.equal(linkLine({ name: '바다', entered: true }).state, '사용 중');
  assert.equal(nameMatches('김하늘', '김 하'), true);
  assert.equal(nameMatches('김하늘', '바다'), false);
});

test('given 휴대폰 보내기 창 when 보낼 글을 만들면 then 버튼이 아니라 링크를 누르라고 하고 주소가 끝에 온다', () => {
  // given
  const SL = require('../../main/resources/static/js/student_link.js');
  // when
  const text = SL.shareText('하늘', 'https://x/s/abc');
  // then
  assert.match(text, /하늘 학생[\s\S]*아래 링크를 누르면[\s\S]*https:\/\/x\/s\/abc$/);
  assert.match(SL.html('', true), /data-sl="share"/);
  assert.match(SL.html(''), /data-sl="kakao"/);
  assert.doesNotMatch(SL.html('', false), /sl-kakao/);
  assert.match(SL.html('', false), /data-sl="copy"/);
});

test('given 로그인 전 원장용 첫 화면 when 화면을 보면 then 로그인 단추가 설치 안내보다 먼저이고 한 번만 있다', () => {
  // given
  const html = fs.readFileSync('src/main/resources/templates/student/teacher.html', 'utf8');
  // when
  const start = html.indexOf('id="taStart" th:unless="${signedIn}"');
  // then
  assert.ok(start > 0 && start < html.indexOf('id="taInstall"'));
  assert.equal(html.split("_app_start :: buttons('/teacher?app=1', 'tutor')").length, 2);
  const buttons = fs.readFileSync('src/main/resources/templates/fragments/_app_start.html', 'utf8');
  assert.ok(['네이버로 시작하기', '_kakao_quick :: start', '_google_quick :: start'].every(x => buttons.includes(x)));
  assert.ok(!html.includes('설치하지 않고 로그인'));
});

test('given 막힌 문제와 빈칸 when 학생을 열면 then 다음 수업 준비에 개수와 요일이 보이고 아직 안 낸 시험이 줄로 나온다', () => {
  // given
  const { prepView, glanceLines } = require('../../main/resources/static/js/teacher_app.js');
  const prep = { nextClass: '2026-12-31', stuck: [{ id: 5, text: '워크북 40쪽 · 관계대명사' }], blanks: [{ title: '2과 시험', nos: ['15', '16'] }],
    exams: [{ title: '3과 시험', status: 'IN_PROGRESS', answered: 12, total: 20, closesAt: '2026-12-30T18:00:00' }] };
  // when
  const v = prepView(prep);
  // then
  assert.deepEqual(v, { title: '막힌 문제 3개', day: '12월 31일 목요일', rows: [{ id: 5, text: '워크북 40쪽 · 관계대명사' }, { text: '2과 시험 15, 16번 · 빈칸으로 둠' }] });
  assert.equal(prepView({ stuck: [], blanks: [] }), null);
  assert.deepEqual(glanceLines({ prep, homework: { text: '40쪽', state: 'DOING' } }, '2026-12-29'), [['3과 시험', '12/20 푸는 중 · 내일까지'], ['숙제', '40쪽 (하는 중)']]);
});
