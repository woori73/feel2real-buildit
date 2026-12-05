'use strict';

function bindConnectorCopy(win, steps) {
  const address = steps.querySelector('code').textContent.trim();
  const status = steps.querySelector('[data-copy-status]');
  let timer;
  steps.querySelector('[data-copy-connector]').addEventListener('click', async () => {
    win.clearTimeout(timer);
    try {
      const platform = win.Capacitor?.getPlatform?.();
      if (platform === 'android' || platform === 'ios') await win.Capacitor.Plugins.Clipboard.write({ string: address });
      else await win.navigator.clipboard.writeText(address);
      status.textContent = '주소를 복사했습니다';
      timer = win.setTimeout(() => { status.textContent = ''; }, 2500);
    } catch {
      status.textContent = '위 주소를 길게 눌러 복사하세요.';
    }
  });
}

if (typeof module !== 'undefined') module.exports = { bindConnectorCopy };
if (typeof document !== 'undefined') document.querySelectorAll('.codi-steps').forEach(steps => bindConnectorCopy(window, steps));
