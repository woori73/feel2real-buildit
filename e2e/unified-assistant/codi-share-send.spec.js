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

test('given phone_share 위임 카드 when 두 비서에게 공유 후 답을 추가하면 then 직전 위임의 두 자료가 연결됨', async ({page}) => {
  await android(page);
  const state = await open(page,{width:390,phoneCard:{id:'sample-delegation',type:'PHONE_ACTION',
    status:'phone_share',summary:'공개 설명회 일정 조사',phone:{app:'ASSISTANTS',action:'DELEGATE',target:'',message:task,record:'false'}}});
  await page.evaluate(() => { window.codiPhoneReady = true; });
  await say(page,'비서들에게 공개 설명회 일정을 맡겨 줘');
  const button = page.getByRole('button',{name:'공유로 보내기'});
  await expect(page.getByRole('button',{name:'휴대폰에서 직접 실행'})).toBeVisible();
  await button.click();
  await expect(button).toBeEnabled();
  const first = '51111111-1111-4111-8111-111111111111';
  await button.click();
  await expect(button).toBeEnabled();
  expect(await page.evaluate(() => window.shareCalls)).toEqual(['[코디 위임] ' + task,'[코디 위임] ' + task]);
  expect(await page.evaluate(() => window.directCalls)).toEqual([]);
  const dialog = page.getByRole('dialog',{name:'공유받은 글'});
  for (const [source,id,text] of [
    ['비서 A',first,'공개 설명회는 금요일 오후입니다.'],
    ['비서 B','52222222-2222-4222-8222-222222222222','가명 문화센터 설명회는 금요일입니다.']
  ]) {
    await page.evaluate(async item => {
      window.incoming = item;
      await window.showIncoming();
    },{id,text});
    await dialog.getByRole('combobox').selectOption(source);
    await dialog.getByRole('button',{name:'대화에 추가'}).click();
    await expect(dialog).toBeHidden();
  }
  expect(state.calls.at(-1)).toMatchObject({conversationId:room,sharedMaterial:{source:'비서 B',peerRequestId:first}});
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
