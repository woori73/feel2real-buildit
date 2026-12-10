(() => {
  const WAIT = 30 * 60 * 1000;
  function candidates(rows, now) {
    const choices = rows.filter(r => r.state !== 'RETURNED');
    const waiting = choices.filter(r => r.state === 'WAITING' && Date.parse(r.sent) + WAIT > now);
    // ACTION_SEND gives no authenticated sender. With two possible replies the owner picks.
    return {choices, selected: choices.length === 1 && waiting.length === 1 ? waiting[0].id : null};
  }
  // 화면에는 기기에 등록한 비서의 앱 이름을 보인다. 모르면 자리 번호로 보인다.
  function assistantLabel(slot, list) {
    const known = (Array.isArray(list) ? list : []).find(a => a?.slot === slot && typeof a.name === 'string' && a.name);
    return known ? known.name : '비서 ' + slot;
  }
  if (typeof module !== 'undefined') module.exports = {candidates, assistantLabel};
  if (typeof document === 'undefined') return;
  const local = () => window.codiLocalAttachments;
  const native = () => window.Capacitor?.Plugins?.CodiShare;
  const assistantList = async () => native()?.assistants ? (await native().assistants().catch(() => null))?.list || [] : [];
  const cards = document.getElementById('codiDelegationCards');
  const notice = document.getElementById('codiDelegationNote');
  let owner, room, revision = 0, timer;
  const prefix = 'handoff/';
  async function api(path, payload) {
    const options = payload === undefined ? {} : {method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify(payload)};
    const response = await fetch('/api/dashboard/codi-agent/delegations' + path, {...options,cache:'no-store'});
    if (!response.ok) throw Error('위임 기록을 확인하지 못했어요.');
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
  async function slots(plan, account, conversation, cardId) {
    if (owner !== account) throw Error();
    const rows = await pendingRows(account,conversation);
    const targets = plan.app === 'ASSISTANTS' ? [1,2] : [Number(plan.app.slice(-1)) || (plan.app === 'ASSISTANT_B' ? 2 : 1)];
    return targets.filter(slot => !rows.some(r => r.slot === slot && r.card === cardId && r.state !== 'EXPIRED'));
  }
  const opening = new Set();
  async function open(args) {
    const key = [args.owner,args.room,args.cardId,args.slot].join('/');
    if (opening.has(key)) return;
    opening.add(key);
    try { await openOnce(args); } finally { opening.delete(key); }
  }
  async function openOnce({owner:account,room:conversation,cardId,slot,source,text,durableReceipt}) {
    if (owner !== account || !account || !conversation) throw Error();
    bind(account, conversation);
    const epoch = revision;
    const id = crypto.randomUUID();
    const summary = /여행|일정|당일치기/.test(text) ? '일정조사' : /비교/.test(text) ? '자료비교' : '공개조사';
    const start = {id,room:conversation,card:cardId,slot,summary};
    if (window.codiChatPrivacy?.hasMobileNumber(text)) throw Error();
    const previous = await pendingRows(account,conversation);
    if (epoch !== revision) throw Error();
    const group = previous.filter(r => r.card === cardId && r.state !== 'EXPIRED');
    if (group.some(r => r.slot === slot) || new Set(group.map(r => r.slot)).size >= 2)
      throw Object.assign(Error('이미 맡긴 일입니다. 진행 카드를 확인해 주세요.'), {name:'CodiBlocked'});
    const record = {start, text, source, durableReceipt};
    if (durableReceipt) await local().handoff(account,id,{...record,launching:true});
    if (epoch !== revision) return;
    if (source) await native().handoff({source,text,id});
    else if (native()?.open) await native().open({text});
    else if (navigator.share) await navigator.share({text});
    else throw Object.assign(Error('이 브라우저에서는 공유창을 열 수 없어요.'),{name:'CodiBlocked'});
    if (epoch !== revision) return;
    // Keep the same receipt id across network retries. A retry never re-opens the external app.
    start.openedAt = new Date().toISOString();
    await local().handoff(account,id,{...record,pending:true});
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
  async function show(row, saved, box, epoch) {
    const title = document.createElement('p');
    const label = assistantLabel(row.slot, await assistantList());
    title.textContent = label + ' · ' + row.summary + ' · ' +
      ({WAITING:'맡김 · 결과 기다리는 중',RETURNED:'검토 완료',EXPIRED:'30분 동안 결과가 돌아오지 않았어요.'}[row.state]);
    box.append(title);
    if (saved?.text) {
      const detail = document.createElement('details'), label = document.createElement('summary');
      label.textContent = '맡긴 내용'; detail.append(label,document.createTextNode(saved.text)); box.append(detail);
    }
    if (saved?.report) {
      const result = document.createElement('p');
      result.style.whiteSpace = 'pre-wrap'; result.textContent = saved.report; box.append(result);
    }
    if (row.state !== 'EXPIRED') return;
    const route = '/' + row.room + '/' + row.id;
    async function dismiss() { await api(route + '/dismiss',{}); await refresh(); }
    if (saved) {
      async function reopen(a) {
        if (epoch !== revision) return;
        await open({owner,room,cardId:row.card,slot:a.slot,source:a.source,text:saved.text,durableReceipt:a.durableReceipt});
        if (epoch === revision) await dismiss();
      }
      btn(box,'다시 열기',async () => {
        if (!saved.source) { await reopen({slot:row.slot}); return; }
        const {list} = await native().assistants();
        const selected = list.find(a => a.slot === row.slot);
        if (!selected) throw Error();
        await reopen(selected);
      });
      btn(box,'다른 비서에 맡기기',async () => {
        const {list} = native()?.assistants ? await native().assistants() : {list:[1,2,3,4,5].map(slot=>({slot}))};
        if (epoch !== revision) return;
        const others = list.filter(a => a.slot !== row.slot);
        if (!others.length) { notice.textContent = '설정에서 다른 비서를 추가해 주세요.'; return; }
        const choices = document.createElement('div');
        for (const a of others) btn(choices,assistantLabel(a.slot,[a]) + '에 맡기기',() => reopen(a));
        box.querySelector('[data-others]')?.remove(); choices.dataset.others = ''; box.append(choices);
      });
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
      for (const row of rows) {
        const saved = await local().read(account,key(row.id));
        if (epoch !== revision || n !== fetchNumber) return;
        const box = document.createElement('section'); box.className = 'codi-work-card';
        await show(row,saved,box,epoch); fragment.append(box);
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
    const list = await assistantList();
    return candidates(available.map(row => ({...row,label:assistantLabel(row.slot,list)})),Date.now());
  }
  async function review(account,conversation,id,inputId,text) {
    const rows = await pendingRows(account,conversation);
    const row = rows.find(r => r.id === id);
    const saved = await local().read(account,key(id));
    if (!row || !saved || owner !== account) throw Error();
    if (saved.inputId === inputId && saved.report) return;
    const peer = rows.find(r => r.card === row.card && r.slot !== row.slot && r.state === 'RETURNED');
    const other = peer && await local().read(account,key(peer.id));
    const response = await api('/' + conversation + '/' + id + '/review', {inputId,plan:saved.text,text,
      peerId:other?.answer ? peer.id : null,peerText:other?.answer || null});
    await local().handoff(account,id,{...saved,inputId,answer:text,report:response.report});
    if (owner === account && room === conversation) await refresh();
  }
  window.codiDelegations = {slots, open, incoming, review, restore:(account,conversation) => {
    bind(account,conversation); background();
  }};
  window.addEventListener('codi-session',e => {
    const next = e.detail?.principal;
    if (owner !== next) bind(next,null);
  });
  window.addEventListener('pageshow',background);
  document.addEventListener('visibilitychange',background);
})();
