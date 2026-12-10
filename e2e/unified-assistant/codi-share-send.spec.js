const {test} = require('@playwright/test');
const {open, say, expect} = require('./codi-agent-fixture.cjs');

const task = '가명 문화센터의 공개 설명회 일정을 찾아 주세요.';
const room = '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea';

async function android(page) {
  await page.addInitScript(() => {
    window.shareCalls = [];
    window.directCalls = [];
    window.codiPhoneAction = (...args) => window.directCalls.push(args);
    window.Capacitor = {getPlatform:() => 'android', isPluginAvailable:name => name === 'CodiShare',
      Plugins:{CodiShare:{
        assistants:async () => ({list:[1,2,3].map(slot => ({slot,routeKey:'test-route-'+slot,source:'비서 '+slot,label:'가명 '+slot,durableReceipt:true}))}),
        launchReceipt:async ({id,ack}) => {
          const key='test-intent/'+id, t=localStorage.getItem(key);
          if(ack) localStorage.removeItem(key);
          return {opened:!!t,openedAt:Number(t)};
        },
        handoff:async payload => {
          (window.handoffs ||= []).push(payload); localStorage.setItem('test-intent/'+payload.id, String(Date.now()));
          if(window.recreateDuringShare) await new Promise(()=>{});
        },
        open:async ({text}) => {
          window.shareCalls.push(text);
          if (window.failShare) throw Error();
        },
        peek:async () => window.incoming || {},
        dismiss:async () => { window.incoming = null; },
        addListener:async (_, show) => { window.showIncoming = show; }
      }}};
  });
}

test('given phone_share_only when Android 공유 실패 후 다시 누르면 then 같은 문장으로 공유창만 열림', async ({page}, info) => {
  await android(page);
  const message = '금요일은 휴강입니다. 다음 수업에서 만나요.';
  const state = await open(page,{width:390,height:844,phoneCard:{id:'sample-send',type:'PHONE_ACTION',
    status:'phone_share_only',summary:'코디 시연방\n' + message,
    phone:{app:'KAKAOTALK',action:'SEND',target:'코디 시연방',message,record:'false'}}});
  await say(page,'휴강 안내를 시연방에 공유해 줘');
  const button = page.getByRole('button',{name:'공유로 보내기',exact:true});
  await expect(button).toBeVisible();
  await expect(page.getByRole('button',{name:'휴대폰에서 직접 실행'})).toHaveCount(0);
  expect(await page.evaluate(() => window.shareCalls)).toEqual([]);
  await button.scrollIntoViewIfNeeded();
  await page.screenshot({path:info.outputPath('share-send-390.png')});
  await page.evaluate(() => { window.failShare = true; });
  await button.click();
  await expect(page.getByText('공유창을 열지 못했어요. 다시 눌러 주세요.')).toBeVisible();
  await page.evaluate(() => { window.failShare = false; });
  await button.click();
  await expect(button).toBeEnabled();
  expect(await page.evaluate(() => window.shareCalls)).toEqual([message,message]);
  expect(await page.evaluate(() => window.directCalls)).toEqual([]);
  expect(state.calls).toHaveLength(1);
});

const trip = '다음 주 토요일 대전 당일치기 알아서 준비해줘';
const instruction = '대전 당일치기 교통과 일정을 조사해 주세요.\n찾기·정리만, 보내기·결제·예약·삭제 금지';
async function fixture(page, two = false) {
  await android(page);
  const state = await open(page,{width:390,phoneCard:{id:'91111111-1111-4111-8111-111111111111',
    type:'PHONE_ACTION',status:'phone_share_only',summary:'대전 당일치기 교통과 일정 조사',
    phone:{app:two?'ASSISTANTS':'ASSISTANT_A',action:'DELEGATE',target:'',message:instruction}}});
  const rows = [], reviews = [], notices = [], consents = [];
  await page.route('**/codi-agent/delegations**',async route => {
    const req = route.request(), path = new URL(req.url()).pathname.split('/'), op = path.at(-1);
    if (req.method() === 'GET')
      return route.fulfill({json:op === 'history' ? rows.filter(r=>r.shared) : rows.filter(r=>!r.dismissed)});
    if (op === 'consent') {
      const entry = req.postDataJSON(), fields = ['요청 문장','날짜·시간','지역·장소'];
      consents.push(entry);
      for (const target of entry.targets)
        rows.push({...target,room:entry.room,card:entry.card,summary:entry.summary,
          consentId:entry.id,fields,state:'APPROVED',sent:new Date().toISOString()});
      return route.fulfill({json:fields});
    }
    if (op === 'delegations') {
      const entry = req.postDataJSON();
      const row = rows.find(r=>r.id===entry.id);
      Object.assign(row,{state:'WAITING',shared:true,sent:new Date().toISOString()});
    } else if (op === 'review') {
      reviews.push(req.postDataJSON());
      rows.find(r=>r.id===path.at(-2)).state='RETURNED';
      const reply = reviews.at(-1);
      const report = reply.peers.length === 2
        ? '| 항목 | 비서 1 | 비서 2 | 비서 3 | 일치·차이 |\n| --- | --- | --- | --- | --- |\n| 공개 시간표 | 오전 | 오전 | 오후 | 일부 일치 |'
        : '확인됨 · 공개 시간표 (비서 1)\n확인 필요 · 잔여 좌석';
      return route.fulfill({json:{report}});
    } else if (op === 'notify') {
      const first = !notices.includes(path.at(-2)); if(first) notices.push(path.at(-2));
      return route.fulfill({json:first});
    }
    return route.fulfill({status:204});
  });
  await say(page,trip);
  return {state,rows,reviews,notices,consents};
}
async function receive(page) {
  await page.evaluate(async () => {
    window.incoming = {id:crypto.randomUUID(),text:'공개 시간표 오전 9시',origin:'share'};
    await window.showIncoming();
  });
  return page.getByRole('dialog',{name:'공유받은 글'});
}

test('given 비서 1 등록 when 다음 주 토요일 대전 당일치기 알아서 준비해줘 then 계획과 안전 문구가 든 공유 입력, 보내기는 원장 한 번', async ({page}) => {
  const {rows,consents} = await fixture(page);
  await expect(page.getByText('대전 당일치기 교통과 일정 조사',{exact:true})).toBeVisible();
  await expect(page.getByRole('button',{name:'휴대폰에서 직접 실행'})).toHaveCount(0);
  await page.getByRole('button',{name:'한 번 승인하고 넘기기'}).click();
  await expect(page.getByText(/가명 1 · 일정조사 · 공유창에 전달/)).toBeVisible();
  expect(consents).toHaveLength(1);
  await page.getByText('외부 비서 전달 이력',{exact:true}).click();
  await expect(page.locator('#codiDelegationCards')).toContainText('가명 1 · 일정 조사 · 요청 문장');
  expect(await page.evaluate(()=>window.handoffs)).toMatchObject([{source:'비서 1',text:'[코디 위임] '+instruction}]);
  expect(await page.evaluate(()=>window.directCalls)).toEqual([]);
  expect(rows[0]).not.toHaveProperty('text');
  expect(JSON.stringify(rows)).not.toContain('가명 1');
});

test('given 비서 1이 결과를 공유로 돌려줌 when 코디가 받음 then 자동 짝짓기와 확인됨·확인 필요 검토 한 장, 붙여넣기 0번', async ({page}) => {
  const {reviews,rows,state} = await fixture(page);
  await page.getByRole('button',{name:'한 번 승인하고 넘기기'}).click();
  await expect(page.getByText(/결과 기다리는 중/)).toBeVisible();
  const dialog = await receive(page);
  // Single unambiguous public result is reviewed on receipt, without pasting or another click.
  await expect(dialog).toBeHidden();
  await expect(page.locator('#codiDelegationCards section')).toHaveCount(1);
  await expect(page.locator('#codiDelegationCards')).toContainText('확인 필요');
  expect(reviews).toHaveLength(1);
  expect(state.calls).toHaveLength(1); // 돌아온 원문은 대화 저장 API로 보내지 않는다.
});

test('given 30분 무응답 when 진행 카드 then 다시 열기·다른 비서·취소, 알림 1번',async ({page}) => {
  const {rows,notices} = await fixture(page);
  await page.getByRole('button',{name:'한 번 승인하고 넘기기'}).click();
  await expect(page.getByText(/결과 기다리는 중/)).toBeVisible();
  rows[0].state='EXPIRED'; rows[0].sent=new Date(Date.now()-1800000).toISOString();
  await page.reload();
  for(const name of ['다시 열기','다른 비서에 맡기기','취소'])
    await expect(page.locator('#codiDelegationCards').getByRole('button',{name,exact:true})).toBeVisible();
  await expect(page.locator('#codiDelegationNote')).toContainText('아직 도착하지');
  await page.reload();
  await expect(page.locator('#codiDelegationCards')).toContainText('30분');
  expect(notices).toHaveLength(1);
});

test('given 비서 세 곳 when 한 번 승인해 차례로 열고 답을 돌려받으면 then 전달 이력과 비교 표',async ({page}, info) => {
  const {rows,reviews,consents} = await fixture(page,true);
  expect(await page.evaluate(()=>window.handoffs)).toBeUndefined();
  for (const slot of [1,2,3]) await page.getByRole('checkbox',{name:'가명 '+slot}).check();
  await expect(page.getByText(/넘기는 항목.*요청 문장.*날짜·시간/)).toBeVisible();
  await page.screenshot({path:info.outputPath('assistant-consent-390.png')});
  await page.getByRole('button',{name:'한 번 승인하고 넘기기'}).click();
  for (const slot of [1,2,3]) {
    if (slot > 1) {
      await page.locator('#codiDelegationCards section').filter({hasText:new RegExp('가명 '+slot+' · 일정조사')})
        .getByRole('button',{name:'승인한 비서 열기'}).click();
    }
    await expect(page.getByText(new RegExp('가명 '+slot+' · 일정조사 · 공유창에 전달'))).toBeVisible();
  }
  expect(consents).toHaveLength(1);
  expect(consents[0].targets).toHaveLength(3);
  expect(JSON.stringify(consents)).not.toContain('가명 1','가명 2','가명 3');
  for (const slot of [3,2,1]) {
    const dialog = await receive(page);
    if (slot !== 1) {
      await expect(dialog.getByRole('button',{name:'대화에 추가'})).toBeDisabled();
      await dialog.getByRole('combobox').selectOption(rows[slot - 1].id);
      await dialog.getByRole('button',{name:'대화에 추가'}).click();
    }
    await expect(dialog).toBeHidden();
  }
  await expect(page.getByRole('table',{name:'외부 비서 답변 비교'})).toContainText('일부 일치');
  expect(reviews[2].peers.map(peer=>peer.id)).toEqual(expect.arrayContaining([rows[1].id,rows[2].id]));
});

test('given 비서 앱을 연 뒤 WebView 재생성 when 코디로 복귀 then 최초 시각의 진행 카드 하나를 복원',async ({page}) => {
  const {rows} = await fixture(page);
  await page.evaluate(()=>{window.recreateDuringShare=true;});
  await page.getByRole('button',{name:'한 번 승인하고 넘기기'}).click();
  await page.waitForFunction(()=>window.handoffs?.length===1);
  const id=await page.evaluate(()=>window.handoffs[0].id);
  await page.reload();
  await expect(page.locator('#codiDelegationCards section')).toHaveCount(1);
  expect(rows.map(r=>r.id)).toEqual([id]);
  expect(await page.evaluate(()=>window.handoffs)).toBeUndefined();
});

test('given 웹 초안과 일반 답 when 공유를 취소하고 재시도하면 then 보이는 글만 공유하고 승인하지 않음', async ({page}) => {
  await page.addInitScript(() => {
    window.shared = [];
    Object.defineProperty(navigator,'share',{value:async ({text}) => {
      window.shared.push(text);
      if (window.shared.length === 1) throw new DOMException('취소','AbortError');
    }});
  });
  const state = await open(page,{width:390,notice:true});
  await say(page,'금요일 휴원 안내문');
  const draft = page.locator('.codi-work-card').getByRole('button',{name:'공유',exact:true});
  await draft.click();
  await expect(draft).toBeEnabled();
  await draft.click();
  expect(state.rows()).toBe(0);
  expect(await page.evaluate(() => window.shared)).toEqual(Array(2).fill('금요일 휴원 안내\n금요일은 휴원합니다.'));
  await page.getByRole('button',{name:'초안 취소'}).click();
  await expect(page.getByText('초안을 취소했습니다. 기록하지 않았습니다.',{exact:true})).toBeVisible();
  await page.locator('.codi-share-row').last().getByRole('button',{name:'공유',exact:true}).click();
  expect(await page.evaluate(() => window.shared.at(-1))).toBe('초안을 취소했습니다. 기록하지 않았습니다.');
});
