const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '../../../plugins/hakwon-helper');
const skillsDir = path.join(root, 'skills');
const skills = fs.readdirSync(skillsDir);
const read = (p) => fs.readFileSync(p, 'utf8');
const mdFiles = (dir) =>
  fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) return mdFiles(p);
    return e.name.endsWith('.md') ? [p] : [];
  });

test('작업마다 폴더 이름과 name이 같고 설명에 원장이 할 말이 있다', () => {
  for (const s of skills) {
    // given
    const text = read(path.join(skillsDir, s, 'SKILL.md'));
    // when
    const head = text.split('---')[1];
    // then
    assert.match(head, new RegExp(`^name: ${s}$`, 'm'), s);
    assert.match(head, /description: >\n[\s\S]*「[^」]+」/, s);
  }
});

test('안내 작업의 표가 모든 작업을 가리킨다', () => {
  // given
  const guide = read(path.join(skillsDir, 'academy-guide', 'SKILL.md'));
  // when
  const missing = skills.filter((s) => s !== 'academy-guide' && !guide.includes(`| ${s} |`));
  // then
  assert.deepStrictEqual(missing, []);
});

test('문서 안의 파일 링크가 실제로 있다', () => {
  for (const f of mdFiles(root)) {
    // given
    const links = [...read(f).matchAll(/\]\((?!https?:)([^)#]+)\)/g)].map((m) => m[1]);
    // when
    const broken = links.filter((l) => !fs.existsSync(path.join(path.dirname(f), l)));
    // then
    assert.deepStrictEqual(broken, [], f);
  }
});

test('엔진 내부 도구 이름을 밖으로 내놓지 않는다', () => {
  for (const f of mdFiles(root)) {
    // given
    const text = read(f);
    // when
    const leaked = text.match(/\b(f2r|codi|newstart|studio|testprep)_[a-z_]+|\bsave_[a-z_]+/g);
    // then
    assert.strictEqual(leaked, null, f);
  }
});

test('장부 수집은 로그인만 원장에게 맡기고 화면을 긁지 않는다', () => {
  // given
  const text = read(path.join(skillsDir, 'ledger-collect', 'SKILL.md'));
  // when
  const rules = ['**로그인 하나**', '엑셀 내려받기 단추', '표 화면을 긁어 옮기지 않는다', '다르면 저장하지 않는다', '묻지도, 읽지도, 대신 넣지도'];
  // then
  assert.deepStrictEqual(rules.filter((r) => !text.includes(r)), []);
});

test('수강료 확인은 파일을 달라고 하기 전에 스스로 읽는다', () => {
  // given
  const text = read(path.join(skillsDir, 'tuition-check', 'SKILL.md'));
  // when
  const asksFirst = text.includes('청구표를 올리거나');
  // then
  assert.strictEqual(asksFirst, false);
  assert.match(text, /묻지 않고 \*\*바로\*\* 읽는다/);
});
