(() => {
  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin.registerAssistant) return;
  button.hidden = false;
  // 같은 앱을 다시 고르면 그 비서의 이름만 바꾼다(번호는 그대로).
  button.title = '비서 앱을 고르고 부를 이름을 적어요. 이미 등록한 앱을 고르면 이름을 바꿉니다.';
  button.onclick = async () => {
    button.disabled = true;
    try {
      const result = await plugin.registerAssistant();
      if (result.slot) button.textContent = '저장했어요 · 비서 설정 · 이름 붙이기';
    } catch (error) {
      button.textContent = (error.message || '저장하지 못했어요.') + ' · 비서 설정 · 이름 붙이기';
    } finally { button.disabled = false; }
  };
})();
