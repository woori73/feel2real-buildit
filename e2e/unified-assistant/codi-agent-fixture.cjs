const { expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');
const root = path.resolve(__dirname, '../../src/main/resources');
const origin = 'http://localhost:8080';
async function open(page, options = {}) {
  const calls = [], general = [], cached = new Map();
  let rows = 0, count = 2, cancelled = false, selected = 'a', lost = false, kind = options.ledger ? 'TUITION' : options.grading ? 'GRADING' : options.notice ? 'NOTICE' : 'ATTENDANCE';
  let release; const held = new Promise(resolve => { release = resolve; });
  const token = '03bfd18c-7d0e-4b91-b8be-4b68d2f694ea';
  const summary = () => kind === 'TUITION' ? '가명 B학원\n김○수 · 2026-12 수강료 납부 200,000원\n3학년 · B반\n납부일 2026-12-01'
    : kind === 'GRADING' ? '김○수 · 3학년 · B반 · 영어\n틀린 문항\n2번 · 문법 · 주어·동사 불일치'
    : kind === 'NOTICE' ? (options.noticeSummary || '금요일 휴원 안내\n금요일은 휴원합니다.') : '김○수 · ' + (selected === 'b' ? '3학년 · B반' : '2학년 · A반') + '\n결석 · 2026-11-29T15:00 (한국 시간)';
  const card = status => ({ id:'draft-one', type:kind, summary:summary(), choices:[], status, undoable:kind === 'ATTENDANCE' && status === 'completed' });
  const choices = business => ({ id:business ? 'choose-business' : 'choose-student', type:business ? 'SELECT_BUSINESS' : 'SELECT_STUDENT',
    summary:business ? '사업체를 골라 주세요.' : '학년과 반으로 골라 주세요.', status:'choice_required',
    choices:business ? [{ id:'biz-a', label:'가명 A학원' },{ id:'biz-b', label:'가명 B학원' }] : [{ id:'a',label:'김○수 · 2학년 · A반' },{ id:'b',label:'김○수 · 3학년 · B반' }] });
  let lastQuestion = '', lastAnswer = null;
  await page.setViewportSize({ width:options.width || 360, height:options.height || 780 });
  await page.route('**/*', async route => {
    const request = route.request(), url = new URL(request.url());
    if (url.origin !== origin) return route.abort();
    // Fixture navigations must reach these synthetic routes, including reload. The real worker
    // runs against a loopback HTTP server in codi-attachment-preview.spec.js.
    if (url.pathname === '/js/pwa.js') return route.fulfill({contentType:'text/javascript',body:''});
    if (url.pathname === '/codi') {
      const template = await fs.readFile(path.join(root, 'templates/codi_chat.html'), 'utf8');
      const body = template.replace(/(th:text="\|세팅 \$\{setupCount\}\/3 완료\|">)세팅</, '$1세팅 3/3 완료<');
      return route.fulfill({ contentType:'text/html', body });
    }
    // 개인 비서(업무 공간 없음): 학원 API는 403, 대화는 카드 없는 Claude 답.
    if (options.personal && (url.pathname === '/api/dashboard/codi-agent/greeting' || url.pathname.endsWith('/monthly-confirmed')
        || url.pathname.startsWith('/api/dashboard/codi-agent/catalog') || url.pathname.startsWith('/api/codi/vault')))
      return route.fulfill({ status:403, json:{} });
    if (options.personal && url.pathname === '/api/dashboard/codi-agent/conversation') {
      const data = request.postDataJSON(); calls.push(data);
      return route.fulfill({ json:{ conversationId:token, cards:[], message:options.personalReply || '네, 바로 도와드릴게요.' } });
    }
    if (url.pathname === '/api/dashboard/codi-agent/catalog')
      return route.fulfill({ json:{ cards:require('../../src/main/resources/codi/task_catalog.json'), personal:[], counts:{} } });
    if (url.pathname === '/api/codi/vault/facts') return route.fulfill({ json:{ facts:[] } });
    // 사이드 메뉴 권장 비서: 주면 그 목록, 없으면 빈 목록(줄을 숨긴다). 설치 누름은 options.menuInstalls에 남긴다.
    if (url.pathname === '/api/dashboard/codi-agent/assistant-catalog/mine')
      return route.fulfill({ json:options.menuAssistants || { assistants:[], helper:false } });
    if (/^\/api\/dashboard\/codi-agent\/assistant-catalog\/[^/]+\/install$/.test(url.pathname) && options.menuAssistants) {
      (options.menuInstalls || []).push(url.pathname.split('/')[5]);
      return route.fulfill({ json:options.menuInstallPlan || { route:'USER', marketUrl:null, playUrl:null, note:'설치를 누르면 코디가 이어서 연결해요' } });
    }
    // 코디가 먼저 찾은 일: 기본은 빈 목록. 숨김 요청은 options.alertHides에 남긴다.
    if (url.pathname === '/api/dashboard/codi-agent/alerts') return route.fulfill({ json:{ alerts:options.alerts || [] } });
    if (url.pathname === '/api/dashboard/codi-agent/alerts/hide') { (options.alertHides || []).push(request.postDataJSON()); return route.fulfill({ status:204, body:'' }); }
    if (url.pathname === '/api/dashboard/codi-agent/briefing')
      return route.fulfill({ json:options.briefing || { title:'좋은 아침이에요. 오늘은 예정된 수업이 없어요.', items:[], alerts:options.alerts || [] } });
    if (url.pathname === '/api/dashboard/codi-agent/greeting')
      return route.fulfill({ json: options.greeting || {
        lines: ['오늘 예정된 수업이 없어요.', '채점을 기다리는 답지는 없어요.'], suggestions: ['오늘 출결 보여 줘']
      } });
    if (url.pathname === '/api/dashboard/codi-agent/session') {
      const turns = lastAnswer ? [{ question:lastQuestion, reply:lastAnswer.message,
        // 서버처럼 승인 전 카드와 휴대폰 카드(PHONE_ACTION, 턴과 함께 저장)는 다시 그릴 때도 돌려준다.
        cards:lastAnswer.cards.filter(c => ['review_required','choice_required'].includes(c.status) || c.type === 'PHONE_ACTION') }] : [];
      return route.fulfill({ json:{ agentEngine: Boolean(options.agentEngine), toolsConnected: Boolean(options.toolsConnected), academyName:options.personal ? null : (options.academyName || '원장님의 학원'), personal:Boolean(options.personal), conversations:turns.length ? [{ conversationId:token, turns }] : [] } });
    }
    if (url.pathname === '/api/dashboard/codi-agent/meeting-records/notifications') return route.fulfill({ json:options.meetingNotifications || [] });
    if (url.pathname === '/api/dashboard/codi-agent/absence-schedule') return route.fulfill({ json:[] });
    if (url.pathname === '/api/dashboard/codi-agent/invite') return route.fulfill({ json:{ path:'/i/k7m2p9x4qa', joined:options.joined ?? 0 } });
    if (url.pathname === '/api/codi/calls') return route.fulfill({ json:options.calls || [] });
    if (url.pathname === '/api/codi/vault/offers/take') { const once = options.offers || []; options.offers = []; return route.fulfill({ json:once }); }
    if (url.pathname === '/api/codi/vault/approvals/pending') { const once = options.approvals || []; options.approvals = []; return route.fulfill({ json:once }); }
    if (url.pathname.startsWith('/api/codi/vault/approvals/')) { (options.approvalDecisions || []).push({ id:url.pathname.split('/').pop(), ...request.postDataJSON() }); return route.fulfill({ json:{ status:'APPROVED' } }); }
    if (url.pathname === '/api/codi/vault/offers') { (options.offerAnswers || []).push(request.postDataJSON()); return route.fulfill({ json:{} }); }
    if (url.pathname === '/api/codi/tts') { (options.tts || []).push(request.postDataJSON()); return route.fulfill({ status:503,json:{ message:'데모',demo:true } }); }
    if (url.pathname.endsWith('/monthly-confirmed')) return route.fulfill({ json:{ monthlyConfirmed:count } });
    if (url.pathname === '/api/auth/me') return route.fulfill({ json:{ userId:7,role:options.role || 'TUTOR' } });
    if (url.pathname === '/api/dashboard/codi-agent/conversation') {
      if (options.grading && request.headers()['content-type']?.startsWith('multipart/form-data')) {
        calls.push({ multipart:request.postData() });
        return route.fulfill({ json:{ conversationId:token, message:'학생을 선택해 주세요.', cards:[choices(false)] } });
      }
      const data = request.postDataJSON(); calls.push(data);
      if (options.denied) return route.fulfill({ status:403,json:{} });
      if (options.expired && data.action?.type === 'UNDO') return route.fulfill({ status:409,json:{} });
      if (options.hold) await held;
      if (cached.has(data.requestId)) return route.fulfill({ json:cached.get(data.requestId) });
      let answer = { conversationId:token, message:'승인 전 · 아직 기록하지 않았습니다.', cards:[] };
      if (data.message) {
        if (options.notice || data.message.includes('안내문')) kind = 'NOTICE';
        if (options.phoneCard && !data.sharedMaterial) {
          answer.message = '공유할 내용을 확인해 주세요.';
          answer.cards = [options.phoneCard];
        } else if (kind === 'TUITION' && data.message.includes('손익')) {
          answer.message = '요청하신 장부를 조회했습니다.';
          answer.cards = [{ id:'ledger-read', type:'LEDGER', summary:'수강료 수납 50% · 미완납 1건\n순손익 90,000원', status:'read' }];
        } else if (kind === 'NOTICE' || options.single) answer.cards = [card('review_required')];
        else answer.cards = [choices(options.businesses)];
      } else if (data.action.type === 'SELECT_BUSINESS') answer.cards = [choices(false)];
      else if (data.action.type === 'SELECT_STUDENT') { selected = data.action.choiceId; answer.cards = [card('review_required')]; }
      else if (data.action.type === 'APPROVE') {
        if (rows === 0) { rows = 1; if (kind === 'NOTICE') count++; }
        answer.message = options.duplicate ? '같은 날짜 출결이 이미 있어 추가 기록하지 않았습니다.' : kind === 'NOTICE' ? '승인한 안내문 초안을 저장했습니다. 발송하지 않았습니다.' : kind === 'GRADING' ? '승인한 채점을 학생부에 저장했습니다.'
          : kind === 'TUITION' ? '승인한 수강료 내역을 기록했습니다.' : '출결을 기록했습니다.';
        answer.cards = [card(options.duplicate ? 'ALREADY_RECORDED' : 'completed')];
        if (kind === 'NOTICE') answer.monthlyConfirmed = count;
      } else if (data.action.type === 'UNDO') { cancelled = true; answer.message = '출결 기록을 취소했습니다.'; answer.cards = [card('cancelled')]; }
      else if (data.action.type === 'DISCARD') answer.message = '초안을 취소했습니다. 기록하지 않았습니다.';
      cached.set(data.requestId,answer);
      if (data.message) lastQuestion = data.message;
      lastAnswer = answer;
      if (options.lost && data.action?.type === 'APPROVE' && !lost) { lost = true; return route.fulfill({ status:502,json:{} }); }
      return route.fulfill({ json:answer });
    }
    if (url.pathname.endsWith('/conversation')) {
      general.push(request.postDataJSON()); return route.fulfill({ json:{ message:'323',data:{ conversationId:'public-only' } } });
    }
    if (url.pathname.startsWith('/api/')) return route.fulfill({ status:404,json:{} });
    if (url.pathname === '/js/codi_work_agent.js' && options.workScriptReady) await options.workScriptReady;
    const asset = path.join(root,'static',url.pathname);
    try { await fs.access(asset); return route.fulfill({ path:asset }); }
    catch { return route.fulfill({ status:404,body:'' }); }
  });
  await page.goto(origin+'/codi');
  await page.waitForFunction(() => !document.getElementById('codiChat').classList.contains('checking'));
  await expect(page.locator('#codiWorkCommand')).toBeVisible();
  return { calls,general,release, rows:() => rows, count:() => count, cancelled:() => cancelled };
}
async function say(page,text) {
  await page.getByRole('textbox',{ name:'학원 업무 메시지',exact:true }).fill(text);
  await page.getByRole('button',{ name:'학원 업무 메시지 보내기',exact:true }).click();
}
async function choose(page) { await page.getByRole('button',{ name:'김○수 · 3학년 · B반',exact:true }).click(); }
module.exports = { open,say,choose,expect };
