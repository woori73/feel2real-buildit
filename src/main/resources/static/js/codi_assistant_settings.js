(() => {
  /** 등록된 비서 이름만 한 줄로(번호·앱 패키지는 보이지 않는다). 없으면 빈 글. */
  function summary(list) {
    const names = [];
    for (const item of Array.isArray(list) ? list : []) {
      const name = typeof item?.label === 'string' ? item.label.trim() : '';
      if (name && !names.includes(name)) names.push(name);
    }
    return names.length ? '등록된 비서: ' + names.join(', ') : '';
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { summary }; return; }

  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin.registerAssistant) return;
  button.hidden = false;
  // 등록한 비서는 이름 바꾸기·빼기, 새 비서는 설치된 AI 비서 앱 가운데서 고른다.
  button.title = '등록한 비서의 이름을 바꾸거나 빼고, 설치된 AI 비서 앱을 새로 추가해요.';
  const names = document.createElement('p');
  names.className = 'codi-assistant-names';
  names.setAttribute('role', 'status');
  names.hidden = true;
  button.insertAdjacentElement('afterend', names);
  const refresh = async () => {
    try {
      const result = await plugin.assistants();
      names.textContent = summary(result?.list);
    } catch { names.textContent = ''; }
    names.hidden = !names.textContent;
  };
  refresh();
  button.onclick = async () => {
    button.disabled = true;
    try {
      const result = await plugin.registerAssistant();
      if (result.slot) button.textContent = '저장했어요 · 비서 설정 · 이름 붙이기';
      else if (result.removed) button.textContent = '뺐어요 · 비서 설정 · 이름 붙이기';
    } catch (error) {
      button.textContent = (error.message || '저장하지 못했어요.') + ' · 비서 설정 · 이름 붙이기';
    } finally {
      button.disabled = false;
      refresh();
    }
  };
})();
