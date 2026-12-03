const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const app = require('../../main/resources/static/js/f2r_home_codi_app.js');

test('Given 퀘스트 완료 목록, When 진행을 계산하면, Then 0/1·1/1 줄과 레벨, 세 개 다 하면 레벨업이다', () => {
  // given / when
  const none = app.progress([]);
  const one = app.progress(['grade']);
  const all = app.progress(['attend', 'grade', 'tuition']);
  // then
  assert.deepEqual(none.lines, ['등원 기록 0/1', '사진 채점 0/1', '12월 수납 확인 0/1']);
  assert.equal(none.level, 1);
  assert.deepEqual(one.lines, ['등원 기록 0/1', '사진 채점 1/1', '12월 수납 확인 0/1']);
  assert.equal(one.levelUp, false);
  assert.equal(all.level, 2);
  assert.equal(all.levelUp, true);
});

test('Given 장면 세 개, When 몸짓 순서를 보면, Then 듣는 중으로 시작해 초안 작성으로 끝나고 학생 이름은 가린 이름이다', () => {
  for (const q of app.QUESTS) {
    // given
    const s = app.SCENES[q.key];
    // when
    const p = app.poses(q.key);
    // then
    assert.equal(p[0], 'input');
    assert.equal(p.at(-1), 'write');
    assert.doesNotMatch(s.body, /김민수/);
    assert.doesNotMatch(s.body + s.ask + s.done, /예시/);
  }
  assert.throws(() => app.poses('nope'), /unknown scene/);
});

test('Given 장면의 쇼츠·몸짓 그림, When 파일을 찾으면, Then 저장소에 mp4·포스터와 몸짓 그림(움직임·정지)이 모두 있다', () => {
  // given
  const dir = path.join(__dirname, '../../main/resources/static');
  for (const q of app.QUESTS) {
    const s = app.SCENES[q.key];
    // when / then
    assert.ok(fs.existsSync(path.join(dir, s.video + '.mp4')), s.video);
    assert.ok(fs.existsSync(path.join(dir, s.video + '.jpg')), s.video);
  }
  for (const pose of Object.keys(app.POSE)) {
    assert.ok(fs.existsSync(path.join(dir, app.poseSrc(pose, false))), pose);
    assert.ok(fs.existsSync(path.join(dir, app.poseSrc(pose, true))), pose);
  }
});

test('Given 소개 영상 플레이리스트(코디·사업 소개), When ended가 오면, Then 클립 수만큼 끝나야 첫 바퀴 완료다', () => {
  // given / when / then
  assert.equal(app.firstLoopDone(1, 2), false);
  assert.equal(app.firstLoopDone(2, 2), true);
  assert.equal(app.firstLoopDone(1, 0), true);
});

test('Given 홈 템플릿, When 말 칩을 보면, Then 장면 세 개와 같은 키이고 새 스크립트가 연결돼 있다', () => {
  // given
  const html = fs.readFileSync(path.join(__dirname, '../../main/resources/templates/public/landing_codi.html'), 'utf8');
  // when
  const keys = [...html.matchAll(/data-codi-say="(\w+)"/g)].map((m) => m[1]);
  // then
  assert.deepEqual(keys, app.QUESTS.map((q) => q.key));
  assert.match(html, /\/js\/f2r_home_codi_app\.js/);
  assert.doesNotMatch(html, /f2r_home_codi_live/);
});

test('Given 여러 화면 크기, When 크게 보기 창 크기를 계산하면, Then 세로 9:16이고 화면 안에 들어간다', () => {
  for (const [w, h] of [[320, 568], [390, 844], [1280, 800], [1920, 1080]]) {
    // given / when
    const sz = app.viewerSize(w, h);
    // then
    assert.ok(Math.abs(sz.width / sz.height - 9 / 16) < 0.01, `${w}x${h}`);
    assert.ok(sz.width <= w - 32 + 1 && sz.height <= h - 120 + 1, `${w}x${h} fits`);
  }
});
