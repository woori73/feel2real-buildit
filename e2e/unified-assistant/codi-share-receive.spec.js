const {test} = require('@playwright/test');
const {open, expect} = require('./codi-agent-fixture.cjs');

async function receive(page, item) {
  await page.addInitScript(item => {
    let pending = item;
    window.Capacitor = {isPluginAvailable:name => name === 'CodiShare',
      Plugins:{CodiShare:{peek:async()=>pending || {}, dismiss:async()=>{pending=null;},
        addListener:async()=>({remove(){}})}}};
  }, {id:'51111111-1111-4111-8111-111111111111', ...item});
  return open(page,{width:390,height:844});
}

test('given 공유받은 글 when 개인정보를 가리고 확인 then 자료로만 한 번 저장', async ({page}, info) => {
  const state = await receive(page,{text:'가명 학생 연락처 010-0000-0000'});
  const dialog = page.getByRole('dialog',{name:'공유받은 글'});
  await expect(dialog).toBeVisible();
  await expect(dialog.getByText(/먼저 가려 주세요/)).toBeVisible();
  await expect(dialog.getByRole('button',{name:'대화에 추가'})).toBeDisabled();
  expect(state.calls).toHaveLength(0);
  await dialog.getByRole('textbox').fill('예시 문화센터의 공개 설명회는 금요일입니다.');
  await page.screenshot({path:info.outputPath('share-receive-390.png')});
  await dialog.getByRole('button',{name:'대화에 추가'}).click();
  await expect(dialog).toBeHidden();
  expect(state.calls).toHaveLength(1);
  expect(state.calls[0]).toMatchObject({message:'공유받은 글\n예시 문화센터의 공개 설명회는 금요일입니다.',
    sharedMaterial:{source:'공유 자료',peerRequestId:null}});
  expect(state.calls[0].action).toBeUndefined();
});

test('given 공유받은 사진 when 취소 then 대화나 서버에 자료가 남지 않음', async ({page}) => {
  const state = await receive(page,{mime:'image/png',image:'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO0cMwYAAAAASUVORK5CYII='});
  const dialog = page.getByRole('dialog',{name:'공유받은 사진'});
  await expect(dialog.getByRole('img')).toBeVisible();
  await dialog.getByRole('button',{name:'취소'}).click();
  await expect(dialog).toBeHidden();
  expect(state.calls).toHaveLength(0);
});

test('given 공유 사진 when 대화에 추가 then 확인한 이미지 한 장을 기존 multipart 경로로 보낸다', async ({page}) => {
  const image = await page.evaluate(() => document.createElement('canvas').toDataURL().split(',')[1]);
  const state = await receive(page,{mime:'image/png',image});
  const dialog = page.getByRole('dialog',{name:'공유받은 사진'});
  await expect(dialog).toBeVisible();
  expect(state.calls).toHaveLength(0);

  const posts = [];
  await page.route('**/api/dashboard/codi-agent/conversation', async route => {
    const req = route.request();
    const form = await new Response(req.postDataBuffer(),{headers:{'Content-Type':req.headers()['content-type']}}).formData();
    const photo = form.get('photos');
    posts.push({body:JSON.parse(await form.get('request').text()), photos:form.getAll('photos').length,
      bytes:Buffer.from(await photo.arrayBuffer()).toString('base64')});
    await route.fulfill({json:{message:'가명 이미지입니다.'}});
  });
  await dialog.getByRole('button',{name:'대화에 추가'}).click();
  await expect(dialog).toBeHidden();
  expect(posts).toEqual([{body:expect.objectContaining({message:'공유받은 사진',sharedMaterial:{source:'공유 자료',peerRequestId:null},attachmentSources:[null]}),
    photos:1,bytes:image}]);
});
