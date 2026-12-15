/* F2R 영어 교습소(eduholic) 첫 화면 버튼 줄에 세 번째 버튼 「예비고1 디지털 영어 모의고사」를 붙인다(2026-12-15 원장 요청).
 *
 * - 누르면 F2R 문제 풀기의 수능 탭(https://feel2real.co.kr/learn?tab=csat)이 열린다. 수능 탭 첫 묶음이
 *   「디지털 영어 모의고사」 1~7부 목록이다.
 * - hostname gate(eduholic.feel2real.co.kr)로 다른 학원 공개 페이지에는 나오지 않는다.
 * - 링크 목록(builderDraft.linkListJson)의 첫 화면 버튼이 있으면 같은 이름이 두 개가 되지 않게 그 버튼을 이 링크로 바꾼다.
 * - 다른 두 버튼과 다른 색(주황)이다. 휴대폰 폭(520px 이하)에서는 두 버튼 아래 한 줄을 다 차지하고 글자가 줄바꿈되어도 잘리지 않는다.
 */
(function (root) {
  'use strict';

  var EDUHOLIC_HOST = 'eduholic.feel2real.co.kr';
  var LABEL = '예비고1 디지털 영어 모의고사';
  var HREF = 'https://feel2real.co.kr/learn?tab=csat';
  var BTN_CLASS = 'eduholic-prehigh-hero-btn';
  var STYLE_ID = 'eduholicPrehighHeroStyle';

  var api = {
    LABEL: LABEL,
    HREF: HREF,
    BTN_CLASS: BTN_CLASS,
    /** 에듀홀릭 주소에서만 붙인다. */
    allowed: function (hostname) { return hostname === EDUHOLIC_HOST; },
    /** 버튼 줄에 붙일 링크(이미 있으면 아무것도 하지 않음). 반환: 새로 붙였거나 바꿨으면 true. */
    apply: function (doc) {
      var actions = doc.querySelector('#sec-hero .hero-actions');
      if (!actions || actions.querySelector('.' + BTN_CLASS)) return false;
      var link = doc.createElement('a');
      link.className = 'btn ' + BTN_CLASS;
      link.href = HREF;
      link.textContent = LABEL;
      var old = actions.querySelector('[data-linklist-jump]');
      if (old) old.parentNode.removeChild(old);
      actions.appendChild(link);
      return true;
    },
    css: function () {
      var b = '#sec-hero .hero-actions .' + BTN_CLASS;
      return [
        b + '{background:#C2410C;border-color:#C2410C;color:#FFFFFF;text-decoration:none;}',
        b + ':hover{background:#9A3412;border-color:#9A3412;color:#FFFFFF;}',
        b + ':focus-visible{outline:3px solid #FDBA74;outline-offset:3px;}',
        '@media (max-width:520px){' + b + '{flex:1 1 100%;width:100%;white-space:normal;text-align:center;justify-content:center;line-height:1.35;height:auto;}}'
      ].join('');
    }
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document === 'undefined' || !root.location || !api.allowed(root.location.hostname)) return;

  function start() {
    if (!document.getElementById(STYLE_ID)) {
      var style = document.createElement('style');
      style.id = STYLE_ID;
      style.textContent = api.css();
      document.head.appendChild(style);
    }
    api.apply(document);
    var pv = document.getElementById('publicView');
    // 공개 섹션은 화면에서 다시 그려질 수 있어(빌더 재적용) 바뀔 때마다 다시 붙인다.
    if (pv && root.MutationObserver) new MutationObserver(function () { api.apply(document); }).observe(pv, { childList: true, subtree: true });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})(typeof window !== 'undefined' ? window : this);
