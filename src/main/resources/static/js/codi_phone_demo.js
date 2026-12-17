(() => {
  const phone = window.Capacitor?.Plugins?.PhoneDemo;
  if (!phone || !window.Capacitor.isNativePlatform?.() || !window.Capacitor.isPluginAvailable?.('PhoneDemo')) return;
  const setup = document.getElementById('codiPhoneSetup'), start = document.getElementById('codiPhoneStart');
  const input = document.getElementById('codiWorkCommand'), status = document.getElementById('codiWorkStatus');
  const diagnose = document.getElementById('codiPhoneDiagnose');
  const notice = document.getElementById('codiNoticeAccess');
  if (!setup || !start || !input || !status) return;
  // 시연 단추는 설정 시트의 「고급」 안에 있다. 누르면 설정을 닫고 대화 화면으로 돌아간다.
  const close = () => { document.getElementById('codiSettings')?.close(); document.getElementById('codiDrawer')?.close(); };
  let active = false, epoch = 0;
  window.addEventListener('codi-session', async event => {
    const generation = ++epoch;
    active = false; window.codiPhoneReady = false;
    setup.hidden = start.hidden = !event.detail?.principal;
    if (diagnose) diagnose.hidden = setup.hidden;
    if (notice) notice.hidden = setup.hidden;
    if (setup.hidden) return;
    try { const result = await phone.ready(); if (generation === epoch) window.codiPhoneReady = active = result.enabled === true; }
    catch (_) { /* The normal conversation remains available. */ }
  });
  setup.onclick = async () => {
    close();
    try { const response = await phone.configure(); status.textContent = response?.message || ''; }
    catch (error) { status.textContent = error.message; }
  };
  // 카톡 화면 진단: 휴대폰 화면에만 결과가 보인다(이 페이지·서버로 값이 오지 않음).
  if (diagnose) diagnose.onclick = async () => {
    close();
    try { const response = await phone.diagnose(); status.textContent = response?.message || ''; }
    catch (error) { status.textContent = error.message; }
  };
  // 비서 알림 받기: 알림 접근 설정을 연다(켜기는 원장이 누른다).
  if (notice) notice.onclick = async () => {
    close();
    try { const response = await phone.noticeAccess(); status.textContent = response?.message || ''; }
    catch (error) { status.textContent = error.message; }
  };
  // 메뉴의 「휴대폰으로 하기」도 낱말로 고르지 않는다. 입력한 말을 코디에게 보내 뜻으로 판단하게 한다.
  start.onclick = () => {
    close();
    if (!input.value.trim()) { status.textContent = '할 일을 입력하거나 말해 주세요.'; input.focus(); return; }
    document.getElementById('codiWorkForm')?.requestSubmit();
  };
  // 서버 모델의 phone_action 카드(구조화된 값)만 실행한다. 같은 카드는 한 번만.
  const ran = new Set();
  window.codiPhoneAction = async (plan, cardId) => {
    if (!active || !plan || ran.has(cardId)) return false;
    ran.add(cardId);
    try { await phone.run({ app: plan.app, action: plan.action, target: plan.target || '', message: plan.message || '', record: plan.record === 'true' }); }
    catch (error) { status.textContent = error.message; }
    return true;
  };
  phone.addListener('completed', event => {
    const answer = document.createElement('p');
    answer.className = 'codi-answer';
    answer.textContent = event.message;
    document.getElementById('codiWorkLog')?.append(answer);
  });
})();
