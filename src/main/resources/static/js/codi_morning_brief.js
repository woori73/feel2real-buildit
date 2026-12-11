// 코디 설정 시트의 「아침 알림」 줄 켜기·끄기·시각(안드로이드 CodiMorning 플러그인이 있을 때만 보인다).
// 기본은 꺼짐, 켤 때 기본 07:30. 켤 때 알림 권한을 묻고, 일정 권한은 선택이다(일정은 기기 안 알림에만 쓴다).
(function (root) {
  'use strict';
  const DEFAULT_TIME = '07:30';

  function validTime(value) {
    const match = /^([01]?\d|2[0-3]):([0-5]\d)$/.exec(String(value || '').trim());
    return match ? match[1].padStart(2, '0') + ':' + match[2] : DEFAULT_TIME;
  }

  /** 설정 줄 오른쪽에 회색으로 보이는 지금 상태: 「켜짐 07:30」 또는 「꺼짐」. */
  function statusValue(state) {
    return state && state.enabled ? '켜짐 ' + validTime(state.time) : '꺼짐';
  }

  function message(state, error) {
    if (error) return error.code === 'denied' || /권한/.test(String(error.message || ''))
      ? '알림 권한이 꺼져 있어요. 휴대폰 설정에서 코디 알림을 켜 주세요.'
      : '아침 알림을 바꾸지 못했어요. 잠시 뒤 다시 해 주세요.';
    if (!state || !state.enabled) return '아침 알림을 껐어요.';
    return '매일 ' + validTime(state.time) + '에 제가 먼저 오늘 할 일을 알려 드릴게요.'
      + (state.calendar ? '' : ' 휴대폰 일정도 함께 보려면 일정 권한을 허용해 주세요.');
  }

  function bind(win, doc) {
    const plugin = win.Capacitor?.Plugins?.CodiMorning;
    const nav = doc.getElementById('codiSettingsMain');
    if (!plugin?.status || !nav || doc.getElementById('codiMorningOpen')) return;
    const button = doc.createElement('button');
    button.type = 'button';
    button.id = 'codiMorningOpen';
    button.className = 'codi-row';
    const name = doc.createElement('span'), value = doc.createElement('span');
    name.className = 'codi-row-label'; name.textContent = '아침 알림';
    value.className = 'codi-row-value';
    button.append(name, value);
    const dialog = doc.createElement('dialog');
    dialog.id = 'codiMorning';
    dialog.setAttribute('aria-labelledby', 'codiMorningTitle');
    dialog.innerHTML = '<h2 id="codiMorningTitle">아침 알림</h2>'
      + '<p>정한 시각에 오늘 수업·먼저 챙길 일과 휴대폰 일정을 알림 하나로 알려 드려요. 문자·통화 기록·다른 앱 알림은 읽지 않아요.</p>'
      + '<label><input type="checkbox" id="codiMorningOn"> 켜기</label> '
      + '<label>시각 <input type="time" id="codiMorningTime" value="' + DEFAULT_TIME + '"></label>'
      + '<p id="codiMorningStatus" role="status"></p>'
      + '<button type="button" id="codiMorningSave">저장</button> <button type="button" id="codiMorningClose">닫기</button>';
    nav.append(button);
    doc.body.append(dialog);
    const on = dialog.querySelector('#codiMorningOn');
    const time = dialog.querySelector('#codiMorningTime');
    const status = dialog.querySelector('#codiMorningStatus');
    const show = state => {
      value.textContent = statusValue(state);
      on.checked = Boolean(state?.enabled);
      time.value = validTime(state?.time);
    };
    Promise.resolve(plugin.status()).then(show).catch(() => show(null));
    button.addEventListener('click', () => { status.textContent = ''; dialog.showModal?.(); });
    dialog.querySelector('#codiMorningClose').addEventListener('click', () => dialog.close());
    dialog.querySelector('#codiMorningSave').addEventListener('click', async () => {
      try {
        const state = on.checked ? await plugin.enable({ time: validTime(time.value) }) : await plugin.disable();
        show(state);
        status.textContent = message(state);
      } catch (error) {
        status.textContent = message(null, error);
        Promise.resolve(plugin.status()).then(show).catch(() => {});
      }
    });
  }

  const api = { validTime, statusValue, message, DEFAULT_TIME };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.document) {
    root.codiMorningBrief = api;
    root.addEventListener('DOMContentLoaded', () => bind(root, root.document));
  }
})(typeof window !== 'undefined' ? window : null);
