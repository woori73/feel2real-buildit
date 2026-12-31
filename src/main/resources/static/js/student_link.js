/*
 * 학생 앱 링크 보내기(원장·강사 화면 공용). 학생은 받은 링크를 한 번 누르면 바로 들어간다. 코드 입력은 없다(원장 지시 2026-12-24).
 * 「앱 링크 보내기」를 누를 때 링크를 받아 두고, 다음 누름에서 바로 카톡·복사를 연다(기다렸다 열면 휴대폰이 막는다).
 */
(function () {
  'use strict';
  const SL = {};

  /** 카톡에 들어가는 글. */
  SL.message = name => '[F2R 학원] ' + (name ? name + ' 학생, ' : '') + '학원 코디 앱이에요.\n아래 버튼을 누르면 바로 들어가요. 맨 위 「설치」를 누르면 바탕화면에 코디 아이콘이 생겨요.\n이 링크는 본인 전용이라 다른 친구에게는 보내지 마세요.';

  /** 휴대폰의 보내기 창(카톡·문자)으로 넘기는 글. */
  SL.shareText = (name, url) => SL.message(name).replace('아래 버튼을', '아래 링크를') + '\n' + url;

  SL.html = (qrSvg, share) => '<div class="sl-btns">' + (share ? '<button type="button" class="sl-kakao" data-sl="share">카톡·문자로 보내기</button>'
    : share === false ? '' : '<button type="button" class="sl-kakao" data-sl="kakao">카톡으로 보내기</button>')
    + '<button type="button" class="sl-copy" data-sl="copy">링크 복사</button></div>'
    + '<p class="sl-state" role="status" aria-live="polite"></p>'
    + '<details class="sl-qr"><summary>옆에 있는 학생이면 QR로 열기</summary>' + qrSvg + '<p>학생 휴대폰 카메라로 비추면 바로 열려요.</p></details>'; // SVG는 서버가 만든다

  /** 카톡 공유 창을 연다. 못 열면 false. */
  SL.kakao = function (kakao, key, name, url) {
    try {
      if (!key || !kakao) return false;
      if (!kakao.isInitialized()) kakao.init(key);
      kakao.Share.sendDefault({ objectType: 'text', text: SL.message(name), link: { mobileWebUrl: url, webUrl: url }, buttonTitle: '학원 앱 열기' });
      return true;
    } catch (e) { return false; }
  };

  /** share: true = 휴대폰의 보내기 창(홈 화면에 설치한 앱에서는 카톡 공유 창이 안 열릴 수 있다), false = 보내기 창이 없는 컴퓨터(복사·QR만), 없으면 카톡 공유 창. */
  SL.open = async function (box, businessId, studentId, name, share) {
    box.textContent = '링크를 준비하고 있어요…';
    const res = await fetch('/api/tutor/easy/students/' + studentId + '/app-link?businessId=' + encodeURIComponent(businessId),
      { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}', cache: 'no-store' }).catch(() => null);
    if (!res || !res.ok) { box.textContent = '링크를 만들지 못했어요. 다시 눌러 주세요.'; return; }
    const link = await res.json();
    box.innerHTML = SL.html(link.qrSvg, share);
    const state = box.querySelector('.sl-state');
    if (share) box.querySelector('[data-sl="share"]').addEventListener('click', () => navigator.share({ text: SL.shareText(name, link.url) })
      .then(() => { state.textContent = '보내기를 마쳤으면 끝이에요. 학생이 링크를 누르면 바로 들어와요.'; })
      .catch(e => { if (e.name !== 'AbortError') state.textContent = '보내기 창을 열지 못했어요. 「링크 복사」를 눌러 붙여 넣어 주세요.'; }));
    else if (share !== false) box.querySelector('[data-sl="kakao"]').addEventListener('click', () => {
      state.textContent = SL.kakao(window.Kakao, link.kakaoKey, name, link.url)
        ? '카톡에서 받을 사람을 고르면 끝이에요.' : '카톡을 열지 못했어요. 「링크 복사」를 눌러 붙여 넣어 주세요.';
    });
    box.querySelector('[data-sl="copy"]').addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(link.url);
        state.textContent = '복사했어요. 카톡이나 문자에 붙여 넣으면 끝이에요.';
      } catch (e) {
        state.innerHTML = '<input readonly aria-label="학생 앱 링크">';
        const field = state.firstChild;
        field.value = link.url;
        field.select();
      }
    });
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = SL;
  else window.StudentLink = SL;
})();
