(() => {
  const button = document.getElementById('codiRegisterAssistant');
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!button || !window.Capacitor?.isPluginAvailable?.('CodiShare') || !plugin.registerAssistant) return;
  button.hidden = false;
  button.onclick = async () => {
    button.disabled = true;
    try {
      const result = await plugin.registerAssistant();
      if (result.slot) button.textContent = (result.name || '비서 ' + result.slot) + ' 등록됨 · 비서 추가';
    } catch (error) {
      button.textContent = (error.message || '등록하지 못했어요.') + ' · 비서 추가';
    } finally { button.disabled = false; }
  };
})();
