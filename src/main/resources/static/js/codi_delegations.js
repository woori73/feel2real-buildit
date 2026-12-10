(() => {
  const WAIT = 30 * 60 * 1000;
  function candidates(rows, now) {
    const choices = rows.filter(r => r.state !== 'RETURNED' && r.state !== 'APPROVED');
    const waiting = choices.filter(r => r.state === 'WAITING' && Date.parse(r.sent) + WAIT > now);
    // ACTION_SEND gives no authenticated sender. With two possible replies the owner picks.
    return {choices, selected: choices.length === 1 && waiting.length === 1 ? waiting[0].id : null};
  }
  function disclosedFields(text) {
    const request = text.split('\n\n찾기·정리만,', 1)[0];
    const fields = ['요청 문장'];
    if (/날짜|일정|당일|요일|\d{1,2}월|\d{1,2}일|오전|오후/.test(request)) fields.push('날짜·시간');
    if (/인원|\d+\s*명|\d+\s*인/.test(request)) fields.push('인원');
    if (/지역|장소|주소|근처|부근|도착|출발|숙소|당일치기/.test(request)) fields.push('지역·장소');
    return fields;
  }
  if (typeof module !== 'undefined') module.exports = {candidates,disclosedFields};
  if (typeof document === 'undefined') return;
  const local = () => window.codiLocalAttachments;
  const native = () => window.Capacitor?.Plugins?.CodiShare;
  const cards = document.getElementById('codiDelegationCards');
  const notice = document.getElementById('codiDelegationNote');
  let owner, room, revision = 0, timer;
  const prefix = 'handoff/';
  async function api(path, payload) {
    const options = payload === undefined ? {} : {method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify(payload)};
    const response = await fetch('/api/dashboard/codi-agent/delegations' + path, {...options,cache:'no-store'});
    if (!response.ok) {
      if (path === '/consent' && response.status === 400)
        throw Error('전달 내용을 확인해 주세요. 학원 자료나 연락처는 외부로 넘길 수 없어요.');
      throw Error('위임 기록을 확인하지 못했어요.');
    }
    const result = await response.text();
    return result ? JSON.parse(result) : null;
  }
  function bind(account, conversation) {
    if (account === owner && conversation === room) return;
    owner = account; room = conversation; revision++;
    clearTimeout(timer); cards.replaceChildren(); notice.textContent = '';
  }
  function btn(box, label, run) {
    const button = document.createElement('button');
    button.type = 'button'; button.textContent = label;
    button.onclick = async () => {
      const epoch = revision;
      button.disabled = true;
      try { await run(); }
      catch (_) { if (epoch === revision) notice.textContent = '처리하지 못했어요. 다시 눌러 주세요.'; }
      finally { button.disabled = false; }
    };
    box.append(button);
  }
  const key = id => prefix + id;
  const purposeFor = text => /여행|일정|당일치기/.test(text) ? '일정조사'
    : /비교/.test(text) ? '자료비교' : '공개조사';
  const purposeLabel = summary => ({일정조사:'일정 조사', 자료비교:'자료 비교', 공개조사:'공개 정보 조사'})[summary];
  const routeLabel = (slot, list) => list.find(a => a.slot === slot)?.label || '비서 ' + slot;

  async function approve({account,conversation,cardId,text,targets}) {
    if (account !== owner || !account || !conversation) throw Error('대화가 바뀌었습니다.');
    bind(account,conversation);
    if (window.codiChatPrivacy?.hasMobileNumber(text)) throw Error('연락처는 넘길 수 없습니다.');
    const epoch = revision;
    const rows = await pendingRows(account,conversation);
    if (epoch !== revision) throw Error('대화가 바뀌었습니다.');
    if (rows.some(r => r.card === cardId && r.state !== 'EXPIRED' && targets.some(t => t.slot === r.slot)))
      throw Error('이미 맡긴 일은 진행 카드에서 확인해 주세요.');
    const consentId = crypto.randomUUID();
    const summary = purposeFor(text);
    const starts = targets.map(target => ({target,start:{
      id:crypto.randomUUID(),room:conversation,card:cardId,slot:target.slot,summary
    }}));
    const fields = await api('/consent', {
      id:consentId, room:conversation, card:cardId, summary, text,
      targets:starts.map(({start}) => ({id:start.id,slot:start.slot}))
    });
    if (epoch !== revision) throw Error('대화가 바뀌었습니다.');
    starts.sort((a,b) => a.start.slot - b.start.slot);
    for (const {target,start} of starts) {
      await local().handoff(account,start.id,{start, text, source:target.source, label:target.label,
        durableReceipt:target.durableReceipt, routeKey:target.routeKey, fields, consentId});
    }
    await refresh();
    return starts[0].start.id;
  }

  function consentCard(box, account, conversation, cardId, plan, text, targets) {
    const form = document.createElement('fieldset');
    const legend = document.createElement('legend'); legend.textContent = '외부 비서에게 넘기기'; form.append(legend);
    const description = document.createElement('p');
    description.textContent = '목적 · ' + purposeLabel(purposeFor(text)) + ' / 넘기는 항목 · ' + disclosedFields(text).join(', ');
    form.append(description);
    const content = document.createElement('p');
    content.style.whiteSpace = 'pre-wrap'; content.textContent = text; form.append(content);
    const compare = plan.app === 'ASSISTANTS';
    const controls = targets.map(target => {
      const label = document.createElement('label'), mark = document.createElement('input');
      mark.type = 'checkbox'; mark.checked = !compare && targets.length === 1;
      label.append(mark, document.createTextNode(' ' + target.label)); form.append(label);
      return {mark,target};
    });
    const feedback = document.createElement('p'); feedback.setAttribute('role','status'); form.append(feedback);
    feedback.textContent = compare ? '받는 비서를 두 곳 또는 세 곳 골라 주세요.' : '받는 비서를 확인해 주세요.';
    btn(form,'한 번 승인하고 넘기기',async () => {
      const selected = controls.filter(c => c.mark.checked).map(c => c.target);
      if (selected.length < (compare ? 2 : 1) || selected.length > (compare ? 3 : 1)) {
        feedback.textContent = '받는 비서 수를 확인해 주세요.'; return;
      }
      try {
        const id = await approve({account,conversation,cardId,text,targets:selected});
        form.remove();
        await openApproved(account,conversation,id);
      } catch (error) {
        feedback.textContent = error.message;
        notice.textContent = error.message;
      }
    });
    box.append(form);
  }

  async function openApproved(account,conversation,id) {
    const record = await local().read(account,key(id));
    if (!record?.consentId || owner !== account || room !== conversation || record.start.room !== conversation)
      throw Error('승인한 위임을 찾지 못했어요.');
    const {start,source,text,durableReceipt} = record;
    const list = (await native()?.assistants?.())?.list || [];
    const current = list.find(a => a.source === source && a.slot === start.slot && a.label === record.label && a.routeKey === record.routeKey);
    if (!current) throw Error('받는 비서 설정이 바뀌었습니다. 승인한 앱을 다시 확인해 주세요.');
    await open({owner:account,room:conversation,cardId:start.card,slot:start.slot,source,text,durableReceipt,record});
  }
  const opening = new Set();
  async function open(args) {
    const key = [args.owner,args.room,args.cardId,args.slot].join('/');
    if (opening.has(key)) return;
    opening.add(key);
    try { await openOnce(args); } finally { opening.delete(key); }
  }
  async function openOnce({owner:account,room:conversation,slot,source,text,durableReceipt,record}) {
    if (owner !== account || !account || !conversation || !record?.consentId) throw Error();
    const epoch = revision;
    const start = record.start;
    if (window.codiChatPrivacy?.hasMobileNumber(text)) throw Error();
    const rows = await pendingRows(account,conversation);
    if (epoch !== revision) throw Error();
    const approved = rows.find(r => r.id === start.id && r.slot === slot && r.state === 'APPROVED');
    if (!approved) throw Error('이미 넘겼거나 승인 범위가 바뀌었습니다.');
    const previous = rows.find(r => r.consentId === approved.consentId && r.state === 'APPROVED'
      && r.id !== approved.id && r.slot < approved.slot);
    if (previous) throw Error('앞선 비서부터 순서대로 열어 주세요.');
    await local().handoff(account,start.id,{...record,launching:true});
    if (epoch !== revision) return;
    await native().handoff({source,text,id:start.id,routeKey:record.routeKey});
    if (epoch !== revision) return;
    start.openedAt = new Date().toISOString();
    await local().handoff(account,start.id,{...record,launching:false,pending:true});
    await syncStart(account,record);
    if (epoch === revision) await refresh();
  }
  async function syncStart(account,record) {
    await api('',record.start);
    await local().handoff(account,record.start.id,record);
    if (record.durableReceipt) await native().launchReceipt({id:record.start.id,ack:true});
  }
  async function pendingRows(account,conversation) {
    for (const record of await local().handoffs(account)) {
      if (owner !== account) throw Error();
      if (record.start.room !== conversation) continue;
      if (record.launching) {
        const launch = await native()?.launchReceipt({id:record.start.id});
        if (!launch?.opened) continue;
        record.start.openedAt = new Date(launch.openedAt).toISOString();
      }
      if (record.pending || record.launching) await syncStart(account,{...record,pending:false,launching:false});
    }
    if (owner !== account) throw Error();
    return api('/' + conversation);
  }
  function renderReport(report, box) {
    const lines = report.split('\n');
    let table, body;
    for (const line of lines) {
      const cells = /^\s*\|.*\|\s*$/.test(line) ? line.trim().slice(1,-1).split('|').map(x => x.trim()) : null;
      if (cells?.every(cell => /^:?-{3,}:?$/.test(cell))) continue;
      if (cells) {
        const first = !table;
        if (first) {
          table = document.createElement('table');
          table.setAttribute('aria-label','외부 비서 답변 비교');
          body = table.createTBody();
          box.append(table);
        }
        const row = body.insertRow();
        for (const cell of cells) {
          const item = document.createElement(first ? 'th' : 'td');
          if (first) item.scope = 'col';
          item.textContent = cell; row.append(item);
        }
      } else if (line.trim()) {
        table = null;
        const paragraph = document.createElement('p'); paragraph.textContent = line; box.append(paragraph);
      }
    }
  }

  async function show(row, saved, box, epoch, showReport) {
    const title = document.createElement('p');
    const label = saved?.label || '비서 ' + row.slot;
    title.textContent = label + ' · ' + row.summary + ' · ' +
      ({APPROVED:'승인함 · 차례 대기',WAITING:'공유창에 전달 · 결과 기다리는 중',RETURNED:'검토 완료',EXPIRED:'30분 동안 결과가 돌아오지 않았어요.'}[row.state]);
    box.append(title);
    if (saved?.text) {
      const detail = document.createElement('details'), label = document.createElement('summary');
      label.textContent = '맡긴 내용'; detail.append(label,document.createTextNode(saved.text)); box.append(detail);
    }
    if (showReport && saved?.report) renderReport(saved.report, box);
    const route = '/' + row.room + '/' + row.id;
    async function dismiss() { await api(route + '/dismiss',{}); await refresh(); }
    if (row.state === 'APPROVED') {
      if (saved?.source) btn(box,'승인한 비서 열기',() => openApproved(owner,row.room,row.id));
      btn(box,'취소',dismiss);
      return;
    }
    if (row.state !== 'EXPIRED') return;
    if (saved?.consentId && saved.text) {
      async function chooseRetry(sameSlot) {
        const list = (await native()?.assistants?.())?.list || [];
        if (epoch !== revision) return;
        const choices = list.filter(a => (a.slot === row.slot) === sameSlot);
        if (!choices.length) throw Error('설정에서 비서를 추가해 주세요.');
        const retry = document.createElement('div');
        retry.dataset.retry = '';
        consentCard(retry,owner,row.room,row.card,{app:'ASSISTANT_A'},saved.text,choices);
        box.querySelector('[data-retry]')?.remove();
        box.append(retry);
      }
      btn(box,'다시 열기',() => chooseRetry(true));
      btn(box,'다른 비서에 맡기기',() => chooseRetry(false));
    }
    btn(box,'취소',dismiss);
    if (!row.notified && document.visibilityState !== 'hidden' && await api(route + '/notify',{}) && epoch === revision)
      notice.textContent = label + '의 결과가 아직 도착하지 않았어요.';
  }
  let fetchNumber = 0;
  async function refresh() {
    clearTimeout(timer);
    if (!room || !owner) return;
    const epoch = revision, n = ++fetchNumber, account = owner;
    try {
      const rows = await pendingRows(account,room);
      if (epoch !== revision || n !== fetchNumber) return;
      const fragment = document.createDocumentFragment();
      const savedRows = await Promise.all(rows.map(row => local().read(account,key(row.id))));
      const newest = new Map();
      for (let i = 0; i < rows.length; i++) {
        const saved = savedRows[i], group = rows[i].consentId;
        if (!saved?.report || !group) continue;
        const previous = newest.get(group);
        if (previous == null || (saved.reviewedAt || 0) > (savedRows[previous].reviewedAt || 0)) newest.set(group,i);
      }
      for (let i = 0; i < rows.length; i++) {
        const row = rows[i], saved = savedRows[i];
        if (epoch !== revision || n !== fetchNumber) return;
        const box = document.createElement('section'); box.className = 'codi-work-card';
        await show(row,saved,box,epoch,!row.consentId || newest.get(row.consentId) === i);
        fragment.append(box);
      }
      const entries = await api('/' + room + '/history');
      if (entries.length) {
        const list = (await native()?.assistants?.().catch(() => ({})))?.list || [];
        const history = document.createElement('details'), title = document.createElement('summary');
        title.textContent = '외부 비서 전달 이력'; history.append(title);
        for (const entry of entries) {
          const saved = await local().read(account,key(entry.id));
          const line = document.createElement('p');
          line.textContent = new Date(entry.sent).toLocaleString('ko-KR', {timeZone:'Asia/Seoul'}) + ' · ' +
            (saved?.label || routeLabel(entry.slot,list)) + ' · ' + purposeLabel(entry.summary) + ' · ' + entry.fields.join(', ');
          history.append(line);
        }
        fragment.append(history);
      }
      if (epoch === revision && n === fetchNumber) cards.replaceChildren(fragment);
    } finally {
      if (epoch === revision && n === fetchNumber) timer = setTimeout(background,30000);
    }
  }
  function background() { if (!document.hidden) void refresh().catch(() => {}); }
  async function incoming(account, conversation) {
    if (!conversation || !account || account !== owner) return {choices:[],selected:null};
    const rows = await pendingRows(account,conversation);
    const available = [];
    for (const row of rows) if (await local().read(account,key(row.id))) available.push(row);
    return candidates(available,Date.now());
  }
  async function review(account,conversation,id,inputId,text) {
    const rows = await pendingRows(account,conversation);
    const row = rows.find(r => r.id === id);
    const saved = await local().read(account,key(id));
    if (!row || !saved || owner !== account) throw Error();
    if (saved.inputId === inputId && saved.report) return;
    const related = rows.filter(r => r.card === row.card && r.slot !== row.slot && r.state === 'RETURNED'
      && r.consentId === row.consentId);
    const peers = [];
    for (const peer of related) {
      const other = await local().read(account,key(peer.id));
      if (other?.answer) peers.push({id:peer.id,text:other.answer});
    }
    const response = await api('/' + conversation + '/' + id + '/review', {inputId,plan:saved.text,text,peers});
    await local().handoff(account,id,{...saved,inputId,answer:text,report:response.report,reviewedAt:Date.now()});
    if (owner === account && room === conversation) await refresh();
  }
  window.codiDelegations = {consentCard, incoming, review, restore:(account,conversation) => {
    bind(account,conversation); background();
  }};
  window.addEventListener('codi-session',e => {
    const next = e.detail?.principal;
    if (owner !== next) bind(next,null);
  });
  window.addEventListener('pageshow',background);
  document.addEventListener('visibilitychange',background);
})();
