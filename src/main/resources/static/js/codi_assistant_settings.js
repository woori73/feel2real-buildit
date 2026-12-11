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
  const BUTTON = '비서 설정 · 이름 붙이기';
  /**
   * 비서 설정 창을 닫은 뒤 버튼 글. 앱이 아무것도 돌려주지 않으면(취소) 그대로 두고,
   * 오류는 앱이 보낸 한국어 안내만 보여 준다(자바스크립트 오류 문구는 「저장하지 못했어요.」로 바꾼다).
   */
  function buttonLabel(result, error) {
    if (error) {
      const message = typeof error?.message === 'string' ? error.message.trim() : '';
      const friendly = /[가-힣]/.test(message) && !/[A-Za-z]{3,}/.test(message) ? message : '저장하지 못했어요.';
      return friendly + ' · ' + BUTTON;
    }
    if (result?.slot) return '저장했어요 · ' + BUTTON;
    if (result?.removed) return '뺐어요 · ' + BUTTON;
    return BUTTON;
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { summary, buttonLabel }; return; }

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
      button.textContent = buttonLabel(await plugin.registerAssistant());
    } catch (error) {
      button.textContent = buttonLabel(undefined, error);
    } finally {
      button.disabled = false;
      refresh();
    }
  };
})();
