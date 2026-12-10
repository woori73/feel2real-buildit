// 「휴대폰 점검」 입구. 코디 안드로이드 앱(CodiDeviceCheck 플러그인)에서만 보인다.
// 대화창에 「내 휴대폰 점검해 줘」처럼 짧게 말하면 대화로 보내지 않고 점검 화면을 바로 연다(웹에서는 평소처럼 코디가 답한다).
(() => {
  const PAGE = '/codi/phone-checkup';
  const ASK = /^(?:내\s*)?(?:휴대\s*폰|핸드\s*폰|스마트\s*폰|폰)\s*(?:좀\s*)?(?:점검|진단|검사|분석)/;
  /** 짧은 「(내) 휴대폰 점검해 줘」류 요청인가. 긴 문장은 코디 대화로 보낸다. */
  function requested(message) {
    const text = String(message || '').trim();
    return text.length <= 30 && ASK.test(text);
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { requested };
  if (typeof window === 'undefined') return;
  const ready = window.Capacitor?.isNativePlatform?.() && window.Capacitor?.isPluginAvailable?.('CodiDeviceCheck');
  if (!ready) return;
  window.codiPhoneCheckupRequested = requested;
  for (const id of ['codiPhoneCheckupEntry', 'codiMenuCheckup']) {
    const link = document.getElementById(id);
    if (link) link.hidden = false;
  }
  const form = document.getElementById('codiWorkForm'), input = document.getElementById('codiWorkCommand');
  // 같은 폼의 보내기 처리보다 먼저(capture) 본다.
  form?.addEventListener('submit', event => {
    if (!input || !window.codiPhoneCheckupRequested(input.value)) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    input.value = '';
    input.dispatchEvent(new Event('input'));
    location.href = PAGE + '?start=1';
  }, true);
})();
