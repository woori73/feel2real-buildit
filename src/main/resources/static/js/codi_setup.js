(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const fields = {name:'이름', school:'학교', grade:'학년', className:'반', enrolledOn:'등록일', monthlyFee:'월 수강료', memo:'메모'};
  const days = {MON:'월', TUE:'화', WED:'수', THU:'목', FRI:'금', SAT:'토', SUN:'일'};
  let data, draft, lastImport, requestId, editClassId, fileRows;
  let busy = false;
  let withdrawnPreview;
  function el(tag, text) {
    const node = document.createElement(tag);
    if (text != null) node.textContent = text;
    return node;
  }
  function button(text, action) {
    const node = el('button', text);
    node.type = 'button';
    node.onclick = () => run(action);
    return node;
  }
  async function run(action) {
    if (busy) return;
    busy = true;
    $('notice').textContent = '';
    try { await action(); }
    catch (error) { $('notice').textContent = error.message || '잠시 후 다시 시도해 주세요.'; }
    finally { busy = false; }
  }
  async function api(path = '', method = 'GET', body) {
    const response = await fetch('/api/dashboard/codi-setup' + path, {
      method, credentials:'same-origin', cache:'no-store',
      headers:body ? {'Content-Type':'application/json'} : {}, body:body ? JSON.stringify(body) : undefined
    });
    if (response.status === 401) { location.replace('/codi'); throw new Error('로그인이 필요합니다.'); }
    if (!response.ok) {
      const error = await response.json().catch(() => ({}));
      const failure = new Error(error.message || (response.status === 403
        ? '이 학원의 원장만 사용할 수 있습니다.' : '저장하지 못했습니다. 입력한 값을 확인해 주세요.'));
      failure.status = response.status;
      throw failure;
    }
    const text = await response.text();
    return text ? JSON.parse(text) : null;
  }
  function step(number) {
    for (let i = 1; i <= 4; i++) $('step' + i).hidden = number !== i;
    document.querySelector('nav').hidden = number === 4;
    document.querySelectorAll('[data-step]').forEach(b => {
      if (Number(b.dataset.step) === number) b.setAttribute('aria-current', 'step'); else b.removeAttribute('aria-current');
    });
    $('notice').textContent = '';
    window.scrollTo(0, 0);
  }
  function invalidate() {
    draft = null; requestId = null; $('previewBox').hidden = true;
  }
  function row(values = {}) {
    if ($('rows').children.length >= 100) throw new Error('한 번에 100명까지 입력해 주세요.');
    const tr = el('tr');
    for (const [key,label] of Object.entries(fields)) {
      const td = el('td'), input = el('input');
      input.setAttribute('aria-label', label);
      input.dataset.key = key;
      input.value = values[key] ?? '';
      if (key === 'monthlyFee' || key === 'grade') input.inputMode = 'numeric';
      td.append(input); tr.append(td);
    }
    const td = el('td');
    td.append(button('행 삭제', () => { tr.remove(); invalidate(); }));
    tr.append(td); $('rows').append(tr);
    invalidate();
  }
  function readRows() {
    return Array.from($('rows').rows, tr => {
      const out = {};
      for (const input of tr.querySelectorAll('input')) {
        const value = input.value.trim(), key = input.dataset.key;
        if (key === 'name' || value) out[key] = ['grade','monthlyFee'].includes(key) && /^[0-9]+$/.test(value) ? Number(value) : value;
      }
      return out;
    });
  }
  // CSV quoted fields can contain commas, double quotes and line breaks.
  function csv(text) {
    const records = []; let record = [], cell = '', quoted = false;
    text = text.replace(/^\uFEFF/, '');
    for (let i = 0; i < text.length; i++) {
      const c = text[i];
      if (c === '"') {
        if (quoted && text[i+1] === '"') { cell += '"'; i++; } else quoted = !quoted;
      } else if (!quoted && c === ',') { record.push(cell); cell = ''; }
      else if (!quoted && (c === '\n' || c === '\r')) {
        if (c === '\r' && text[i+1] === '\n') i++;
        record.push(cell); records.push(record); record = []; cell = '';
      } else cell += c;
    }
    if (quoted) throw new Error('CSV의 따옴표와 열 구분을 확인해 주세요.');
    if (cell || record.length) { record.push(cell); records.push(record); }
    return records;
  }
  function isoDate(value) { return value instanceof Date ? value.toISOString().slice(0,10) : value; }
  async function openFile(file) {
    if (!file) return;
    if (file.size > 2 * 1024 * 1024) throw new Error('2MB 이하의 명단을 선택해 주세요.');
    const ext = file.name.split('.').pop().toLowerCase();
    let rows;
    if (ext === 'csv') rows = csv(await file.text());
    else if (ext === 'xlsx') {
      try { rows = await window.readXlsxFile(file); }
      catch { throw new Error('엑셀 파일을 열 수 없습니다. 첫 시트와 파일 형식을 확인해 주세요.'); }
    } else throw new Error('엑셀(xlsx) 또는 CSV 파일을 선택해 주세요.');
    if (rows.length < 2 || rows.length > 101) throw new Error('첫 줄에 열 이름을 두고 학생 1~100명을 입력해 주세요.');
    fileRows = rows;
    const box = $('mapping'); box.hidden = false; box.replaceChildren(el('h2','열 맞추기'));
    for (const [key,title] of Object.entries(fields)) {
      const label = el('label',title), select = el('select'); select.dataset.key = key;
      select.add(new Option('사용하지 않음',''));
      rows[0].forEach((header,i) => {
        if (header != null) select.add(new Option(String(header),String(i),false,
          [title.replace(/\s/g,''),key].includes(String(header).trim().replace(/\s/g,''))));
      });
      label.append(select); box.append(label);
    }
    box.append(button('표에 적용', () => {
      const cols = Array.from(box.querySelectorAll('select')).filter(s => s.value !== '');
      if (!cols.some(s => s.dataset.key === 'name')) throw new Error('이름에 해당하는 열을 골라 주세요.');
      if (new Set(cols.map(s => s.value)).size !== cols.length) throw new Error('각 항목에는 서로 다른 열을 골라 주세요.');
      $('rows').replaceChildren();
      for (const record of fileRows.slice(1)) row(Object.fromEntries(cols.map(s => [s.dataset.key, isoDate(record[Number(s.value)])])));
      fileRows = null; box.replaceChildren(); box.hidden = true;
    }));
  }
  function setClass(c) {
    editClassId = c?.classId; const form = $('classForm').elements;
    form.name.value = c?.name || ''; form.start.value = c?.startTime || ''; form.end.value = c?.endTime || '';
    $('weekdays').querySelectorAll('input').forEach(i => i.checked = c?.weekdays?.includes(i.value) || false);
    $('classTitle').textContent = c ? '반 수정' : '반 만들기';
  }
  function closeWithdrawnPreview() {
    withdrawnPreview = null;
    $('withdrawnPreview').hidden = true;
    $('withdrawnRows').replaceChildren();
  }
  async function refresh() {
    closeWithdrawnPreview();
    data = await api();
    lastImport = data.recentImportId;
    $('undo').hidden = !lastImport;
    $('profile').elements.name.value = data.profile.name || '';
    const {account, pendingAccount, pendingEffectiveAt, billingAccountRequestedAt} = data.profile;
    $('billingAccountNotice').hidden = !billingAccountRequestedAt;
    $('billingAccountNotice').textContent = billingAccountRequestedAt
      ? '수납 계좌 변경 요청 알림 · ' + billingAccountRequestedAt.slice(0, 16).replace('T', ' ') + ' (한국 시간)' : '';
    await refreshBillingReauth();
    const description = value => [value.bank, value.maskedNumber, value.holder].join(' · ');
    $('activeBillingAccount').textContent = account ? '사용 중 · ' + description(account) : '사용 중인 수납 계좌가 없습니다.';
    $('pendingBillingAccount').hidden = !pendingAccount;
    $('pendingBillingAccount').textContent = pendingAccount
      ? '적용 대기 · ' + description(pendingAccount) + ' · ' + pendingEffectiveAt.slice(0, 16).replace('T', ' ') + ' (한국 시간)' : '';
    $('cancelBillingAccount').hidden = !pendingAccount;
    $('classList').replaceChildren();
    for (const c of data.classes) {
      const line = el('div'); line.className = 'class-row';
      line.append(el('p', [c.name, c.weekdays.map(d => days[d]).join('·'), [c.startTime,c.endTime].filter(Boolean).join('–')].filter(Boolean).join(' · ')),
        button('수정', () => setClass(c)), button('삭제', async () => {
          if (c.memberCount) throw new Error('학생을 먼저 옮겨 주세요.');
          if (!confirm('이 반을 삭제할까요?')) return;
          await api('/classes/' + c.classId, 'DELETE'); setClass(null); await refresh();
        }));
      $('classList').append(line);
    }
    $('studentCount').textContent = data.students.length + '명';
    $('roster').replaceChildren();
    for (const student of data.students) {
      const details = el('details'); details.append(el('summary',student.name));
      details.addEventListener('toggle', () => {
        if (details.open && details.children.length === 1) details.append(studentForm(student));
      });
      $('roster').append(details);
    }
    $('finish').disabled = data.students.length === 0;
  }
  async function refreshBillingReauth() {
    const naver = data.profile.billingReauthMethod === 'NAVER';
    const password = $('billing-account').elements.password;
    $('billingPassword').hidden = naver;
    password.disabled = naver;
    password.required = !naver;
    $('naverBillingReauth').hidden = !naver;
    $('requestBillingAccount').disabled = naver;
    if (!naver) return;
    const native = window.Capacitor?.isNativePlatform?.();
    const login = $('naverBillingLogin');
    if (native) {
      const settings = new URL('/codi/setup?billingReauth=browser#billing-account', location.origin);
      login.href = settings.href;
      const launcher = window.Capacitor.Plugins?.AppLauncher;
      if (launcher) login.onclick = event => {
        event.preventDefault();
        run(async () => {
          if (!(await launcher.openUrl({url: settings.href})).completed) {
            throw new Error('브라우저에서 코디 학원 설정을 열어 주세요.');
          }
        });
      };
      $('billingReauthStatus').textContent = '휴대폰 브라우저에서 네이버로 다시 로그인하고 수납 계좌를 등록해 주세요.';
      return;
    }
    const {verified} = await api('/billing-account/reauth');
    $('requestBillingAccount').disabled = !verified;
    const failed = new URLSearchParams(location.search).get('billingReauth') === 'failed';
    $('billingReauthStatus').textContent = verified ? '네이버 재로그인을 확인했습니다. 5분 안에 요청해 주세요.'
      : failed ? '같은 네이버 계정으로 다시 로그인해 주세요.' : '네이버로 다시 로그인한 뒤 5분 안에 요청해 주세요.';
    if (location.hash === '#billing-account' || new URLSearchParams(location.search).get('billingReauth') === 'browser') {
      $('billing-account').scrollIntoView({block: 'start'});
    }
  }
  function studentForm(s) {
    const form = el('div'), inputs = {};
    for (const key of ['school','grade','monthlyFee','memo']) {
      const label = el('label',fields[key]), input = el(key === 'grade' ? 'select' : 'input');
      if (key === 'grade') for (const [value, name] of [['', '모름'], ...StudentGrade.OPTIONS]) input.add(new Option(name, value));
      input.value = key==='grade' ? StudentGrade.value(s.school, s.grade) || '' : s[key] ?? '';
      if (key === 'monthlyFee') { input.type='number'; input.min='0'; }
      inputs[key] = input; label.append(input); form.append(label);
    }
    const group = el('fieldset'); group.append(el('legend','배정 반'));
    const choices = data.classes.map(c => {
      const label = el('label',c.name), input = el('input'); input.type='checkbox'; input.value=c.classId;
      input.checked=s.classes.includes(c.classId); label.append(input); group.append(label); return input;
    });
    form.append(group,button('변경 저장',async () => {
      const edit = {classes:choices.filter(c => c.checked).map(c => Number(c.value))};
      for (const [key,input] of Object.entries(inputs)) {
        edit[key] = ['grade','monthlyFee'].includes(key) ? (input.value === '' ? null : Number(input.value)) : input.value;
      }
      await api('/students/'+s.id,'PUT',edit); await refresh(); $('notice').textContent='학생 정보를 저장했습니다.';
    }),button('퇴원 처리',async () => {
      if (!confirm('이 학생을 퇴원 처리할까요? 기존 출결과 수납 기록은 보관합니다.')) return;
      await api('/students/'+s.id+'/withdraw','POST'); await refresh(); $('notice').textContent='퇴원 처리했습니다.';
    }));
    return form;
  }
  for (const [value,title] of Object.entries(days)) {
    const label = el('label',title), input = el('input'); input.type='checkbox'; input.value=value;
    label.prepend(input); $('weekdays').append(label);
  }
  const heading = el('tr'); Object.values(fields).forEach(label => heading.append(el('th',label)));
  heading.append(el('th','')); $('head').append(heading);
  document.querySelectorAll('[data-step]').forEach(b => b.onclick = () => step(Number(b.dataset.step)));
  $('later').onclick = () => run(async () => { await api('/later','POST'); location.assign('/codi'); });
  $('profile').onsubmit = event => { event.preventDefault(); run(async () => {
    await api('/profile', 'PUT', {name:event.target.elements.name.value});
    await refresh(); step(2);
  }); };
  $('billing-account').onsubmit = event => { event.preventDefault(); run(async () => {
    const form = event.target;
    const f = form.elements;
    try {
      await api('/billing-account', 'PUT', {
        bank:f.bank.value.trim(), number:f.number.value.trim(), holder:f.holder.value.trim(),
        ...(!f.password.disabled && {password:f.password.value})
      });
    } catch (error) {
      if (error.status === 403 && data.profile.billingReauthMethod === 'NAVER') await refreshBillingReauth();
      throw error;
    } finally {
      f.password.value = '';
      f.number.value = '';
    }
    form.reset();
    await refresh();
    $('notice').textContent = '수납 계좌 변경을 요청했습니다.';
  }); };
  $('cancelBillingAccount').onclick = () => run(async () => {
    await api('/billing-account', 'DELETE');
    await refresh();
    $('notice').textContent = '수납 계좌 변경 요청을 취소했습니다.';
  });
  // 허용한 AI 채널: 앱(코디가 아는 비서 앱 또는 직접 입력한 패키지) + 대화방 위에 보이는 채널 이름.
  const OTHER_APP = '__other__';
  async function refreshAiChannels() {
    const {channels, apps} = await api('/ai-channels');
    const select = $('aiChannelApp'), chosen = select.value;
    select.replaceChildren(new Option('앱 고르기', ''));
    for (const app of apps) select.add(new Option(app.name, app.androidPackage));
    select.add(new Option('목록에 없는 앱(패키지 직접 입력)', OTHER_APP));
    select.value = [...select.options].some(o => o.value === chosen) ? chosen : '';
    $('aiChannelPackage').hidden = select.value !== OTHER_APP;
    $('aiChannelEmpty').hidden = channels.length > 0;
    $('aiChannelList').replaceChildren(...channels.map(channel => {
      const line = el('li');
      line.append(el('span', channel.channelName + ' · ' + (channel.appName || channel.appPackage)),
        button('삭제', async () => {
          if (!confirm('「' + channel.channelName + '」 채널을 지울까요? 이 채널에도 보내기 전에 먼저 묻습니다.')) return;
          await api('/ai-channels/' + channel.id, 'DELETE');
          await refreshAiChannels();
          $('notice').textContent = 'AI 채널을 지웠습니다.';
        }));
      return line;
    }));
  }
  $('aiChannelApp').onchange = () => { $('aiChannelPackage').hidden = $('aiChannelApp').value !== OTHER_APP; };
  $('ai-channels').onsubmit = event => { event.preventDefault(); run(async () => {
    const f = event.target.elements;
    const appPackage = f.app.value === OTHER_APP ? f.pkg.value.trim() : f.app.value;
    if (!appPackage) throw new Error('앱을 골라 주세요.');
    await api('/ai-channels', 'POST', {appPackage, channelName: f.channel.value.trim()});
    f.channel.value = ''; f.pkg.value = '';
    await refreshAiChannels();
    $('notice').textContent = 'AI 채널을 추가했습니다.';
  }); };
  // 모든 연결 끊기: 확인 창에서 「확인」을 눌러야만 끊는다.
  $('disconnectAll').onclick = () => run(async () => {
    if (!confirm('연결한 AI 비서, 비서방 링크, 내 폰 연결을 모두 끊을까요?\n다시 쓰려면 하나씩 다시 연결해야 합니다.')) return;
    const result = await api('/disconnect-all', 'POST');
    $('notice').textContent = 'AI 연결 ' + result.mcpConnections + '개, 비서방 링크 ' + result.assistantRoomLinks
      + '개, 내 폰 연결 ' + result.phoneHelper + '개를 끊었습니다.';
  });
  $('classForm').onreset = event => { event.preventDefault(); setClass(null); };
  $('classForm').onsubmit = event => { event.preventDefault(); run(async () => {
    const f=event.target.elements;
    const values={name:f.name.value,weekdays:Array.from($('weekdays').querySelectorAll(':checked'), i => i.value), startTime:f.start.value,endTime:f.end.value};
    await api('/classes'+(editClassId ? '/'+editClassId : ''),editClassId ? 'PUT' : 'POST',values);
    setClass(null); await refresh(); $('notice').textContent='반을 저장했습니다.';
  }); };
  $('toStudents').onclick = () => step(3);
  $('file').onchange = event => run(async () => {
    const file = event.target.files[0]; event.target.value=''; await openFile(file);
  });
  $('rows').oninput=invalidate; $('add').onclick=() => run(() => row());
  $('preview').onclick=() => run(async () => {
    requestId ??= crypto.randomUUID();
    const result=await api('/imports','POST',{requestId,rows:readRows()});
    draft=result; const summary=result.summary; $('previewRows').replaceChildren();
    const counts={NEW:0,EXISTS:0,CHECK:0};
    for (const line of summary.rows) {
      counts[line.status]++;
      $('previewRows').append(el('li',line.row+'행 · '+line.displayName+' · '+line.status+(line.reason?' · '+line.reason:'')));
    }
    $('totals').textContent='새 학생 '+counts.NEW+'명 · 이미 등록 '+counts.EXISTS+'명 · 확인 필요 '+counts.CHECK+'명';
    $('confirm').disabled=!counts.NEW; $('previewBox').hidden=false;
  });
  $('confirm').onclick=() => run(async () => {
    if (!draft) return;
    await api('/imports/'+draft.jobId+'/confirm','POST',{planHash:draft.planHash});
    $('rows').replaceChildren(); row();
    await refresh(); $('notice').textContent='새 학생을 등록했습니다. 10분 안에 되돌릴 수 있습니다.';
  });
  $('undo').onclick=() => run(async () => {
    if (!confirm('이번에 등록한 학생 묶음을 되돌릴까요?')) return;
    await api('/imports/'+lastImport+'/undo','POST'); $('undo').hidden=true; lastImport=null; await refresh();
    $('notice').textContent='이번 등록을 되돌렸습니다.';
  });
  $('previewWithdrawn').onclick = () => run(async () => {
    closeWithdrawnPreview();
    withdrawnPreview = await api('/students/withdrawn-cleanup');
    const {students, assignmentCount} = withdrawnPreview;
    $('withdrawnTotals').textContent = assignmentCount
      ? students.length + '명의 배정 ' + assignmentCount + '건을 해제합니다. 기존 출결과 수납 기록은 보관합니다.'
      : '묶음에서 제외할 퇴원생이 없습니다.';
    for (const student of students) {
      $('withdrawnRows').append(el('li', student.name + ' · ' + student.classes.join(', ')));
    }
    $('confirmWithdrawn').hidden = assignmentCount === 0;
    $('withdrawnPreview').hidden = false;
    $('withdrawnTitle').focus();
  });
  $('cancelWithdrawn').onclick = () => {
    closeWithdrawnPreview();
    $('previewWithdrawn').focus();
  };
  $('confirmWithdrawn').onclick = () => run(async () => {
    if (!withdrawnPreview?.assignmentCount) return;
    const {planHash} = withdrawnPreview;
    closeWithdrawnPreview();
    $('previewWithdrawn').focus();
    const result = await api('/students/withdrawn-cleanup', 'POST', {planHash});
    await refresh();
    $('notice').textContent = '묶음에서 퇴원생 배정 ' + result.releasedAssignments + '건을 해제했습니다.';
  });
  $('finish').onclick=() => run(async () => { await refresh(); if (data.students.length) step(4); });
  window.addEventListener('pageshow', e => { if (e.persisted) location.reload(); });
  row(); step(1); run(async () => {
    try { await refreshAiChannels(); } catch { $('aiChannelEmpty').textContent = 'AI 채널 목록을 불러오지 못했습니다.'; }
    await refresh();
    if (location.hash === '#billing-account') $('billing-account').scrollIntoView();
  });
})();
