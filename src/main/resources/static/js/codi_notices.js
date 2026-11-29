(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  const api = '/api/dashboard/parent-notices';
  let principal = null;
  let active = false;
  let tool = 'notices';
  let pending = null;
  let requestId = null;
  let approvedRequest = null;
  let saved = false;
  let usageVersion = 0;

  function pose(value) { if (active && tool === 'notices') window.dispatchEvent(new CustomEvent('codi-work-pose', { detail: value })); }
  function controls() {
    $('noticeGenerate').disabled = !principal || Boolean(pending) || Boolean(approvedRequest && !saved) || !instruction();
    $('noticeSave').disabled = !principal || Boolean(pending) || !requestId || saved;
    for (const id of ['noticeTitle', 'noticeBody']) $(id).readOnly = Boolean(approvedRequest);
    $('noticeDiscard').disabled = Boolean(pending) || Boolean(approvedRequest);
  }
  function instruction() { return $('noticeInstruction').value.trim(); }
  function clear() {
    usageVersion++;
    if (pending) pending.abort();
    pending = null;
    requestId = null;
    approvedRequest = null;
    saved = false;
    $('noticeInstruction').value = '';
    $('noticeTitle').value = '';
    $('noticeBody').value = '';
    $('noticePreview').hidden = true;
    $('noticeStatus').textContent = '';
    $('noticeUsage').textContent = '이번 달 안내문 사용량 확인 중';
    controls();
  }
  function problem(error) {
    return error instanceof TypeError || error instanceof SyntaxError || error.name === 'AbortError'
      ? '연결을 확인하고 다시 시도해 주세요.' : error.message;
  }
  async function call(path, body, controller) {
    const timer = setTimeout(() => controller.abort(), 60000);
    try {
      const response = await fetch(api + path, {
        credentials: 'same-origin', cache: 'no-store', signal: controller.signal,
        ...(body ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) } : {})
      });
      if (response.status === 401) {
        clear();
        location.replace('/?login=required&returnUrl=%2Fcodi');
        throw new Error('로그인해 주세요.');
      }
      if (response.status === 403 && response.headers.get('X-Password-Change-Required') === 'true') {
        clear();
        location.replace('/account/password-change');
        throw new Error('비밀번호를 변경해 주세요.');
      }
      if (!response.ok) {
        const messages = { 403: '학원 원장 계정으로 이용해 주세요.', 409: '이 요청은 이미 다른 내용으로 저장됐습니다. 저장한 안내문을 확인해 주세요.',
          429: '잠시 후 다시 요청해 주세요.', 502: '안내문 초안 생성에 실패했습니다. 다시 요청해 주세요.',
          503: '안내문 작성 서비스를 연결할 수 없습니다.' };
        throw new Error(messages[response.status] || '요청을 마치지 못했습니다. 연결을 확인해 주세요.');
      }
      return await response.json();
    } finally { clearTimeout(timer); }
  }
  async function usage() {
    const version = ++usageVersion;
    const owner = principal;
    const controller = new AbortController();
    try {
      const result = await call('/monthly-confirmed', null, controller);
      if (version !== usageVersion || owner !== principal || !principal) return;
      if (!Number.isSafeInteger(result.monthlyConfirmed) || result.monthlyConfirmed < 0) throw new Error();
      $('noticeUsage').textContent = '이번 달 안내문 ' + result.monthlyConfirmed + '건';
    } catch (error) {
      if (version === usageVersion && owner === principal && principal) $('noticeUsage').textContent = '사용량을 확인하지 못했습니다. 학원 업무 탭을 다시 열어 확인해 주세요.';
    }
  }
  function select(work) {
    active = work;
    $('codiWorkTab').setAttribute('aria-pressed', String(work));
    $('codiGeneralTab').setAttribute('aria-pressed', String(!work));
    const notices = tool === 'notices';
    $('codiWorkArea').hidden = !work;
    $('codiChat').classList.toggle('work-mode', work);
    $('codiNotices').hidden = !work || !notices;
    $('codiAttendance').hidden = !work || notices;
    $('codiNoticeTab').setAttribute('aria-pressed', String(notices));
    $('codiAttendanceTab').setAttribute('aria-pressed', String(!notices));
    $('codiStream').hidden = work;
    $('codiGeneralComposer').hidden = work;
    $('codiPresence').setAttribute('aria-label', work ? '코디 학원 업무' : '코디 자유대화');
    document.querySelector('.codi-greeting h2').textContent = work ? (notices ? '학부모 안내문' : '학생 출결') : '무엇이 궁금하세요?';
    document.querySelector('.codi-greeting p').textContent = work ? '확인하고 승인하면 저장됩니다.' : '코디와 자유롭게 대화하세요.';
    window.dispatchEvent(new CustomEvent('codi-tool', { detail: { active: work, tool } }));
    if (work && notices && principal) void usage();
  }
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (principal !== next) clear();
    principal = next;
    controls();
    if (active && tool === 'notices' && principal) void usage();
  });
  $('codiNoticeTab').addEventListener('click', () => { tool = 'notices'; select(true); });
  $('codiAttendanceTab').addEventListener('click', () => { tool = 'attendance'; select(true); });
  $('codiWorkTab').addEventListener('click', () => select(true));
  $('codiGeneralTab').addEventListener('click', () => select(false));
  $('noticeInstruction').addEventListener('input', controls);
  $('noticeBody').addEventListener('input', () => {
    $('noticeLength').textContent = $('noticeBody').value.length + ' / 200';
  });
  $('noticeRequest').addEventListener('submit', async event => {
    event.preventDefault();
    if (!principal || pending || !instruction()) return;
    const owner = principal;
    const controller = new AbortController();
    pending = controller;
    $('noticePreview').hidden = true;
    requestId = null;
    approvedRequest = null;
    saved = false;
    controls();
    pose('work');
    $('noticeStatus').textContent = '안내문 초안을 작성하고 있습니다.';
    try {
      const draft = await call('/preview', { message: instruction() }, controller);
      if (principal !== owner || pending !== controller) return;
      if (!draft.requestId || draft.kind !== 'NOTICE' || typeof draft.title !== 'string' || typeof draft.body !== 'string') throw new Error('초안을 확인하지 못했습니다.');
      requestId = draft.requestId;
      $('noticeTitle').value = draft.title;
      $('noticeBody').value = draft.body;
      $('noticeLength').textContent = draft.body.length + ' / 200';
      $('noticePreview').hidden = false;
      $('noticeStatus').textContent = '초안입니다. 원장님이 승인하면 저장됩니다.';
      pose('write');
    } catch (error) {
      if (pending === controller) {
        $('noticeStatus').textContent = problem(error);
        pose('error');
      }
    } finally {
      if (pending === controller) { pending = null; controls(); }
    }
  });
  $('noticePreview').addEventListener('submit', async event => {
    event.preventDefault();
    if (!principal || pending || !requestId || saved) return;
    const owner = principal;
    const title = $('noticeTitle').value.trim();
    const body = $('noticeBody').value.trim();
    if (!title || title.length > 80 || !body || body.length > 200) return;
    // Freeze the approved payload and reuse its ID when a response is lost.
    approvedRequest ||= { requestId, kind: 'NOTICE', title, body };
    const controller = new AbortController();
    pending = controller;
    controls();
    pose('work');
    $('noticeStatus').textContent = '승인한 안내문을 저장하고 있습니다.';
    try {
      const result = await call('', approvedRequest, controller);
      if (principal !== owner || pending !== controller) return;
      if (!result.id) throw new Error('저장 결과를 확인하지 못했습니다. 같은 내용으로 다시 확인해 주세요.');
      saved = true;
      $('noticeStatus').textContent = '안내문 초안을 저장했습니다.';
      pose('result');
      await usage();
    } catch (error) {
      if (pending === controller) {
        $('noticeStatus').textContent = problem(error) + ' 같은 내용으로 다시 저장을 눌러 결과를 확인할 수 있습니다.';
        pose('error');
      }
    } finally {
      if (pending === controller) { pending = null; controls(); }
    }
  });
  $('noticeDiscard').addEventListener('click', clear);
  controls();
})();
