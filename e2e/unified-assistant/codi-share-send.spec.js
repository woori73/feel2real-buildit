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
        assistants:async () => ({list:Array.from({length:window.tenAssistants?10:2},(_,i)=>i+1)
          .map(slot => ({slot,source:'비서 '+slot,label:slot===1&&window.firstLabel?window.firstLabel:'가명 '+slot,durableReceipt:true}))}),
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
  const rows = [], reviews = [], notices = [];
  await page.route('**/codi-agent/delegations**',async route => {
    const req = route.request(), path = new URL(req.url()).pathname.split('/'), op = path.at(-1);
    if (req.method() === 'GET') return route.fulfill({json:rows});
    if (op === 'delegations') {
      const entry = req.postDataJSON();
      if (!rows.some(r=>r.id===entry.id)) rows.push({...entry,state:'WAITING',sent:new Date().toISOString()});
    } else if (op === 'review') {
      reviews.push(req.postDataJSON());
      rows.find(r=>r.id===path.at(-2)).state='RETURNED';
      return route.fulfill({json:{report:'확인됨 · 공개 시간표 (비서 1)\n확인 필요 · 잔여 좌석'}});
    } else if (op === 'notify') {
      const first = !notices.includes(path.at(-2)); if(first) notices.push(path.at(-2));
      return route.fulfill({json:first});
    } else if (op === 'dismiss') {
      const index = rows.findIndex(r=>r.id===path.at(-2)); if (index >= 0) rows.splice(index,1);
    }
    return route.fulfill({status:204});
  });
  await say(page,trip);
  return {state,rows,reviews,notices};
}
async function receive(page) {
  await page.evaluate(async () => {
    window.incoming = {id:crypto.randomUUID(),text:'공개 시간표 오전 9시',origin:'share'};
    await window.showIncoming();
  });
  return page.getByRole('dialog',{name:'공유받은 글'});
}

test('given 비서 1 등록 when 다음 주 토요일 대전 당일치기 알아서 준비해줘 then 계획과 안전 문구가 든 공유 입력, 보내기는 원장 한 번', async ({page}) => {
  const {rows} = await fixture(page);
  await expect(page.getByText('대전 당일치기 교통과 일정 조사',{exact:true})).toBeVisible();
  await expect(page.getByRole('button',{name:'휴대폰에서 직접 실행'})).toHaveCount(0);
  await page.getByRole('button',{name:'가명 1에 맡기기'}).click();
  await expect(page.getByText(/가명 1에게 맡긴 일: .* — 결과를 받으면 여기에 보입니다/)).toBeVisible();
  expect(await page.evaluate(()=>window.handoffs)).toMatchObject([{source:'비서 1',text:'[코디 위임] '+instruction}]);
  expect(await page.evaluate(()=>window.directCalls)).toEqual([]);
  expect(rows[0]).not.toHaveProperty('text');
  expect(JSON.stringify(rows)).not.toContain('가명 1');
});

test('given 비서 열 곳 등록 when 한 비서에게 맡길 카드 then 큰 단추 하나·안내 한 줄·나머지는 다른 비서 접기', async ({page}) => {
  await page.addInitScript(() => { window.tenAssistants = true; });
  await fixture(page);
  const card = page.locator('[data-card="91111111-1111-4111-8111-111111111111"]');
  const main = card.getByRole('button',{name:'가명 1에 맡기기'});
  await expect(main).toBeVisible();
  await expect(main).toHaveClass(/codi-primary/);
  // 안내는 한 줄: 앱·대상을 고르라는 말, 「비서 앱이 열리면」 반복 없음
  await expect(card).toContainText('누르면 가명 1에 지시가 채워져요 · 보내기만 눌러 주세요');
  await expect(card).not.toContainText('받을 앱과 대상');
  await expect(card).not.toContainText('비서 앱이 열리면');
  // 나머지 비서와 공유창은 접혀 있다
  const fold = card.locator('details.codi-handoff-fold');
  await expect(fold.locator('summary')).toHaveText('다른 비서');
  await expect(card.getByRole('button',{name:'가명 5에 맡기기'})).toBeHidden();
  await expect(card.getByRole('button',{name:'공유로 보내기'})).toBeHidden();
  await fold.locator('summary').click();
  await expect(fold.getByRole('button')).toHaveCount(10); // 공유로 보내기 + 가명 2~10
  await main.click();
  await page.waitForFunction(()=>window.handoffs?.length===1);
  expect(await page.evaluate(()=>window.handoffs)).toMatchObject([{source:'비서 1',text:'[코디 위임] '+instruction}]);
});

test('given Claude 등록 when Claude에게 맡길 카드 then 사용자 Claude 요금제로 이어서 한다는 한 줄', async ({page}) => {
  await page.addInitScript(() => { window.firstLabel = 'Claude'; });
  await fixture(page);
  const card = page.locator('[data-card="91111111-1111-4111-8111-111111111111"]');
  await expect(card.getByRole('button',{name:'Claude에 맡기기'})).toBeVisible();
  await expect(card).toContainText('Claude에서 이어서 합니다 · 내 Claude 요금제로 처리');
});

test('given 비서 1이 결과를 공유로 돌려줌 when 코디가 받음 then 자동 짝짓기와 확인됨·확인 필요 검토 한 장, 붙여넣기 0번', async ({page}) => {
  const {reviews,rows,state} = await fixture(page);
  await page.getByRole('button',{name:'가명 1에 맡기기'}).click();
  await expect(page.getByText(/결과를 받으면 여기에 보입니다/)).toBeVisible();
  const dialog = await receive(page);
  // Single unambiguous public result is reviewed on receipt, without pasting or another click.
  await expect(dialog).toBeHidden();
  await expect(page.locator('#codiDelegationCards section')).toHaveCount(1);
  await expect(page.locator('#codiDelegationCards')).toContainText('확인 필요');
  expect(reviews).toHaveLength(1);
  expect(state.calls).toHaveLength(1); // 돌아온 원문은 대화 저장 API로 보내지 않는다.
});

test('given 맡긴 일 when 진행 카드 then 지시 첫 줄 한 줄·분류 낱말 없음·기다리는 중에도 취소', async ({page}) => {
  // 「Claude · 공개조사 · 맡김 · 결과 기다리는 중」이 무슨 뜻인지 알 수 없던 일(2026-12-11)
  const {rows} = await fixture(page);
  await page.getByRole('button',{name:'가명 1에 맡기기'}).click();
  const cards = page.locator('#codiDelegationCards');
  await expect(cards.locator('p').first())
    .toHaveText('가명 1에게 맡긴 일: 대전 당일치기 교통과 일정을 조사해 주세요. — 결과를 받으면 여기에 보입니다');
  await expect(cards).not.toContainText('일정조사');
  await expect(cards).not.toContainText('공개조사');
  await cards.getByRole('button',{name:'취소',exact:true}).click();
  await expect(cards.locator('section')).toHaveCount(0);
  expect(rows).toHaveLength(0);
});

test('given 30분 무응답 when 진행 카드 then 다시 열기·다른 비서·취소, 알림 1번',async ({page}) => {
  const {rows,notices} = await fixture(page);
  await page.getByRole('button',{name:'가명 1에 맡기기'}).click();
  await expect(page.getByText(/결과를 받으면 여기에 보입니다/)).toBeVisible();
  rows[0].state='EXPIRED'; rows[0].sent=new Date(Date.now()-1800000).toISOString();
  await page.reload();
  for(const name of ['다시 열기','다른 비서에 맡기기','취소'])
    await expect(page.locator('#codiDelegationCards').getByRole('button',{name,exact:true})).toBeVisible();
  await expect(page.locator('#codiDelegationNote')).toContainText('아직 도착하지');
  await page.reload();
  await expect(page.locator('#codiDelegationCards')).toContainText('30분');
  expect(notices).toHaveLength(1);
});

test('given 두 비서 대기 when 역순으로 공유 then 사람이 고른 출처로 같은 계획의 두 답을 비교',async ({page}) => {
  const {rows,reviews} = await fixture(page,true);
  for (const slot of [1,2]) {
    // 두 번째 비서는 「다른 비서」 접기 안에 있다.
    if (slot === 2) await page.locator('.codi-handoff-fold summary').click();
    await page.getByRole('button',{name:'가명 '+slot+'에 맡기기'}).click();
    await expect(page.getByText(new RegExp('가명 '+slot+'에게 맡긴 일: '))).toBeVisible();
  }
  for (const slot of [2,1]) {
    const dialog = await receive(page);
    if (slot === 2) {
      await expect(dialog.getByRole('button',{name:'대화에 추가'})).toBeDisabled();
      await dialog.getByRole('combobox').selectOption(rows[1].id);
      await dialog.getByRole('button',{name:'대화에 추가'}).click();
    }
    await expect(dialog).toBeHidden();
  }
  expect(reviews[1]).toMatchObject({peerId:rows[1].id,peerText:reviews[0].text});
});

test('given 비서 앱을 연 뒤 WebView 재생성 when 코디로 복귀 then 최초 시각의 진행 카드 하나를 복원',async ({page}) => {
  const {rows} = await fixture(page);
  await page.evaluate(()=>{window.recreateDuringShare=true;});
  await page.getByRole('button',{name:'가명 1에 맡기기'}).click();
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
  // 카드 단추는 승인·취소 두 개. 초안 공유는 카드 바로 아래 줄에 있다.
  await expect(page.locator('.codi-work-card').getByRole('button')).toHaveText(['승인하고 저장','초안 취소']);
  const draft = page.locator('.codi-draft-share').getByRole('button',{name:'공유',exact:true});
  await draft.click();
  await expect(draft).toBeEnabled();
  await draft.click();
  expect(state.rows()).toBe(0);
  expect(await page.evaluate(() => window.shared)).toEqual(Array(2).fill('금요일 휴원 안내\n금요일은 휴원합니다.'));
  await page.getByRole('button',{name:'초안 취소'}).click();
  await expect(page.getByText('초안을 취소했습니다. 기록하지 않았습니다.',{exact:true})).toBeVisible();
  // 승인 버튼 결과 문구에는 따로 「공유」 줄을 붙이지 않는다(원장 실사용 2026-12-11).
  await expect(page.locator('.codi-share-row:not(.codi-draft-share)')).toHaveCount(0);
  expect(await page.evaluate(() => window.shared)).toHaveLength(2);
});
