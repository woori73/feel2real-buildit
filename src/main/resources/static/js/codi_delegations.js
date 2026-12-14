(() => {
  const WAIT = 30 * 60 * 1000;
  function candidates(rows, now) {
    const choices = rows.filter(r => r.state !== 'RETURNED');
    const waiting = choices.filter(r => r.state === 'WAITING' && Date.parse(r.sent) + WAIT > now);
    // ACTION_SEND gives no authenticated sender. With two possible replies the owner picks.
    return {choices, selected: choices.length === 1 && waiting.length === 1 ? waiting[0].id : null};
  }
  const MAX_ASSISTANTS = 10;
  // 카드 대상 → 맡길 칸 번호. ASSISTANTS(두 곳)는 1·2, ASSISTANT_A·B는 1·2, ASSISTANT_n은 n(3~10).
  function targetSlots(app) {
    if (app === 'ASSISTANTS') return [1,2];
    if (app === 'ASSISTANT_A') return [1];
    if (app === 'ASSISTANT_B') return [2];
    const n = Number(/^ASSISTANT_(\d+)$/.exec(app || '')?.[1]);
    return Number.isInteger(n) && n >= 1 && n <= MAX_ASSISTANTS ? [n] : [];
  }
  // 원장이 붙인 이름(기본 「비서 N」·빈 이름·제어문자는 이름 없음으로 본다).
  function cleanName(value) {
    const name = String(value ?? '').replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim()
      .replace(/\s*(?:에게|한테|에)\s*(?:질문하기|물어보기|보내기|공유하기|공유|묻기)$/, '').trim().slice(0, 20).trim();
    return !name || /^비서\s*(?:10|[1-9AB])$/.test(name) ? '' : name;
  }
  // 진행 카드에 보일 비서 이름: 맡길 때 저장한 이름 → 지금 기기에 등록된 같은 칸의 이름 → 「비서 N」.
  function delegationLabel(slot, savedName, list) {
    const live = Array.isArray(list) ? list.find(a => a?.slot === slot)?.label : '';
    return cleanName(savedName) || cleanName(live) || '비서 ' + slot;
  }
  // 진행 카드 한 줄: 「Claude에게 맡긴 일: (지시 첫 줄) — 결과를 받으면 여기에 보입니다」. 지시 글은 이 기기에만 있으므로 없으면 첫 줄 없이.
  // 예전에는 「Claude · 공개조사 · 맡김 · 결과 기다리는 중」처럼 낱말로 고른 분류(공개조사 등)를 보여 무슨 일인지 알 수 없었다(2026-12-11).
  const STATE_LINE = {WAITING:'결과를 받으면 여기에 보입니다', RETURNED:'결과를 받아 검토했어요',
    EXPIRED:'30분 동안 결과가 돌아오지 않았어요.'};
  function instructionLine(text) {
    const line = String(text ?? '').replace(/^\s*\[코디 위임\]\s*/, '').split('\n').map(l => l.trim()).find(Boolean) || '';
    return line.length > 60 ? line.slice(0, 60) + '…' : line;
  }
  function progressTitle(label, text, state) {
    const line = instructionLine(text);
    return label + '에게 맡긴 일' + (line ? ': ' + line : '') + ' — ' + (STATE_LINE[state] || STATE_LINE.WAITING);
  }
  if (typeof module !== 'undefined') module.exports = {candidates, targetSlots, delegationLabel, instructionLine, progressTitle};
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
    const targets = targetSlots(plan.app);
    return targets.filter(slot => !rows.some(r => r.slot === slot && r.card === cardId && r.state !== 'EXPIRED'));
  }
  const opening = new Set();
  async function open(args) {
    const key = [args.owner,args.room,args.cardId,args.slot].join('/');
    if (opening.has(key)) return;
    opening.add(key);
    try { await openOnce(args); } finally { opening.delete(key); }
  }
  async function openOnce({owner:account,room:conversation,cardId,slot,name,source,text,durableReceipt}) {
    if (owner !== account || !account || !conversation) throw Error();
    bind(account, conversation);
    const epoch = revision;
    const id = crypto.randomUUID();
    // 서버 위임 표의 분류 칸(정해진 세 값만 저장, 지시 원문은 서버로 보내지 않음). 화면에는 보이지 않는다.
    const summary = /여행|일정|당일치기/.test(text) ? '일정조사' : /비교/.test(text) ? '자료비교' : '공개조사';
    const start = {id,room:conversation,card:cardId,slot,summary};
    if (window.codiChatPrivacy?.hasMobileNumber(text)) throw Error();
    const previous = await pendingRows(account,conversation);
    if (epoch !== revision) throw Error();
    const group = previous.filter(r => r.card === cardId && r.state !== 'EXPIRED');
    if (group.some(r => r.slot === slot) || new Set(group.map(r => r.slot)).size >= 2)
      throw Object.assign(Error('이미 맡긴 일입니다. 진행 카드를 확인해 주세요.'), {name:'CodiBlocked'});
    const record = {start, text, source, durableReceipt, name: cleanName(name) || undefined};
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
  async function show(row, saved, box, epoch, list) {
    const title = document.createElement('p');
    const label = delegationLabel(row.slot, saved?.name, list);
    title.textContent = progressTitle(label, saved?.text, row.state);
    box.append(title);
    if (saved?.text) {
      const detail = document.createElement('details'), label = document.createElement('summary');
      label.textContent = '맡긴 지시 전체 보기'; detail.append(label,document.createTextNode(saved.text)); box.append(detail);
    }
    if (saved?.report) {
      const result = document.createElement('p');
      result.style.whiteSpace = 'pre-wrap'; result.textContent = saved.report; box.append(result);
    }
    const route = '/' + row.room + '/' + row.id;
    async function dismiss() { await api(route + '/dismiss',{}); await refresh(); }
    // 기다리는 중에도 언제든 거둘 수 있다(외부 앱에 이미 보낸 글은 그 앱에서 지운다).
    if (row.state === 'WAITING') { btn(box,'취소',dismiss); return; }
    if (row.state !== 'EXPIRED') return;
    if (saved) {
      async function reopen(a) {
        if (epoch !== revision) return;
        await open({owner,room,cardId:row.card,slot:a.slot,name:a.label,source:a.source,text:saved.text,durableReceipt:a.durableReceipt});
        if (epoch === revision) await dismiss();
      }
      btn(box,'다시 열기',async () => {
        if (!saved.source) { await reopen({slot:row.slot,label:saved.name}); return; }
        const {list} = await native().assistants();
        const selected = list.find(a => a.slot === row.slot);
        if (!selected) throw Error();
        await reopen(selected);
      });
      btn(box,'다른 비서에 맡기기',async () => {
        const {list} = native()?.assistants ? await native().assistants()
          : {list:Array.from({length:MAX_ASSISTANTS},(_,i)=>({slot:i + 1}))};
        if (epoch !== revision) return;
        const others = list.filter(a => a.slot !== row.slot);
        if (!others.length) { notice.textContent = '설정에서 다른 비서를 추가해 주세요.'; return; }
        const choices = document.createElement('div');
        for (const a of others) btn(choices,delegationLabel(a.slot,'',[a]) + '에 맡기기',() => reopen(a));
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
      // 기기에 등록된 비서 이름(맡길 때 이름을 저장하지 못한 예전 기록에 쓴다).
      const list = rows.length && native()?.assistants ? (await native().assistants().catch(() => null))?.list : null;
      if (epoch !== revision || n !== fetchNumber) return;
      const fragment = document.createDocumentFragment();
      for (const row of rows) {
        const saved = await local().read(account,key(row.id));
        if (epoch !== revision || n !== fetchNumber) return;
        const box = document.createElement('section'); box.className = 'codi-work-card';
        await show(row,saved,box,epoch,list); fragment.append(box);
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
