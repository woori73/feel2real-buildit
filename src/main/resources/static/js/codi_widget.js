// 홈 화면 코디 위젯: 「코디 위젯 만들어 줘」 버튼·명령과 위젯에서 들어온 음성 대화(?voice=1) 시작.
(function () {
  'use strict';
  const MESSAGES = {
    requested: '휴대폰이 홈 화면에 코디 위젯을 놓을지 물어봐요. 「추가」를 눌러 주세요.',
    already: '코디 위젯이 이미 홈 화면에 있어요. 오늘 할 일을 새로 불러왔어요.',
    unsupported: '이 휴대폰 홈 화면은 자동 추가를 지원하지 않아요. 홈 화면을 길게 눌러 위젯 → 코디를 골라 주세요.',
    missing: '홈 화면 위젯은 코디 앱 최신 버전에서 만들 수 있어요.',
    failed: '위젯을 만들지 못했어요. 잠시 뒤 다시 말해 주세요.'
  };

  function isWidgetCommand(text) {
    const t = String(text || '').replace(/\s+/g, '');
    return t.length <= 30 && /위젯/.test(t) && /(만들|추가|놓|달아|깔아|붙여|해줘|해주세요|설치)/.test(t);
  }

  function wantsVoice(search) {
    return new URLSearchParams(search || '').get('voice') === '1';
  }

  async function pinWidget(plugin) {
    if (!plugin?.requestPin) return MESSAGES.missing;
    try {
      const { status } = await plugin.requestPin();
      return MESSAGES[status] || MESSAGES.failed;
    } catch {
      return MESSAGES.failed;
    }
  }

  // Prefer the voice conversation (codiTalk, codi_voice_talk.js); fall back to the dictation mic.
  // Both are enabled only after the session loads, so press the first one that becomes ready.
  function startVoiceWhenReady(doc, schedule = setTimeout, tries = 40) {
    const button = doc.getElementById('codiTalk') || doc.getElementById('codiWorkMic');
    if (button && !button.disabled) { button.click(); return; }
    if (tries > 0) schedule(() => startVoiceWhenReady(doc, schedule, tries - 1), 250);
  }

  function bindCodiWidget(win, doc) {
    const plugin = win.Capacitor?.Plugins?.CodiWidget;
    const status = doc.getElementById('codiWorkStatus');
    const say = text => { if (status) status.textContent = text; };
    const pin = async () => say(await pinWidget(plugin));

    doc.addEventListener('submit', event => {
      const input = doc.getElementById('codiWorkCommand');
      if (event.target?.id !== 'codiWorkForm' || !input || !isWidgetCommand(input.value)) return;
      event.preventDefault();
      event.stopImmediatePropagation();
      input.value = '';
      pin();
    }, true);

    if (plugin) {
      Promise.resolve(plugin.isSupported?.()).then(result => {
        const nav = doc.querySelector('.codi-bar nav');
        if (!nav || doc.getElementById('codiWidgetPin')) return;
        const button = doc.createElement('button');
        button.type = 'button';
        button.id = 'codiWidgetPin';
        button.className = 'codi-widget-pin';
        button.textContent = result?.placed ? '위젯 새로 고침' : '코디 위젯 만들어 줘';
        button.addEventListener('click', pin);
        nav.appendChild(button);
      }).catch(() => {});
      // Logged-in page load: let the home widget pick up today's lines with the fresh session.
      Promise.resolve(plugin.refresh?.()).catch(() => {});
    }

    if (wantsVoice(win.location?.search)) {
      win.history?.replaceState?.(null, '', win.location.pathname);
      startVoiceWhenReady(doc);
    }
  }

  const api = { isWidgetCommand, wantsVoice, pinWidget, startVoiceWhenReady, bindCodiWidget, MESSAGES };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document !== 'undefined' && typeof window !== 'undefined') bindCodiWidget(window, document);
})();
