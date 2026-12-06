#!/usr/bin/env node
// 코디 인강 모션 그래픽 녹화: 칠판 HTML을 시각표에 맞춰 한 프레임씩 멈춰 찍는다(실시간 녹화가 아니라 목소리와 정확히 맞음).
// 사용: node record.js --html board.html --timeline timeline.json --out frames [--fps 30]
// 칠판 HTML 계약: window.TL(시각표)을 읽고, 준비되면 window.READY=true, window.seek(초)로 그 순간을 그린다.
//                 효과음 시각은 window.SFX=[{t, type}]로 남긴다 → frames/sfx.json (build_video.py가 씀)
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

function args(argv) {
  const a = { fps: 30 };
  for (let i = 2; i < argv.length; i += 2) a[argv[i].replace(/^--/, '')] = argv[i + 1];
  if (!a.html || !a.timeline || !a.out) throw new Error('--html, --timeline, --out 이 필요합니다');
  a.fps = Number(a.fps);
  return a;
}

(async () => {
  const a = args(process.argv);
  const TL = JSON.parse(fs.readFileSync(a.timeline, 'utf8'));
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
  await page.addInitScript(t => { window.TL = t; }, TL);
  page.on('pageerror', e => { console.error('칠판 오류:', e.message); process.exitCode = 1; });
  await page.goto('file://' + path.resolve(a.html));
  await page.waitForFunction(() => window.READY, null, { timeout: 60000 });  // 글꼴 로딩 포함
  fs.rmSync(a.out, { recursive: true, force: true });
  fs.mkdirSync(a.out, { recursive: true });
  fs.writeFileSync(path.join(a.out, 'sfx.json'), JSON.stringify(await page.evaluate(() => window.SFX || [])));
  const n = Math.ceil(TL.total * a.fps);
  for (let f = 0; f < n; f++) {
    await page.evaluate(x => window.seek(x), f / a.fps);
    await page.screenshot({ path: path.join(a.out, String(f).padStart(5, '0') + '.jpg'), type: 'jpeg', quality: 88 });
  }
  await browser.close();
  console.log(JSON.stringify({ frames: n, fps: a.fps }));
})().catch(e => { console.error(e.message); process.exit(1); });
