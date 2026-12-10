// 홈 화면 코디 위젯: 메뉴 「홈 화면 위젯」 버튼·「코디 위젯 만들어 줘」 명령과 위젯에서 들어온 음성 대화(?voice=1) 시작.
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

  async function pinStatus(plugin) {
    if (!plugin?.requestPin) return 'missing';
    try {
      const { status } = await plugin.requestPin();
      return MESSAGES[status] ? status : 'failed';
    } catch {
      return 'failed';
    }
  }

  async function pinWidget(plugin) {
    return MESSAGES[await pinStatus(plugin)];
  }

  // 런처가 고정을 못 하거나(미지원·홈 화면 잠금), 요청 뒤에도 위젯이 안 생기면 직접 놓는 방법을 시트로 보여 준다.
  const HELP_CHECK_MS = 12000;
  const HELP_HTML = '<div class="codi-drawer-head"><strong id="codiWidgetHelpTitle">홈 화면에 코디 위젯 놓기</strong>'
    + '<button type="button" class="codi-round" data-close aria-label="위젯 안내 닫기">'
    + '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m6 6 12 12M18 6 6 18"/></svg></button></div>'
    + '<p class="codi-sheet-note" data-note></p>'
    + '<ol><li>홈 화면 빈 곳을 길게 누르기</li><li>「위젯」 누르기</li><li>「코디」를 찾아 길게 눌러 홈 화면에 놓기</li></ol>'
    + '<div class="codi-sheet-actions"><button type="button" class="codi-sheet-primary" data-close>알겠어요</button></div>';

  function showHelp(doc, note) {
    let sheet = doc.getElementById('codiWidgetHelp');
    if (!sheet) {
      sheet = doc.createElement('dialog');
      sheet.id = 'codiWidgetHelp';
      sheet.className = 'codi-sheet';
      sheet.setAttribute?.('aria-labelledby', 'codiWidgetHelpTitle');
      sheet.innerHTML = HELP_HTML;
      sheet.addEventListener('click', event => { if (event.target === sheet || event.target.closest?.('[data-close]')) sheet.close(); });
      doc.body.append(sheet);
    }
    const line = sheet.querySelector('[data-note]');
    if (line) line.textContent = note;
    if (!sheet.open) sheet.showModal();
    return sheet;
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
    const helpNote = '이 휴대폰은 자동으로 놓지 못했어요. 직접 놓을 수 있어요.';
    const pin = async () => {
      // 버튼은 메뉴 서랍(모달) 안에 있다. 서랍을 닫아야 결과 문구·시스템 창이 가려지지 않는다.
      doc.getElementById('codiDrawer')?.close?.();
      const status = await pinStatus(plugin);
      say(MESSAGES[status]);
      if (['unsupported', 'failed', 'missing'].includes(status)) { showHelp(doc, MESSAGES[status]); return; }
      if (status === 'requested') win.setTimeout?.(async () => {
        const result = await Promise.resolve(plugin.isSupported?.()).catch(() => null);
        if (!result?.placed && doc.visibilityState !== 'hidden') showHelp(doc, '추가 창이 안 보였나요? ' + helpNote);
      }, HELP_CHECK_MS);
    };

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
        const nav = doc.getElementById('codiMenuConnect') || doc.querySelector('.codi-bar nav');
        if (!nav || doc.getElementById('codiWidgetPin')) return;
        const button = doc.createElement('button');
        button.type = 'button';
        button.id = 'codiWidgetPin';
        button.className = 'codi-widget-pin';
        if (button.dataset) button.dataset.icon = 'widget';
        button.textContent = result?.placed ? '위젯 새로 고침' : '홈 화면 위젯';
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

  const api = { isWidgetCommand, wantsVoice, pinWidget, pinStatus, showHelp, startVoiceWhenReady, bindCodiWidget, MESSAGES };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document !== 'undefined' && typeof window !== 'undefined') bindCodiWidget(window, document);
})();
