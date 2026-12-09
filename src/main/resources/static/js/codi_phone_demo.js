(() => {
  const phone = window.Capacitor?.Plugins?.PhoneDemo;
  if (!phone || !window.Capacitor.isNativePlatform?.() || !window.Capacitor.isPluginAvailable?.('PhoneDemo')) return;
  const setup = document.getElementById('codiPhoneSetup'), start = document.getElementById('codiPhoneStart');
  const input = document.getElementById('codiWorkCommand'), status = document.getElementById('codiWorkStatus');
  if (!setup || !start || !input || !status) return;
  const close = () => document.getElementById('codiMenuClose')?.click();
  let active = false, epoch = 0;
  window.addEventListener('codi-session', async event => {
    const generation = ++epoch;
    active = false;
    setup.hidden = start.hidden = !event.detail?.principal;
    if (setup.hidden) return;
    try { const result = await phone.ready(); if (generation === epoch) active = result.enabled; }
    catch (_) { /* The normal conversation remains available. */ }
  });
  setup.onclick = async () => {
    close();
    try { const response = await phone.configure(); status.textContent = response?.message || ''; }
    catch (error) { status.textContent = error.message; }
  };
  start.onclick = async () => {
    close();
    const goal = input.value.trim();
    if (!goal) { status.textContent = '할 일을 입력하거나 말해 주세요.'; input.focus(); return; }
    try { await phone.start({goal}); }
    catch (error) { status.textContent = error.message; }
  };
  window.codiPhoneRequest = async goal => {
    if (!active) return false;
    const robot = /청소|충전대/.test(goal);
    if (robot) {
      try { if (!(await phone.isRobotRequest({goal})).matched) return false; }
      catch (_) { return false; }
    } else if (/(다른\s*비서|비서들?에게|비서한테)/.test(goal) && /설명회/.test(goal)) {
      // 비서실장 시연: 기기에서 위임 카드(보낼 곳·지시문 전체)를 띄우고 승인해야 시작한다.
    } else if (!/(카톡|카카오톡|네이버 지도|유튜브)/.test(goal) || !/(보내|찾아|검색|재생|틀어)/.test(goal)) return false;
    try { await phone.start({goal}); } catch (error) { status.textContent = error.message; }
    return true;
  };
  phone.addListener('completed', event => {
    const answer = document.createElement('p');
    answer.className = 'codi-answer';
    answer.textContent = event.message;
    document.getElementById('codiWorkLog')?.append(answer);
  });
})();
