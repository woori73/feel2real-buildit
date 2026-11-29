(function () {
  'use strict';
  function parseCommand(value, selected) {
    const text = value.trim();
    const match = text.match(/^(.*?)\s+(등원|결석|지각|조퇴)(?:했어|했어요|이야|으로\s*(?:기록|처리)해\s*줘)?[.!]?$/);
    const types = { 등원: 'CHECK_IN', 결석: 'ABSENT', 지각: 'LATE', 조퇴: 'EARLY_LEAVE' };
    return { query: match ? match[1].trim() : text, eventType: match ? types[match[2]] : selected };
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { parseCommand };
  if (typeof document === 'undefined') return;
  const $ = id => document.getElementById(id);
  const api = '/api/dashboard/attendance';
  let owner = null;
  let active = false;
  let version = 0;
  let pending = null;
  let flow = null;
  let draft = null;
  const receipts = new Map();
  function say(text) { $('attendanceStatus').textContent = text; }
  function pose(value) { if (active) window.dispatchEvent(new CustomEvent('codi-work-pose', { detail: value })); }
  function controls() {
    const locked = !owner || Boolean(pending) || Boolean(draft);
    for (const id of ['attendanceName', 'attendanceType', 'attendanceAt']) $(id).disabled = locked;
    $('attendanceSearch').disabled = locked || !$('attendanceName').value.trim();
    $('attendanceApprove').disabled = !owner || Boolean(pending) || !draft;
    $('attendanceDiscard').disabled = Boolean(pending);
    $('attendanceRetryPreview').disabled = !owner || Boolean(pending);
    $('attendanceChoices').querySelectorAll('button').forEach(button => { button.disabled = !owner || Boolean(pending); });
    $('attendanceReceipts').querySelectorAll('button').forEach(button => { button.disabled = !owner || Boolean(pending); });
  }
  function clear() {
    version++;
    if (pending) pending.abort();
    pending = null;
    flow = null;
    draft = null;
    receipts.clear();
    $('attendanceName').value = '';
    $('attendanceType').value = 'CHECK_IN';
    $('attendanceAt').value = '';
    $('attendanceChoices').hidden = true;
    $('attendanceChoices').querySelector('div').replaceChildren();
    $('attendancePreview').hidden = true;
    $('attendanceSummary').textContent = '';
    $('attendanceRetryPreview').hidden = true;
    $('attendanceReceipts').replaceChildren();
    $('attendanceRecent').hidden = true;
    say('');
    controls();
  }
  function description(summary) {
    const labels = { CHECK_IN: '등원', ABSENT: '결석', LATE: '지각', EARLY_LEAVE: '조퇴' };
    return [summary?.student || summary?.target?.displayName || '선택한 학생',
      summary?.grade == null ? '학년 미확인' : summary.grade + '학년',
      Array.isArray(summary?.classes) && summary.classes.length ? '반 ' + summary.classes.join(', ') : '반 미확인',
      labels[summary?.eventType] || '', summary?.occurredAt || ''].filter(Boolean).join(' · ');
  }
  async function request(path, payload) {
    if (!owner || pending) return null;
    const expectedOwner = owner;
    const expectedVersion = ++version;
    const controller = new AbortController();
    pending = controller;
    const timer = setTimeout(() => controller.abort(), 60000);
    controls();
    pose('work');
    try {
      const response = await fetch(api + path, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
        signal: controller.signal, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) });
      if (owner !== expectedOwner || version !== expectedVersion) return null;
      if (response.status === 401 || (response.status === 403 && response.headers.get('X-Password-Change-Required') === 'true')) {
        clear();
        location.replace(response.status === 401 ? '/?login=required&returnUrl=%2Fcodi' : '/account/password-change');
        return null;
      }
      const result = await response.json();
      if (owner !== expectedOwner || version !== expectedVersion) return null;
      if (response.status === 409 && result.code === 'AMBIGUOUS_STUDENT') return result;
      if (!response.ok) {
        const messages = { 400: '학생 이름·출결 구분·시각을 확인해 주세요.', 403: '학원 원장 계정과 사업체 권한을 확인해 주세요.',
          404: '출결 초안을 찾을 수 없습니다.', 409: '초안 상태가 달라졌습니다. 다시 확인해 주세요.',
          503: '학원 연결 설정을 확인해 주세요.' };
        throw new Error(messages[response.status] || '응답을 확인하지 못했습니다. 같은 요청으로 다시 확인해 주세요.');
      }
      return result;
    } catch (error) {
      if (owner === expectedOwner && version === expectedVersion) {
        say(error instanceof TypeError || error instanceof SyntaxError || error.name === 'AbortError'
          ? '연결을 확인하고 같은 요청으로 다시 시도해 주세요.' : error.message);
        pose('error');
      }
      return null;
    } finally {
      clearTimeout(timer);
      if (pending === controller) { pending = null; controls(); }
    }
  }
  function choose(title, items, label, action) {
    $('attendanceChoiceTitle').textContent = title;
    const container = $('attendanceChoices').querySelector('div');
    container.replaceChildren();
    for (const item of items) {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = label(item);
      button.addEventListener('click', () => action(item));
      container.append(button);
    }
    $('attendanceChoices').hidden = false;
    controls();
  }
  function candidates(items) {
    const list = Array.isArray(items) ? items : [];
    if (!list.length) { say('일치하는 학생이 없습니다. 이름과 사업체를 확인해 주세요.'); return; }
    choose('대상 학생을 골라 주세요.', list,
      item => [item.displayName, item.grade == null ? '학년 미확인' : item.grade + '학년',
        (item.classes || []).join(', ') || '반 미확인', '학생 #' + item.studentId].join(' · '),
      item => {
        flow.studentId = item.studentId;
        flow.studentRef = item.studentRef;
        void preview();
      });
    say('여러 학생이 있습니다. 원장님이 대상을 선택해 주세요.');
    pose('read');
  }
  async function search() {
    say('학생을 찾고 있습니다.');
    const result = await request('/search', { query: flow.query, businessId: flow.businessId });
    if (!result) return;
    if (result.status === 'BUSINESS_REQUIRED') {
      choose('사업체를 선택해 주세요.', result.businesses || [], item => item.name, item => {
        flow.businessId = item.businessId;
        void search();
      });
      say('출결을 기록할 사업체를 선택해 주세요.');
      return;
    }
    flow.businessId = result.businessId;
    const items = Array.isArray(result.matches) ? result.matches : [];
    if (items.length === 1) {
      flow.studentId = items[0].studentId;
      flow.studentRef = items[0].studentRef;
      await preview();
    } else candidates(items);
  }
  async function preview() {
    $('attendanceChoices').hidden = true;
    $('attendanceRetryPreview').hidden = true;
    say('출결 초안을 확인하고 있습니다.');
    const expected = flow;
    const result = await request('/preview', { requestId: flow.requestId, businessId: flow.businessId,
      studentId: flow.studentId, studentRef: flow.studentRef, eventType: flow.eventType, occurredAt: flow.occurredAt });
    if (flow !== expected) return;
    if (!result) { $('attendanceRetryPreview').hidden = false; return; }
    if (result.code === 'AMBIGUOUS_STUDENT') { candidates(result.candidates); return; }
    if (result.status === 'ALREADY_RECORDED') {
      say('같은 날짜와 구분의 출결이 이미 있습니다. 새로 기록하지 않았습니다.');
      pose('result');
      return;
    }
    if (result.status !== 'review_required' || !result.jobId || !result.planHash) {
      say('출결 초안 상태를 다시 확인해 주세요.');
      return;
    }
    draft = result;
    $('attendanceSummary').textContent = description(result.summary);
    $('attendancePreview').hidden = false;
    say('초안입니다. 원장님이 승인하면 기록됩니다.');
    pose('read');
    controls();
  }
  function renderReceipts() {
    const list = $('attendanceReceipts');
    list.replaceChildren();
    for (const receipt of receipts.values()) {
      const row = document.createElement('li');
      const text = document.createElement('p');
      text.textContent = description(receipt.summary) + (receipt.cancelled ? ' · 취소됨' : ' · 기록 완료');
      row.append(text);
      if (!receipt.cancelled) {
        const undo = document.createElement('button');
        undo.type = 'button';
        undo.textContent = '10분 안에 취소';
        undo.addEventListener('click', async () => {
          say('출결 취소 결과를 확인하고 있습니다.');
          const result = await request('/undo', { jobId: receipt.jobId, planHash: receipt.planHash });
          if (!result) return;
          if (result.status === 'cancelled') {
            receipt.cancelled = true;
            renderReceipts();
            say('출결 기록을 취소했습니다.');
            pose('result');
          } else say('취소 상태를 확인해 주세요.');
        });
        row.append(undo);
      }
      list.append(row);
    }
    $('attendanceRecent').hidden = receipts.size === 0;
    controls();
  }
  $('attendanceRequest').addEventListener('submit', event => {
    event.preventDefault();
    if (!owner || pending || draft) return;
    const parsed = parseCommand($('attendanceName').value, $('attendanceType').value);
    if (!parsed.query) return;
    flow = { ...parsed, requestId: crypto.randomUUID(), occurredAt: $('attendanceAt').value || null };
    $('attendanceType').value = parsed.eventType;
    $('attendanceChoices').hidden = true;
    $('attendanceRetryPreview').hidden = true;
    void search();
  });
  $('attendanceName').addEventListener('input', controls);
  $('attendanceRetryPreview').addEventListener('click', () => { if (flow?.studentId) void preview(); });
  $('attendanceDiscard').addEventListener('click', () => {
    if (pending) return;
    draft = null;
    flow = null;
    $('attendancePreview').hidden = true;
    say('초안을 취소했습니다. 출결은 기록하지 않았습니다.');
    controls();
  });
  $('attendanceApprove').addEventListener('click', async () => {
    if (!draft || pending) return;
    const approved = draft;
    say('승인한 출결을 기록하고 있습니다.');
    const result = await request('', { jobId: approved.jobId, planHash: approved.planHash });
    if (!result) return;
    if (result.status === 'completed') {
      receipts.set(approved.jobId, { jobId: approved.jobId, planHash: approved.planHash, summary: result.summary || approved.summary });
      renderReceipts();
      draft = null;
      flow = null;
      $('attendancePreview').hidden = true;
      say('출결을 기록했습니다.');
      pose('result');
    } else if (result.status === 'ALREADY_RECORDED') {
      draft = null;
      flow = null;
      $('attendancePreview').hidden = true;
      say('같은 날짜와 구분의 출결이 이미 있어 새로 기록하지 않았습니다.');
    } else say('출결을 기록하지 못했습니다. 초안 상태를 다시 확인해 주세요.');
    controls();
  });
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (owner !== next) clear();
    owner = next;
    controls();
  });
  window.addEventListener('codi-tool', event => { active = event.detail?.active && event.detail?.tool === 'attendance'; });
  controls();
})();
