(() => {
  /** 등록된 비서 이름만 한 줄로(번호·앱 패키지는 보이지 않는다). 없으면 빈 글. */
  function summary(list) {
    const names = [];
    for (const item of Array.isArray(list) ? list : []) {
      const name = typeof item?.label === 'string' ? shortName(item.label) : '';
      if (name && !names.includes(name)) names.push(name);
    }
    return names.join(' · ');
  }
  /** 공유 화면 이름(「Muse에게 질문하기」)은 앱 이름(「Muse」)만 남긴다. */
  function shortName(label) {
    return String(label ?? '').trim().replace(/\s*(?:에게|한테|에)\s*(?:질문하기|물어보기|보내기|공유하기|공유|묻기)$/, '').trim();
  }
  const BUTTON = '비서 설정';
  /**
   * 비서 설정 창을 닫은 뒤 버튼 글은 늘 「비서 설정」(저장 결과는 아래 이름 줄이 바로 보여 준다).
   * 오류만 잠깐 앱이 보낸 한국어 안내로 바꾼다(자바스크립트 오류 문구는 「저장하지 못했어요.」로 바꾼다).
   */
  function buttonLabel(result, error) {
    if (error) {
      const message = typeof error?.message === 'string' ? error.message.trim() : '';
      const friendly = /[가-힣]/.test(message) && !/[A-Za-z]{3,}/.test(message) ? message : '저장하지 못했어요.';
      return friendly;
    }
    return BUTTON;
  }
  if (typeof module !== 'undefined' && module.exports) { module.exports = { summary, shortName, buttonLabel }; return; }

  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin.registerAssistant) return;
  button.hidden = false;
  // 등록한 비서는 이름 바꾸기·삭제, 새 비서는 설치된 AI 비서 앱 가운데서 고른다.
  button.title = '등록한 비서의 이름을 바꾸거나 삭제하고, 설치된 AI 비서 앱을 새로 추가해요.';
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
      setTimeout(() => { button.textContent = BUTTON; }, 4000);
    } finally {
      button.disabled = false;
      refresh();
    }
  };
})();
