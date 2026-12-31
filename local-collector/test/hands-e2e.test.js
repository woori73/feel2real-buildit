// 연습 사이트에서 끝까지: 창 열기 → (사람 대신 시험이 로그인) → 기간 넣기 → 조회 → 엑셀 → 건수·합계 맞추기.
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { chromium } from 'playwright';
import { BrowserHands } from '../src/hands/browserHands.js';

const xlsx = fs.readFileSync(new URL('./fixtures/approvals.xlsx', import.meta.url));
const LOGIN = '<h1>로그인</h1><label>비밀번호<input type="password" id="pw"></label><button onclick="location=\'/main\'">로그인</button>';
const MAIN = `<a href="#">로그아웃</a><button>계좌 이체</button><iframe src="/frame" width="900" height="600"></iframe>`;
const FRAME = `<label>시작일<input id="from" type="date"></label><label>종료일<input id="to" type="date"></label>
<button onclick="if(from.value&&to.value)r.hidden=false">조회</button><div id="r" hidden><p>총 3건 합계 350,000원</p>
<table><tbody>${[1, 2, 3, 4].map((n) => `<tr><td>비밀거래${n}</td><td>a</td><td>b</td><td><a href="#">상세</a></td></tr>`).join('')}</tbody></table>
<button onclick="if(confirm('엑셀로 다운로드 하시겠습니까?'))location='/file'">엑셀 다운로드</button></div>`;

async function setup(t) {
  const server = http.createServer((req, res) => {
    if (req.url === '/file') {
      res.setHeader('content-disposition', 'attachment; filename="a.xlsx"');
      res.end(xlsx);
      return;
    }
    res.setHeader('content-type', 'text/html; charset=utf-8');
    res.end({ '/': LOGIN, '/main': MAIN, '/frame': FRAME }[req.url] ?? '');
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const downloadDir = fs.mkdtempSync(path.join(os.tmpdir(), 'hands-'));
  const hands = new BrowserHands(await chromium.launch(), { downloadDir, allowLoopback: true });
  t.after(async () => { await hands.close(); server.close(); fs.rmSync(downloadDir, { recursive: true, force: true }); });
  await hands.open(`http://127.0.0.1:${server.address().port}/`);
  return hands;
}

test('로그인 전에는 손이 아무것도 누르거나 읽지 못한다', async (t) => {
  // given
  const hands = await setup(t);
  // when / then
  await assert.rejects(hands.look(), /LOGIN_IS_FOR_THE_PERSON/);
  await assert.rejects(hands.click('e1'), /LOGIN_IS_FOR_THE_PERSON/);
  assert.equal((await hands.waitLogin(100)).status, 'WAITING_FOR_LOGIN');
});

test('사람이 로그인하면 조회부터 파일 대조까지 손이 끝낸다', async (t) => {
  // given
  const hands = await setup(t);
  await hands.page.fill('#pw', '사람만-아는-값');
  await hands.page.click('text=로그인 >> visible=true >> nth=-1');
  assert.equal((await hands.waitLogin(5000)).status, 'LOGGED_IN');
  // when
  const ref = (view, label) => view.controls.find((c) => c.label === label).ref;
  const first = await hands.look();
  await hands.fill(ref(first, '시작일'), '2026-12-11');
  await hands.fill(ref(first, '종료일'), '2026-12-23');
  const result = await hands.click(ref(first, '조회'));
  const file = await hands.download(ref(result, '엑셀 다운로드'), { count: '3', total: '350,000' });
  // then
  assert.deepEqual(result.facts, ['총 3건 합계 350,000원']);
  assert.equal(JSON.stringify(result).includes('비밀거래'), false);
  assert.equal(JSON.stringify(result).includes('사람만-아는-값'), false);
  assert.equal(file.matched, true);
  assert.equal(JSON.parse(fs.readFileSync(file.rowsFile, 'utf8')).rows.length, 3);
});

test('로그인 뒤에도 이체 단추는 누르지 않는다', async (t) => {
  // given
  const hands = await setup(t);
  await hands.page.click('button');
  await hands.waitLogin(5000);
  const view = await hands.look();
  // when
  const press = hands.click(view.controls.find((c) => c.label === '계좌 이체').ref);
  // then
  await assert.rejects(press, /NOT_ALLOWED_BUTTON/);
});
