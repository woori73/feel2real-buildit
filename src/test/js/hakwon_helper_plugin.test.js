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
