'use strict';

async function copyText(win, text) {
  const platform = win.Capacitor?.getPlatform?.();
  if (platform === 'android' || platform === 'ios') await win.Capacitor.Plugins.Clipboard.write({ string: text });
  else await win.navigator.clipboard.writeText(text);
}

/** 연결 안내의 「이름 복사」「주소 복사」 버튼. 실패하면 길게 눌러 복사하라고 알린다. */
function bindConnectorCopy(win, steps) {
  const status = steps.querySelector('[data-copy-status]');
  let timer;
  const bind = (button, kind, done) => {
    if (!button) return;
    button.addEventListener('click', async () => {
      const value = steps.querySelector(`[data-copy-value="${kind}"]`).textContent.trim();
      win.clearTimeout(timer);
      try {
        await copyText(win, value);
        status.textContent = done;
        timer = win.setTimeout(() => { status.textContent = ''; }, 2500);
      } catch {
        status.textContent = `${value} — 길게 눌러 복사하세요.`;
      }
    });
  };
  bind(steps.querySelector('[data-copy-connector]'), 'url', '주소를 복사했습니다');
  bind(steps.querySelector('[data-copy-name]'), 'name', '이름을 복사했습니다');
}

if (typeof module !== 'undefined') module.exports = { bindConnectorCopy };
if (typeof document !== 'undefined') document.querySelectorAll('.codi-steps').forEach(steps => bindConnectorCopy(window, steps));
