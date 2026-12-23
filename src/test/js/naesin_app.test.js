const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const STATIC = path.resolve(__dirname, '../../main/resources/static');
const TEMPLATES = path.resolve(__dirname, '../../main/resources/templates');
const NA = require(path.join(STATIC, 'js/naesin_app.js'));

test('given QR 주소의 #code when 읽으면 then 대문자 8글자, 틀린 글자·길이는 null', () => {
  // given / when / then
  assert.equal(NA.codeFromHash('#code=ab2c-de3f'), 'AB2CDE3F');
  assert.equal(NA.codeFromHash('#x=1&code=AB2CDE3F'), 'AB2CDE3F');
  assert.equal(NA.codeFromHash('#code=AB0CDE3F'), null, '0은 쓰지 않는 글자');
  assert.equal(NA.codeFromHash(''), null);
  assert.equal(NA.normalize(' ab2c de3f '), 'AB2CDE3F');
});

test('given 배정 시험 when 목록을 그리면 then 처음·다시·이어서 버튼 이름이 상태에 맞고 글자는 이스케이프된다', () => {
  // given
  const base = { examCode: 'TP-1', title: '<b>1회</b>', questionCount: 40, attempts: 0, lastScore: null, lastMax: null, inProgressAttemptId: null };
  // when
  const first = NA.examItem(base);
  const again = NA.examItem(Object.assign({}, base, { attempts: 2, lastScore: 80, lastMax: 100 }));
  const resume = NA.examItem(Object.assign({}, base, { inProgressAttemptId: 5 }));
  // then
  assert.match(first, />시험 보기</);
  assert.match(again, />다시 풀기</);
  assert.match(again, /2번 응시 · 최근 80 \/ 100점/);
  assert.match(resume, />이어서 풀기</);
  assert.ok(!first.includes('<b>1회</b>') && first.includes('&lt;b&gt;'));
});

test('given 내 응시 기록 when 그리면 then 몇 번째 응시·정답 수·걸린 시간과 앱 해설 주소가 나온다', () => {
  // given / when
  const html = NA.resultItem({ attemptId: 9, examTitle: '1회', score: 80, maxScore: 100, attemptNo: 2,
    submittedAt: '2026-11-26T16:12:00', correctCount: 30, totalCount: 40, durationSec: 754 });
  // then
  assert.match(html, /2번째 응시 · 11월 26일 16:12 · 30\/40 정답 · 12분 34초/);
  assert.match(html, /href="\/naesintest\/app\/review\?attempt=9"/);
});

test('given TOEIC·iBT·SAT·내신 시험 when 응시·해설 주소를 고르면 then 종류에 맞는 앱 안 화면으로 간다', () => {
  // given / when / then
  assert.equal(NA.runUrl('NAESIN', 5), '/naesintest/app/run?attempt=5');
  assert.equal(NA.runUrl(undefined, 5), '/naesintest/app/run?attempt=5', '종류를 모르면 내신 화면(이전 응답 호환)');
  assert.equal(NA.runUrl('TOEIC', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.runUrl('PRACTICE', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.runUrl('SAT', 5), '/naesintest/app/sat-run?attempt=5');
  assert.equal(NA.reviewUrl('NAESIN', 9), '/naesintest/app/review?attempt=9');
  assert.equal(NA.reviewUrl('SAT', 9), '/naesintest/app/tp-review?attempt=9');
  assert.equal(NA.reviewUrl('TOEIC', 9), '/naesintest/app/tp-review?attempt=9');
});

test('given 예비고1 모의고사(PREHIGH) 배정 시험 when 응시·해설 주소와 종류 이름을 고르면 then TOEIC·iBT와 같은 앱 안 화면과 「예비고1 모의고사」 표시', () => {
  // given / when / then
  assert.equal(NA.runUrl('PREHIGH', 5), '/naesintest/app/tp-run?attempt=5');
  assert.equal(NA.reviewUrl('PREHIGH', 9), '/naesintest/app/tp-review?attempt=9');
  assert.equal(NA.kindLabel('PREHIGH'), '예비고1 모의고사');
});

test('given TOEIC 배정 시험과 TOEIC 응시 기록 when 그리면 then 목록에 TOEIC 표시가 붙고 해설 단추는 TOEIC 해설 화면으로 간다', () => {
  // given
  const exam = { examCode: 'TP-TOEIC-2', title: 'TOEIC 2회', questionCount: 200, attempts: 0, kind: 'TOEIC' };
  const result = { attemptId: 9, examTitle: 'TOEIC 2회', score: 700, maxScore: 990, attemptNo: 1,
    submittedAt: '2026-11-24T10:00:00', correctCount: 150, totalCount: 200, durationSec: 60, kind: 'TOEIC' };
  // when
  const item = NA.examItem(exam);
  const html = NA.resultItem(result);
  // then
  assert.match(item, /TOEIC · 200문항/);
  assert.match(item, /data-kind="TOEIC"/);
  assert.match(html, /href="\/naesintest\/app\/tp-review\?attempt=9"/);
});

test('given 학생용 manifest when 읽으면 then 설치 이름은 코디이고 원장 앱과 id·이름·아이콘이 겹치지 않으며 범위는 /naesintest/', () => {
  // given
  const app = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest-naesintest.json'), 'utf8'));
  const admin = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest.json'), 'utf8'));
  // when / then
  assert.equal(app.id, '/naesintest/app');
  assert.equal(app.start_url, '/naesintest/app/codi');
  assert.equal(app.scope, '/naesintest/');
  assert.equal(app.name, '코디');
  assert.equal(app.short_name, '코디');
  assert.ok(app.icons.every(i => i.src.startsWith('/img/pwa/codi-')), '코디 아이콘');
  assert.ok(app.icons.some(i => i.purpose === 'maskable'));
  assert.notEqual(app.id, admin.id);
  assert.notEqual(app.short_name, admin.short_name);
  for (const icon of app.icons) {
    assert.ok(fs.existsSync(path.join(STATIC, icon.src)), icon.src);
    assert.ok(!admin.icons.some(a => a.src === icon.src), '원장 앱 아이콘과 다른 파일');
  }
});

test('given 학생 앱 화면 when 읽으면 then 학생용 manifest·코드 입력만 있고 이름·연락처 입력 칸이 없으며 안드로이드·아이폰 설치 안내가 따로 있다', () => {
  // given
  const html = fs.readFileSync(path.join(TEMPLATES, 'naesintest/app.html'), 'utf8');
  // when / then
  assert.match(html, /<link rel="manifest" href="\/manifest-naesintest.json">/);
  assert.ok(!/manifest\.json"/.test(html.replace('manifest-naesintest.json', '')), '원장 앱 manifest를 쓰지 않는다');
  assert.equal((html.match(/<input /g) || []).length, 1, '입력 칸은 접속 코드 하나');
  assert.ok(!/name="(name|phone|tel)"|type="tel"/.test(html));
  assert.match(html, /안드로이드 휴대폰·태블릿/);
  assert.match(html, /아이폰·아이패드\(사파리\)/);
  assert.match(html, /id="naGuideInapp"/, "다른 앱 안 브라우저 안내");
  assert.match(html, /<meta name="apple-mobile-web-app-title" content="코디">/);
  assert.match(html, /<link rel="apple-touch-icon" href="\/img\/pwa\/codi-180.png">/);
  assert.match(html, /<h1>코디 학습관<\/h1>/);
});

test('given 여러 기기의 브라우저 정보, when device를 부르면, then 설치 안내 종류를 고른다', () => {
  // given
  const iphone = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';
  const ipad = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';
  const galaxy = 'Mozilla/5.0 (Linux; Android 14; SM-F956N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36';
  const kakao = galaxy + ' KAKAOTALK 10.8.5';
  const insta = iphone + ' Instagram 300.0';
  const pc = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36';
  // when / then
  assert.strictEqual(NA.device(iphone, false), 'ios');
  assert.strictEqual(NA.device(ipad, false), 'ios');
  assert.strictEqual(NA.device(galaxy, false), 'android');
  assert.strictEqual(NA.device(kakao, false), 'kakao');
  assert.strictEqual(NA.device(insta, false), 'inapp');
  assert.strictEqual(NA.device(pc, false), 'other');
  assert.strictEqual(NA.device(galaxy, true), 'standalone');
});

test('given 카카오톡에서 연 QR 주소, when kakaoExternalUrl을 부르면, then 코드 조각까지 담아 기본 브라우저로 여는 주소를 만든다', () => {
  // given
  const href = 'https://feel2real.co.kr/naesintest/app#code=AB12CD34';
  // when
  const url = NA.kakaoExternalUrl(href);
  // then
  assert.strictEqual(url, 'kakaotalk://web/openExternal?url=' + encodeURIComponent(href));
  assert.strictEqual(NA.displayCode('AB12CD34'), 'AB12-CD34');
  assert.strictEqual(NA.displayCode(null), '');
});

test('given 응시 시작 응답 when 응시 화면에 넘기면 then TestPrep 화면만 넘기고 내신·SAT·저장 실패는 넘기지 않는다', () => {
  // given
  const data = {};
  const storage = { setItem(k, v) { data[k] = v; } };
  const view = { attemptId: 31, status: 'IN_PROGRESS', remainingSec: 1200 };
  // when
  const saved = NA.saveHandoff(storage, 'PREHIGH', view, 1000);
  const naesin = NA.saveHandoff(storage, 'NAESIN', { attemptId: 32 }, 1000);
  const sat = NA.saveHandoff(storage, 'SAT', { attemptId: 33 }, 1000);
  const broken = NA.saveHandoff({ setItem() { throw new Error('quota'); } }, 'TOEIC', { attemptId: 34 }, 1000);
  // then
  assert.equal(saved, true);
  assert.deepEqual(JSON.parse(data['tp-attempt:31']), { at: 1000, view });
  assert.equal(naesin, false);
  assert.equal(sat, false);
  assert.equal(broken, false);
  assert.deepEqual(Object.keys(data), ['tp-attempt:31']);
});

test('given 바탕화면 아이콘과 시험 화면 when 앱 첫 화면을 열면 then 아이콘으로 연 때만 코디로 보낸다', () => {
  // given / when / then
  assert.equal(NA.iconLaunch('standalone', ''), true);
  assert.equal(NA.iconLaunch('standalone', 'https://feel2real.co.kr/naesintest/app/run'), false);
  assert.equal(NA.iconLaunch('android', ''), false);
});

test('given 붙여 넣은 글 when 학생 링크가 있으면 then 열쇠만 꺼낸다', () => {
  // given
  const key = 'Ab_-'.repeat(10) + 'xyz';
  // when / then
  assert.equal(NA.inviteKey('코디 링크 https://feel2real.co.kr/s/' + key + ' 눌러 줘'), key);
  assert.equal(NA.inviteKey('AB12-CD34'), '');
  assert.equal(NA.inviteKey('/s/' + key + 'x'), '');
});

test('given 예전 시험용 링크로 들어온 학생 when 로그인하면 then 코디로 바로 가고 아이폰만 코드를 보여 주려고 머문다', () => {
  // given / when / then
  assert.equal(NA.opensCodi('android', true), true);
  assert.equal(NA.opensCodi('ios', true), false);
  assert.equal(NA.opensCodi('ios', false), true);
});
