(() => {
  'use strict';
  /** 녹음 시간 「분:초」(1시간 넘으면 「시:분:초」). */
  function clock(seconds) {
    const total = Math.max(0, Math.floor(Number(seconds) || 0));
    const h = Math.floor(total / 3600), m = Math.floor(total % 3600 / 60), s = String(total % 60).padStart(2, '0');
    return h ? h + ':' + String(m).padStart(2, '0') + ':' + s : m + ':' + s;
  }
  /** 앱에서 녹음한 파일 형식 → 서버가 받는 이름(webm·m4a). 모르는 형식은 null. */
  function recordingFormat(mime) {
    const type = String(mime || '').split(';')[0].trim().toLowerCase();
    return type === 'audio/webm' || type === 'video/webm' ? 'webm' : type === 'audio/mp4' || type === 'audio/x-m4a' ? 'm4a' : null;
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { clock, recordingFormat }; return; }
  const el = id => document.getElementById('meeting' + id);
  const root = '/api/dashboard/codi-agent/meeting-records';
  const dialog = el('Dialog'), business = el('Business'), forms = el('Forms'), status = el('Status');
  let principal, generation = 0, incoming, release, timer, uploading = false;
  let noteTimer, readyNotice, recorder = null, chunks = [], started = 0, tick;
  async function notifications() {
    clearTimeout(noteTimer);
    const account=principal;
    if(!account || !el('Open')) return;
    try {
      const rows=await request(root+'/notifications');
      if(account!==principal) return;
      readyNotice=rows.find(row=>row.phase==='DONE');
      el('Done').hidden=!readyNotice;
      if(rows.some(row=>row.phase!=='DONE')) noteTimer=setTimeout(notifications,30000);
    } catch (_) { /* Check again when the app returns. */ }
  }
  const phases = {UPLOADING:'올리는 중',SUBMITTED:'받아쓰기 준비 중',TRANSCRIBING:'받아쓰는 중',
    SUMMARIZING:'조언 정리 중',FINALIZING:'원본 정리 중',DONE:'정리 끝',DISCARDING:'파일 정리 중',FAILED:'처리 실패'};
  const node = (tag, text) => Object.assign(document.createElement(tag), {textContent:text ?? ''});
  const collection = () => root + '/' + business.value;
  async function api(url, options) {
    const res = await fetch(url,{cache:'no-store', ...options});
    if (!res.ok) throw Error('요청을 마치지 못했어요. 입력과 연결을 확인해 주세요.');
    return res;
  }
  const request = async (url, options) => (await api(url, options)).json();
  const post = value => ({method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(value)});
  function run(fn) { return async () => {try {await fn();} catch(e) {status.textContent=e.message;}}; }
  function button(parent,label,action) {
    const b=node('button',label); b.type='button';
    b.onclick=run(async () => {b.disabled=true;try {await action();} finally {b.disabled=false;}});
    parent.append(b); return b;
  }
  function field(parent,label,value,disabled) {
    const wrapper=node('p'), l=node('label',label+' '), input=node('input');
    input.value=value ?? ''; input.disabled=disabled; l.append(input); wrapper.append(l); parent.append(wrapper); return input;
  }
  async function open() {
    const epoch=++generation;
    document.getElementById('codiDrawer')?.close();
    if(!dialog.open) dialog.showModal();
    status.textContent='';
    const items=await request(root+'/businesses');
    if(epoch!==generation) return;
    business.replaceChildren(...items.map(b=>new Option(b.name,String(b.businessId))));
    el('BusinessRow').hidden=items.length<2;
    await refreshForms(); await jobs();
  }
  async function refreshForms(selected) {
    const epoch=generation;
    if(!business.value) return;
    const rows=await request(collection()+'/forms');
    if(epoch!==generation) return;
    forms.replaceChildren(new Option('양식 없이 정리',''),...rows.map(f=>new Option(
      f.series+' · '+new Date(f.uploaded).toLocaleDateString()+' · '+(f.confirmed?'확인됨':'확인 대기'),f.id)));
    forms.value=selected || '';
  }
  function review(f) {
    const box=el('Profile'); box.replaceChildren();
    const rules=f.profile, locked=f.confirmed;
    box.append(node('h3',locked?'확인한 공고 프로필':'제출 기준을 확인해 주세요'));
    (rules.evidence||[]).forEach(s=>box.append(node('p',s)));
    if(!rules.formats.length) box.append(node('p','어떤 형식으로 제출하시나요?'));
    const controls={};
    const labels={formats:'제출 형식 (쉼표로 구분)',bodyPages:'본문 쪽수 한도',excludedPages:'본문에서 제외할 제출본 쪽수',
      bodyFont:'본문 글꼴',bodyPt:'본문 글자 크기 (pt)',tablePt:'표 글자 크기 (pt)',leadingPercent:'줄간격 (%)'};
    for(const [key,label] of Object.entries(labels)) {
      const inherited=rules.unstatedRules?.includes(key) && rules[key]!=null;
      controls[key]=field(box,label+(inherited && !locked?' · 이전 기수 기본값':''),rules[key],locked);
    }
    const byId=new Map(f.cells.map(c=>[c.id,c.guide||c.title||c.id]));
    for(const block of f.structure) if(block.text) byId.set(block.id,block.text.slice(0,160));
    const display=id=>byId.get(id)||f.structure.filter(b=>b.id.startsWith(id+'-') && b.text)
      .map(b=>b.text).join(' ').slice(0,160)||id;
    const omissions=new Map(), limits=new Map();
    for(const id of rules.omitBlocks) {
      const l=node('label','삭제할 안내 · '+display(id)), check=node('input');
      check.type='checkbox'; check.checked=true; check.disabled=locked; l.prepend(check);box.append(l);omissions.set(id,check);
    }
    for(const [id,v] of Object.entries(rules.characterLimits)) limits.set(id,field(box,display(id)+' 글자 한도',v,locked));
    if(locked) return;
    button(box,'이 기준으로 사용',async ()=>{
      const checked={...rules};
      for(const [key,input] of Object.entries(controls)) {
        const v=input.value.trim();
        checked[key]=key==='formats'?v.toLowerCase().split(/[,·\s]+/).filter(Boolean):
          key==='bodyFont'?v||null:v===''?null:Number(v);
      }
      if(!checked.formats.length) throw Error('어떤 형식으로 제출하시나요?');
      checked.characterLimits=Object.fromEntries([...limits].filter(([,i])=>i.value.trim()).map(([id,i])=>[id,Number(i.value)]));
      checked.omitBlocks=[...omissions].filter(([,i])=>i.checked).map(([id])=>id);
      const epoch=generation, next=await request(collection()+'/forms/'+f.id+'/confirm',post(checked));
      if(epoch===generation) {review(next);await refreshForms(f.id);}
    });
  }
  el('Register').onclick=run(async ()=>{
    const file=el('Template').files[0],series=el('Series').value.trim();
    if(!file||!series) throw Error('사업·양식 이름과 HWPX 파일을 골라 주세요.');
    const data=new FormData();data.append('file',file);data.append('series',series);data.append('notice',el('Notice').value);
    const epoch=generation;el('Register').disabled=true;
    try {
      const f=await request(collection()+'/forms',{method:'POST',body:data});
      if(epoch===generation) {await refreshForms(f.id);review(f);}
    } finally {el('Register').disabled=false;}
  });
  el('Review').onclick=run(async ()=>{
    const epoch=generation;
    if(forms.value) {const f=await request(collection()+'/forms/'+forms.value);if(epoch===generation) review(f);}
  });
  forms.onchange=()=>el('Profile').replaceChildren();
  async function download(j) {
    const res=await api(collection()+'/forms/'+j.formId+'/versions/'+j.version);
    const warnings=JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(
      res.headers.get('X-Document-Warnings').replace(/-/g,'+').replace(/_/g,'/')),c=>c.charCodeAt(0))));
    const blob=await res.blob(),ext=blob.type.includes('pdf')?'pdf':blob.type.includes('wordprocessingml')?'docx':'hwpx';
    status.textContent=[...warnings,ext==='hwpx'?'hwpx로 그대로 제출 가능':''].filter(Boolean).join(' ');
    const url=URL.createObjectURL(blob), a=node('a');a.href=url;a.download='제출문서_v'+j.version+'.'+ext;a.click();
    setTimeout(()=>URL.revokeObjectURL(url),60000);
  }
  function jobCard(j) {
    const card=node('article');
    card.append(node('h3',new Date(j.created).toLocaleString()+' · '+(phases[j.phase]||j.phase)));
    if(j.report) {
      for(const a of j.report.advice) card.append(node('p',a.advice+' · '+Math.floor(a.second/60)+':'+String(a.second%60).padStart(2,'0')+' “'+a.quote+'”'),
        node('p',[a.task,a.verify && '확인 필요 · '+a.verify].filter(Boolean).join(' / ')));
      if(!j.formId) button(card,'선택한 양식에 반영 제안',async ()=>{
        if(!forms.value) throw Error('확인한 양식을 골라 주세요.');
        await api(collection()+'/'+j.id+'/forms/'+forms.value,{method:'POST'});await jobs();
      });
      const selected=new Set();
      if(!j.version) j.report.proposals.forEach((p,index)=>{
        const l=node('label',p.text), c=node('input');c.type='checkbox';
        c.onchange=()=>c.checked?selected.add(index):selected.delete(index);l.prepend(c);card.append(l);
      });
      if(!j.version && j.report.proposals.length) button(card,'고른 항목만 새 버전에 반영',async ()=>{
        if(!selected.size) throw Error('반영할 항목을 골라 주세요.');
        await api(collection()+'/'+j.id+'/apply',post([...selected]));await jobs();
      });
      if(j.version) button(card,'제출 문서 내려받기',()=>download(j));
      card.append(node('p',j.mentorCard));
      button(card,'멘토·강사용 요약 공유',async ()=>{
        const plugin=window.Capacitor?.Plugins?.CodiShare;
        if(plugin && window.Capacitor.isPluginAvailable('CodiShare')) await plugin.open({text:j.mentorCard});
        else await navigator.share({text:j.mentorCard});
      });
    }
    button(card,'기록 삭제',async ()=>{
      if(window.confirm('이 기록을 삭제할까요?')) {await api(collection()+'/'+j.id,{method:'DELETE'});await jobs();}
    });
    return card;
  }
  async function jobs() {
    clearTimeout(timer);
    if(!business.value || !dialog.open) return;
    const epoch=generation,rows=await request(collection());
    if(epoch!==generation) return;
    el('Jobs').replaceChildren(...rows.map(jobCard));
    if(rows.some(j=>!['DONE','FAILED'].includes(j.phase))) timer=setTimeout(run(jobs),15000);
  }
  business.onchange=run(async ()=>{++generation;el('Profile').replaceChildren();await refreshForms();await jobs();});
  el('Done').onclick=run(async ()=>{
    const notice=readyNotice;
    if(!notice) return;
    await open();business.value=String(notice.business);await refreshForms();await jobs();
    await api(collection()+'/'+notice.id+'/seen',{method:'POST'});await notifications();
  });
  el('Open')?.addEventListener('click',run(open));
  function reset() {
    ++generation;clearTimeout(timer);dialog.close();el('Jobs').replaceChildren();el('Profile').replaceChildren();
    el('Consent').hidden=true;el('Start').hidden=false;el('Series').value=el('Notice').value=el('Template').value='';status.textContent='';
    forms.replaceChildren();business.replaceChildren();incoming=release=null;
  }
  async function dismiss() {
    if(recorder) {status.textContent='「끝내기」를 먼저 눌러 주세요.';return;}
    if(uploading) return;
    const done=release;reset();if(done) await done();
  }
  el('Close').onclick=el('Decline').onclick=run(dismiss);
  dialog.oncancel=e=>{e.preventDefault();void dismiss();};
  el('Accept').onclick=run(async ()=>{
    if(!incoming || !business.value || uploading) return;
    const epoch=generation;
    uploading=true;el('Accept').disabled=business.disabled=true;status.textContent='올리는 중';
    try {
      await window.Capacitor.Plugins.CodiShare.uploadRecording({id:incoming.id,consent:true,business:business.value,formId:forms.value||undefined});
      if(epoch!==generation) return;
      const done=release;incoming=release=null;el('Consent').hidden=true;
      await done();await jobs();void notifications();
    } finally {uploading=false;el('Accept').disabled=business.disabled=false;}
  });
  window.addEventListener('pageshow',notifications);
  window.codiMeeting={receive:async (item,done)=>{incoming=item;release=done;el('Consent').hidden=false;el('Start').hidden=true;await open();}};
  // 앱 안에서 바로 녹음: 「기록 시작」 → 시간 + 「끝내기」 → 올리고 정리가 끝나면 「정리 보기」 카드로 알린다.
  function live(on) {
    el('Start').hidden=on;el('Live').hidden=!on;el('Close').disabled=on;business.disabled=on;
    clearInterval(tick);
    if(on) {el('Timer').textContent=clock(0);tick=setInterval(()=>{el('Timer').textContent=clock((Date.now()-started)/1000);},1000);}
  }
  el('Record').onclick=run(async ()=>{
    if(recorder || uploading || !business.value) return;
    if(!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder)
      throw Error('이 기기에서는 바로 녹음할 수 없어요. 녹음 앱에서 파일을 코디로 공유해 주세요.');
    const stream=await navigator.mediaDevices.getUserMedia({audio:true});
    const type=['audio/webm','audio/mp4'].find(t=>MediaRecorder.isTypeSupported?.(t));
    recorder=new MediaRecorder(stream,type?{mimeType:type}:undefined);chunks=[];
    recorder.ondataavailable=e=>{if(e.data?.size) chunks.push(e.data);};
    recorder.start(1000);started=Date.now();status.textContent='';live(true);
  });
  el('Stop').onclick=run(async ()=>{
    const r=recorder;
    if(!r) return;
    const stopped=new Promise(resolve=>{r.onstop=resolve;});
    r.stop();r.stream.getTracks().forEach(t=>t.stop());
    await stopped;recorder=null;live(false);
    const blob=new Blob(chunks,{type:r.mimeType||'audio/webm'});chunks=[];
    const format=recordingFormat(blob.type), epoch=generation;
    if(!format || blob.size<8) throw Error('녹음이 비어 있어요. 다시 시작해 주세요.');
    uploading=true;el('Record').disabled=true;status.textContent='올리는 중';
    try {
      const ticket=await request(collection(),post({consent:true,studentLesson:false,format,bytes:blob.size,formId:forms.value||undefined}));
      const put=await fetch(ticket.uploadUrl,{method:'PUT',body:blob});
      if(!put.ok) throw Error('녹음을 올리지 못했어요. 연결을 확인해 주세요.');
      await api(collection()+'/'+ticket.id+'/uploaded',{method:'POST'});
      if(epoch!==generation) return;
      status.textContent='받았어요. 정리가 끝나면 알려 드릴게요.';
      await jobs();void notifications();
    } finally {uploading=false;el('Record').disabled=false;}
  });
  window.addEventListener('codi-session',event=>{
    const next=event.detail?.principal;
    if(principal && principal!==next) reset();
    if(principal!==next) {clearTimeout(noteTimer);readyNotice=null;el('Done').hidden=true;}
    principal=next;
    void notifications();
    const match=location.hash.match(/^#meeting-([1-9][0-9]*)$/);
    if(next && match && !dialog.open) void run(async ()=>{
      await open();
      if([...business.options].some(o=>o.value===match[1])) {business.value=match[1];await refreshForms();await jobs();}
    })();
  });
})();
