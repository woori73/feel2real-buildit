const { test, expect } = require('@playwright/test');
const fs = require('node:fs');
const path = require('node:path');
const resources = path.resolve(__dirname,'../../src/main/resources');
test.use({
  viewport:{width:402,height:860},
  launchOptions:{executablePath:process.env.CHROMIUM_PATH || '/usr/bin/chromium',
    args:['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']}
});

test('given consenting test student 46, when a lesson ends, then complete WebM precedes an editable summary', async ({page}, info) => {
  const origin='https://lesson.test', parts=[], sessions=[];
  const fields={scope:'일차방정식',concepts:'등식의 양변에 같은 수를 더하기',difficulty:'음수의 부호',homework:'연습 문제 세 개 풀기',next:'다음 시간에 풀이 확인'};
  await page.route(origin+'/**',async route=>{
    const req=route.request(), url=new URL(req.url());
    if(url.pathname==='/codi/lesson') {
      const html=fs.readFileSync(path.join(resources,'templates/codi_lesson.html'),'utf8')
        .replace(/th:attr="[^"]*"/,'data-enabled="true"');
      return route.fulfill({contentType:'text/html; charset=utf-8',body:html});
    }
    if(url.pathname.startsWith('/js/') || url.pathname.startsWith('/css/')) return route.fulfill({path:path.join(resources,'static',url.pathname)});
    const api=url.pathname.replace('/codi/lesson/','');
    let data;
    if(api==='businesses') data=[{businessId:1,name:'시험 학원'}];
    else if(api==='search') data={matches:[{studentId:46,displayName:'시＊',classes:[]}]};
    else if(api==='consent') data={granted:true};
    else if(api==='sessions' && req.method()==='POST'){
      expect(req.postDataJSON().studentId).toBe(46);
      data={id:'test',state:'RECORDING',studentName:'시＊',startedAt:'2026-12-06T01:00:00Z'};sessions.push(data);
    } else if(api==='sessions') data=sessions;
    else if(api==='sessions/test/chunks/0') {parts.push(req.postDataBuffer());data=null;}
    else if(api==='sessions/test/finish') {data=Object.assign(sessions[0],{state:'DRAFT',summary:fields});}
    else if(api==='sessions/test/confirm'){data=Object.assign(sessions[0],{state:'CONFIRMED',summary:req.postDataJSON()});}
    else throw new Error('Unexpected fixture endpoint');
    return route.fulfill({json:data});
  });
  async function screenshot(name){
    const file=info.outputPath(name+'.png');
    await page.screenshot({path:file,fullPage:true});
    await info.attach(name,{path:file,contentType:'image/png'});
  }
  await page.goto(origin+'/codi/lesson');
  await page.getByLabel('학생 이름').fill('시험');
  await page.getByRole('button',{name:'찾기'}).click();
  await page.getByRole('button',{name:'시＊'}).click();
  await page.getByRole('button',{name:'수업 기록 시작'}).click();
  await expect(page.locator('#timer')).not.toHaveText('00:00');
  await screenshot('recording');
  await page.getByRole('button',{name:'끝내기'}).click();
  await expect(page.getByLabel('수업 범위')).toHaveValue('일차방정식');
  expect(parts).toHaveLength(1);expect(parts[0].subarray(0,4).toString('hex')).toBe('1a45dfa3');
  await screenshot('summary');
  await page.getByLabel('숙제').fill('연습 문제 두 개 풀기');
  await page.getByRole('button',{name:'확인하고 학생부에 저장'}).click();
  await expect(page.getByLabel('숙제')).toHaveValue('연습 문제 두 개 풀기');
  await expect(page.getByRole('button',{name:'학부모에게 공유'})).toBeVisible();
});

test('given continuous recording, when segments rotate, then each numbered upload is independently playable WebM', async ({page}) => {
  await page.route('https://lesson.test/recorder', route => route.fulfill({contentType:'text/html',body:'<!doctype html><title>시험 녹음</title>'}));
  await page.goto('https://lesson.test/recorder');
  await page.addScriptTag({path:path.join(resources,'static/js/codi_lesson_capture.js')});
  const segments = await page.evaluate(async()=>{
    const parts = [];
    let closed;
    const done = new Promise(resolve=>{closed=resolve;});
    const recorder = window.CodiLessonCapture({partMs:550,tick:()=>{},finished:closed,
      async upload(n,blob){
        const header=new Uint8Array(await blob.slice(0,4).arrayBuffer());
        parts.push({n,header:Array.from(header),size:blob.size});
        if(n===1) recorder.stop();
      }
    });
    await recorder.start();await done;return parts;
  });
  expect(segments.length).toBeGreaterThanOrEqual(2);
  segments.forEach((part,n)=>{
    expect(part.n).toBe(n);
    expect(part.size).toBeGreaterThan(4);
    expect(part.header).toEqual([26,69,223,163]);
  });
});
