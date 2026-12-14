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
  /** 설정 줄 오른쪽 회색 값: 이름 두 개까지, 나머지는 「외 n」(줄이 넘치지 않게). */
  function shortSummary(list, max = 2) {
    const names = summary(list).split(' · ').filter(Boolean);
    return names.slice(0, max).join(' · ') + (names.length > max ? ' 외 ' + (names.length - max) : '');
  }
  const BUTTON = '비서';
  /**
   * 비서 설정 창을 닫은 뒤 줄 이름은 늘 「비서」(저장 결과는 오른쪽 이름 값이 바로 보여 준다).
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
  if (typeof module !== 'undefined' && module.exports) { module.exports = { summary, shortSummary, shortName, buttonLabel }; return; }

  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin.registerAssistant) return;
  button.hidden = false;
  // 등록한 비서는 이름 바꾸기·삭제, 새 비서는 설치된 AI 비서 앱 가운데서 고른다.
  button.title = '등록한 비서의 이름을 바꾸거나 삭제하고, 설치된 AI 비서 앱을 새로 추가해요.';
  const name = button.querySelector('.codi-row-label') || button, original = name.textContent.trim() || BUTTON;
  const names = document.getElementById('codiAssistantNames');
  const refresh = async () => {
    if (!names) return;
    try {
      const result = await plugin.assistants();
      names.textContent = shortSummary(result?.list) || '추가하기';
    } catch { names.textContent = ''; }
  };
  refresh();
  button.onclick = async () => {
    button.disabled = true;
    try {
      await plugin.registerAssistant();
      name.textContent = original;
    } catch (error) {
      name.textContent = buttonLabel(undefined, error);
      setTimeout(() => { name.textContent = original; }, 4000);
    } finally {
      button.disabled = false;
      refresh();
    }
  };
})();
