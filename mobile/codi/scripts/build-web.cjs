const fs = require('node:fs');
const path = require('node:path');

function resolveOrigin(value = 'https://feel2real.co.kr') {
  const url = new URL(value);
  if (url.protocol !== 'https:' || url.username || url.password || url.href !== `${url.origin}/`) {
    throw new Error('F2R_CODI_ORIGIN must be an HTTPS origin without credentials, a path, a query or a fragment.');
  }
  return url.origin;
}

// 채무조정앱(회원용)은 이름과 첫 화면이 다르다. 네이티브 쪽은 -PcodiApp=member.
const APPS = {
  codi: { id: 'kr.co.feel2real.codi', name: '코디', entry: '/codi' },
  member: { id: 'kr.co.feel2real.newstart', name: 'F2R 채무조정', entry: '/codi/in?app=1' }
};

function build(root, value, kind = 'codi') {
  const app = APPS[kind];
  if (!app) throw new Error('F2R_APP must be codi or member.');
  const origin = resolveOrigin(value);
  const buildDir = path.join(root, '.build');
  const webDir = path.join(buildDir, 'www');
  fs.mkdirSync(webDir, { recursive: true });
  fs.cpSync(path.join(root, 'www'), webDir, { recursive: true });
  const entry = `${origin}${app.entry}`;
  fs.writeFileSync(path.join(webDir, 'entry.js'), `const codiEntry = ${JSON.stringify(entry)};\n`);
  fs.writeFileSync(path.join(buildDir, 'target.json'), JSON.stringify({ origin, id: app.id, name: app.name }) + '\n');
  if (kind === 'member') {
    for (const page of ['index.html', 'offline.html', 'load-error.html']) {
      const file = path.join(webDir, page);
      const html = fs.readFileSync(file, 'utf8');
      fs.writeFileSync(file, html.replaceAll('F2R 코디', app.name).replace('코디를 여는', '앱을 여는').replace('코디에 연결', app.name + '에 연결')
        .replace('연결 상태와 학원 계정의 접근 권한을', '인터넷 연결을').replaceAll('코디로 돌아가', '처음으로 돌아가'));
    }
  }
  return entry;
}

if (require.main === module) console.log(build(path.resolve(__dirname, '..'), process.env.F2R_CODI_ORIGIN, process.env.F2R_APP));
module.exports = { build, resolveOrigin };
