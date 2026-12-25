// 코디 「휴대폰 알아보기」(원장 2026-12-18): 동의 카드 → 「알아보기」를 눌렀을 때만 휴대폰이 기종·OS·설치 앱 이름을 읽어
// 코디 서버의 내 금고(본인만)에 둔다. 삼성이고 코디 손이 켜져 있으면 서버가 설정 → Galaxy AI 목록만 읽게 한다(설정 변경 없음).
// 처음 설치 뒤 한 번, 코디 앱 판이 바뀌면 다시 권한다. 「나중에」를 누르면 그 판에서는 다시 묻지 않는다. 몰래 모으지 않는다.
(function (root) {
  'use strict';
  const API = '/api/codi/phone-survey';
  const LATER_KEY = 'codi.phoneSurvey.later';
  const TITLE = '코디가 이 휴대폰을 알아볼까요?';
  const CONSENT = '기종·OS 버전·설치된 앱 이름·삼성 Galaxy AI 기능 목록을 읽어 내 코디 금고에만 두고, 휴대폰 일을 할 때 써요. 다른 비서에게는 보내지 않아요.';
  const GALAXY_NOTE = '삼성 휴대폰이고 코디 손이 켜져 있으면 설정의 Galaxy AI 화면을 잠깐 열어 기능 이름만 읽어요. 설정은 바꾸지 않아요.';

  /**
   * 권할 때: 알아본 적 없으면 'first', 알아본 뒤 코디 앱 판이 바뀌었으면 'update', 아니면 null.
   * 「나중에」 표시가 지금 상황·판과 같으면 null(다음 판에서 다시 권한다).
   */
  function shouldOffer(view, appVersion, later) {
    const key = laterKey(view && view.exists ? 'update' : 'first', appVersion);
    if (later && later === key) return null;
    if (!view || !view.exists) return 'first';
    if (appVersion && view.appVersion && appVersion !== view.appVersion) return 'update';
    return null;
  }

  /** 「나중에」를 누른 때 남기는 표시(같은 상황·같은 앱 판에서 다시 묻지 않게). */
  function laterKey(kind, appVersion) {
    return (kind === 'update' ? 'update:' : 'first:') + (appVersion || '');
  }

  /** 휴대폰이 읽은 값 → 서버에 보내는 몸체(정한 칸만). Galaxy AI 읽기는 삼성일 때만 부탁한다. */
  function uploadBody(collected) {
    const c = collected || {};
    const apps = Array.isArray(c.apps) ? c.apps.filter(a => a && a.pkg).map(a => ({ label: String(a.label || ''), pkg: String(a.pkg) })) : [];
    const builtIns = {};
    for (const [key, value] of Object.entries(c.builtIns || {})) if (value === true) builtIns[key] = true;
    return {
      manufacturer: c.manufacturer || null, brand: c.brand || null, model: c.model || null,
      androidVersion: c.androidVersion || null, sdk: Number.isInteger(c.sdk) ? c.sdk : null, oneUi: c.oneUi || null,
      appVersion: c.appVersion || null, apps, builtIns, scanGalaxyAi: c.samsung === true
    };
  }

  /** 저장 뒤 한 줄 안내(Galaxy AI 읽기 결과 포함). */
  function savedMessage(view) {
    const base = '알아봤어요. 이제 휴대폰 일을 이 기기에 맞춰 할게요.';
    switch (view && view.galaxyScan) {
      case 'STARTED': return base + ' Galaxy AI 기능 목록은 코디 손이 설정 화면에서 읽는 중이에요.';
      case 'NOT_CONNECTED': return base + ' Galaxy AI 기능 목록은 코디 손을 켜면 「다시 알아보기」로 읽을 수 있어요.';
      case 'BUSY': return base + ' 코디 손이 다른 일을 하는 중이라 Galaxy AI 목록은 다음에 읽을게요.';
      case 'FAILED': return base + ' Galaxy AI 목록은 읽지 못했어요. 잠시 뒤 「다시 알아보기」를 눌러 주세요.';
      default: return base;
    }
  }

  /** 설정 줄 오른쪽 값. */
  function statusValue(view) {
    if (!view || !view.exists || !view.collectedAt) return '아직 안 함';
    const day = new Date(view.collectedAt);
    return Number.isNaN(day.getTime()) ? '알아봄' : '알아봄 ' + (day.getMonth() + 1) + '/' + day.getDate();
  }

  /** 알아본 내용을 사람이 읽는 줄로. */
  function describe(view) {
    if (!view || !view.exists) return [];
    const lines = ['기종: ' + (view.device || '알 수 없음'), '설치 앱 ' + (view.appCount || 0) + '개'];
    if (view.assistants && view.assistants.length) lines.push('AI 비서·자주 쓰는 앱: ' + view.assistants.join(', '));
    if (view.galaxyAi && view.galaxyAi.length)
      lines.push('Galaxy AI: ' + view.galaxyAi.map(f => f.name + (f.on === true ? ' 켜짐' : f.on === false ? ' 꺼짐' : '')).join(', '));
    return lines;
  }

  /** 채무조정 회원 대화에는 휴대폰 일이 없으므로 권하지 않는다(원장 실사용 2026-12-25: 첫 질문의 답을 이 창이 가렸다). */
  function memberChat(doc) { return doc.getElementById('codiChat')?.dataset?.member === 'true'; }

  function storage(win) {
    return {
      get() { try { return win.localStorage.getItem(LATER_KEY); } catch (_) { return null; } },
      set(value) { try { win.localStorage.setItem(LATER_KEY, value); } catch (_) { /* 기억 못 해도 화면은 그대로 */ } }
    };
  }

  function bind(win, doc) {
    const plugin = win.Capacitor?.Plugins?.CodiPhoneSurvey;
    if (!plugin?.collect || memberChat(doc) || doc.getElementById('codiPhoneSurvey')) return;
    const later = storage(win);
    let view = null, info = {}, offer = null;
    const dialog = doc.createElement('dialog');
    dialog.id = 'codiPhoneSurvey';
    dialog.setAttribute('aria-labelledby', 'codiPhoneSurveyTitle');
    dialog.innerHTML = '<h2 id="codiPhoneSurveyTitle"></h2><p id="codiPhoneSurveyText"></p><ul id="codiPhoneSurveyLines"></ul>'
      + '<p id="codiPhoneSurveyStatus" role="status"></p>'
      + '<button type="button" id="codiPhoneSurveyGo"></button> <button type="button" id="codiPhoneSurveyLater">나중에</button>'
      + ' <button type="button" id="codiPhoneSurveyDelete">알아본 내용 지우기</button>';
    doc.body.append(dialog);
    const q = id => dialog.querySelector('#' + id);
    const row = doc.createElement('button'), rowValue = doc.createElement('span');
    row.type = 'button'; row.id = 'codiPhoneSurveyOpen'; row.className = 'codi-row';
    const rowName = doc.createElement('span');
    rowName.className = 'codi-row-label'; rowName.textContent = '휴대폰 알아보기';
    rowValue.className = 'codi-row-value';
    row.append(rowName, rowValue);
    doc.getElementById('codiSettingsMain')?.append(row);

    function render(message) {
      const known = Boolean(view && view.exists);
      q('codiPhoneSurveyTitle').textContent = known && !offer ? '휴대폰 알아보기' : TITLE;
      q('codiPhoneSurveyText').textContent = (offer === 'update' ? '코디가 새 판으로 바뀌었어요. ' : '') + CONSENT
        + (info.samsung ? ' ' + GALAXY_NOTE : '');
      const list = q('codiPhoneSurveyLines');
      list.replaceChildren(...describe(view).map(line => { const li = doc.createElement('li'); li.textContent = line; return li; }));
      q('codiPhoneSurveyGo').textContent = known ? '다시 알아보기' : '알아보기';
      q('codiPhoneSurveyLater').textContent = offer ? '나중에' : '닫기';
      q('codiPhoneSurveyDelete').hidden = !known;
      q('codiPhoneSurveyStatus').textContent = message || '';
      rowValue.textContent = statusValue(view);
    }

    async function load() {
      try {
        const response = await win.fetch(API, { credentials: 'same-origin', cache: 'no-store' });
        if (!response.ok) { row.hidden = true; return false; }
        view = await response.json();
        return true;
      } catch (_) { return false; }
    }

    async function survey() {
      q('codiPhoneSurveyGo').disabled = true;
      q('codiPhoneSurveyStatus').textContent = '휴대폰을 알아보는 중이에요…';
      try {
        const collected = await plugin.collect();
        const response = await win.fetch(API, {
          method: 'PUT', credentials: 'same-origin', cache: 'no-store',
          headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(uploadBody(collected))
        });
        if (!response.ok) throw new Error('save');
        view = await response.json();
        offer = null;
        render(savedMessage(view));
      } catch (_) {
        render('알아보지 못했어요. 잠시 뒤 다시 해 주세요.');
      } finally { q('codiPhoneSurveyGo').disabled = false; }
    }

    q('codiPhoneSurveyGo').addEventListener('click', survey);
    q('codiPhoneSurveyLater').addEventListener('click', () => {
      if (offer) later.set(laterKey(offer, info.appVersion));
      offer = null;
      dialog.close?.();
    });
    q('codiPhoneSurveyDelete').addEventListener('click', async () => {
      try {
        const response = await win.fetch(API, { method: 'DELETE', credentials: 'same-origin' });
        if (!response.ok) throw new Error('delete');
        view = { exists: false };
        render('알아본 내용을 지웠어요. 코디는 이제 이 휴대폰 정보를 쓰지 않아요.');
      } catch (_) { render('지우지 못했어요. 잠시 뒤 다시 해 주세요.'); }
    });
    row.addEventListener('click', () => { offer = null; render(); dialog.showModal?.(); });

    Promise.resolve(plugin.info ? plugin.info() : {}).catch(() => ({})).then(async got => {
      info = got || {};
      if (!(await load())) return;
      offer = shouldOffer(view, info.appVersion, later.get());
      render();
      if (offer) dialog.showModal?.();
    });
  }

  const api = { shouldOffer, laterKey, uploadBody, savedMessage, statusValue, describe, memberChat, CONSENT, TITLE };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.document) {
    root.codiPhoneSurvey = api;
    root.addEventListener('DOMContentLoaded', () => bind(root, root.document));
  }
})(typeof window !== 'undefined' ? window : null);
