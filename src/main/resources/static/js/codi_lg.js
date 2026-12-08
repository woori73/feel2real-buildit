(() => {
  const byId = id => document.getElementById(id);
  const dialog = byId('codiLgConnect');
  const input = byId('codiLgPat');
  const grant = byId('codiLgGrant');
  const status = byId('codiLgStatus');
  const save = byId('codiLgSave');
  function open() {
    if (dialog.open) return;
    status.textContent = '';
    input.value = '';
    grant.checked = false;
    dialog.showModal();
  }
  byId('codiWorkForm').addEventListener('submit', event => {
    const composer = byId('codiWorkCommand');
    if (!/^(?:코디야[, ]*)?(?:LG|엘지)\s*(?:로봇)?청소기\s*연결(?:해\s*(?:줘|주세요))?[.! ]*$/i.test(composer.value.trim())) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    composer.value = '';
    composer.dispatchEvent(new Event('input'));
    open();
  }, true);
  function fromLink() { if (location.hash === '#lg-thinq') open(); }
  window.addEventListener('hashchange', fromLink);
  fromLink();
  byId('codiLgClose').onclick = () => dialog.close();
  dialog.addEventListener('close', () => { input.value = ''; });
  async function post(url, body) {
    const res = await fetch(url, {method:'POST', credentials:'same-origin', cache:'no-store',
      headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)});
    if (!res.ok) throw Error();
    return res.json();
  }
  save.onclick = async () => {
    if (!grant.checked || !input.value.trim()) {
      status.textContent = '열쇠를 붙여넣고 기기 제어에 동의해 주세요.';
      return;
    }
    save.disabled = true;
    try {
      await post('/codi/agent/connect', {accepted:true, deviceControl:true});
      const result = await post('/api/codi/vault/lg-thinq', {pat:input.value.trim()});
      status.textContent = result.message;
    } catch (_) {
      status.textContent = '연결을 확인하지 못했어요. 다시 시도해 주세요.';
    } finally {
      input.value = '';
      save.disabled = false;
    }
  };
})();
