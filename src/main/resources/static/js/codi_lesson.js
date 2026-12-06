(() => {
  const el = id => document.getElementById(id);
  const enabled = document.body.dataset.enabled === 'true';
  const notice = message => { el('message').textContent = message; };
  const labels = {scope:'수업 범위', concepts:'설명한 개념', difficulty:'학생이 막힌 곳', homework:'숙제', next:'다음 수업 제안'};
  let student, capture, poll, revision = 0;
  async function api(path, method = 'GET', body) {
    const audio = body instanceof Blob;
    const response = await fetch('/codi/lesson/' + path, {method, cache:'no-store',
      headers:body ? {'Content-Type':audio ? 'audio/webm' : 'application/json'} : {},
      body:audio ? body : JSON.stringify(body)});
    if (!response.ok) throw new Error((await response.json().catch(() => ({}))).message || '다시 시도해 주세요.');
    const text = await response.text();
    return text ? JSON.parse(text) : null;
  }
  function action(handler) {
    return async event => {
      event.preventDefault();
      const button = event.submitter || event.currentTarget;
      button.disabled = true;
      try { await handler(); } catch (error) { notice(error.message); }
      finally { button.disabled = false; }
    };
  }
  function button(text, handler) {
    const node = document.createElement('button');
    node.textContent = text;
    node.onclick = action(handler);
    return node;
  }
  const selection = () => ({businessId:Number(el('business').value), studentId:student.studentId});
  function reset() {
    revision++;
    student = null;
    el('setup').hidden = true;
    el('matches').replaceChildren();
  }
  function consent(info) {
    el('consentState').textContent = info.granted ? '동의가 등록됐습니다. 학생에게 녹음을 시작한다고 알려 주세요.' : '녹음 전에 동의를 받아 주세요.';
    el('consentForm').hidden = info.granted || !enabled;
    el('start').hidden = !info.granted || !enabled;
    el('revoke').hidden = !info.granted;
  }
  el('business').onchange = reset;
  el('search').onsubmit = action(async () => {
    reset();
    const version = revision;
    const result = await api('search', 'POST', {businessId:Number(el('business').value), query:el('query').value});
    if (version !== revision) return;
    if (!result.matches.length) notice('학생을 찾지 못했습니다.');
    for (const item of result.matches) el('matches').append(button([item.displayName,...(item.classes || [])].join(' · '), async () => {
      const version = ++revision;
      const info = await api('consent?'+ new URLSearchParams({businessId:el('business').value, studentId:item.studentId}));
      if (version !== revision) return;
      student = item;
      el('student').textContent = item.displayName;
      el('setup').hidden = false;
      el('verified').checked = false;
      consent(info);
    }));
  });
  el('signer').onchange = () => { el('age').hidden = el('signer').value !== 'STUDENT'; };
  el('grant').onclick = action(async () => {
    const version = revision;
    const result = await api('consent','POST',{...selection(), granted:true, signer:el('signer').value, verified14:el('verified').checked});
    if (version === revision) consent(result);
  });
  el('revoke').onclick = action(async () => {
    const version = revision;
    const result = await api('consent','POST',{...selection(),granted:false});
    if (version === revision) consent(result);
    await history();
  });
  el('start').onclick = action(async () => {
    const target = selection(), name = student.displayName;
    const session = await api('sessions','POST',target);
    const path = 'sessions/' + session.id;
    el('pick').hidden = el('setup').hidden = true;
    capture = window.CodiLessonCapture({
      async upload(n, blob) {
        try { await api(path+'/chunks/'+n,'PUT',blob); }
        catch { await api(path+'/chunks/'+n,'PUT',blob); }
      },
      tick(seconds) { el('timer').textContent = [Math.floor(seconds/60),seconds%60].map(n=>String(n).padStart(2,'0')).join(':'); },
      async finished(message) {
        capture = null;
        el('live').hidden = true;
        el('pick').hidden = false;
        reset();
        try { await api(path+'/finish','POST'); notice(message || '녹음을 끝냈습니다.'); }
        catch { notice('연결이 돌아오면 최근 수업에서 받은 부분을 확인해 주세요.'); }
        await history().catch(()=>{});
      }
    });
    if (await capture.start()) {
      el('who').textContent = name;
      el('live').hidden = false;
      notice('');
    }
  });
  el('end').onclick = action(() => capture?.stop());
  let sdk;
  async function share(summary) {
    const text = Object.entries(labels).filter(([k])=>summary[k]).map(([k,label])=>label+' · '+summary[k]).join('\n');
    if (!document.body.dataset.kakao && navigator.share) return navigator.share({text});
    if (!document.body.dataset.kakao) throw new Error('이 기기에서 공유를 열 수 없습니다.');
    if (!sdk) sdk = new Promise((resolve,reject) => {
      const js = document.createElement('script');
      js.src = 'https://t1.kakaocdn.net/kakao_js_sdk/2.8.5/kakao.min.js';
      js.integrity = 'sha384-v6JKY3z4FUkWq21oZDHZe74YvuPk/WUrVLrDHTBojHXClOSa3iXy7sCXPY1jkFbj';
      js.crossOrigin = 'anonymous'; js.onload = resolve; js.onerror = reject; document.head.append(js);
    });
    await sdk;
    if (!Kakao.isInitialized()) Kakao.init(document.body.dataset.kakao);
    Kakao.Share.sendDefault({objectType:'text',text,link:{webUrl:location.origin,mobileWebUrl:location.origin}});
  }
  function card(row) {
    const article = document.createElement('article');
    const title = document.createElement('h3');
    const status = {DRAFT:'요약 초안',CONFIRMED:'학생부에 저장됨',UNDONE:'되돌림',RECORDING:'녹음',PROCESSING:'요약 준비 중',EMPTY:'녹음 없음',FAILED:'요약 실패',REVOKED:'동의 철회',EXPIRED:'보관 기간 종료'};
    title.textContent = [row.studentName, status[row.state], new Date(row.startedAt).toLocaleDateString('ko-KR')].join(' · ');
    article.append(title);
    const path = 'sessions/'+row.id;
    if (row.state === 'RECORDING' && !capture) article.append(button('받은 부분으로 끝내기',async()=>{await api(path+'/finish','POST'); await history();}));
    if (row.summary && ['DRAFT','CONFIRMED'].includes(row.state)) {
      const editors = {};
      for (const [key,text] of Object.entries(labels)) {
        const label=document.createElement('label'), input=document.createElement('textarea');
        label.textContent=text; input.value=row.summary[key]; input.readOnly=row.state!=='DRAFT'; input.maxLength=key==='homework'?500:280;
        editors[key]=input; label.append(input); article.append(label);
      }
      if (row.state==='DRAFT') article.append(button('확인하고 학생부에 저장',async()=>{
        await api(path+'/confirm','POST',Object.fromEntries(Object.entries(editors).map(([k,v])=>[k,v.value]))); await history();
      }));
      else article.append(button('학부모에게 공유',()=>share(row.summary)));
    }
    if (row.state==='CONFIRMED' && Date.parse(row.undoUntil)>Date.now()) article.append(button('저장 되돌리기',async()=>{await api(path+'/undo','POST');await history();}));
    return article;
  }
  async function history() {
    clearTimeout(poll);
    const rows = await api('sessions');
    const box = el('history');
    // Preserve edits while a different lesson is transcribed in the background.
    for (const row of rows) {
      const old = Array.from(box.children).find(node => node.dataset.id === row.id);
      if (old && old.dataset.state === row.state && row.state === 'DRAFT') continue;
      const node = card(row); node.dataset.id = row.id; node.dataset.state = row.state;
      if (old) old.replaceWith(node); else box.append(node);
    }
    for (const node of Array.from(box.children)) if (!rows.some(row=>row.id===node.dataset.id)) node.remove();
    if (rows.some(row=>['PROCESSING','RECORDING'].includes(row.state))) poll=setTimeout(()=>history().catch(()=>notice('최근 수업을 다시 열어 주세요.')),5000);
  }
  async function init() {
    const choices = await api('businesses');
    for (const b of choices) el('business').add(new Option(b.name,b.businessId));
    if (!enabled) notice('수업 기록 준비 중입니다.');
    await history();
  }
  init().catch(e=>notice(e.message));
})();
