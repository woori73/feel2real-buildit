// 휴대폰 기본 기능(알람·타이머·일정·지도·전화·문자·메일). phone_action 카드의 [휴대폰에서 직접 실행]을 누를 때만
// 코디 앱(CodiIntents 플러그인)이 Android 공식 방법으로 기본 앱을 연다. 시연·스토어 앱 공통이며 화면 조작은 없다.
// 전화·문자·메일의 받는 사람은 휴대폰 연락처 화면에서 원장이 고르고, 번호·주소는 이 페이지로 돌아오지 않는다.
(() => {
  const intents = window.Capacitor?.Plugins?.CodiIntents;
  if (!intents || !window.Capacitor.isNativePlatform?.() || !window.Capacitor.isPluginAvailable?.('CodiIntents')) return;
  window.codiIntentsReady = true;
  const status = () => document.getElementById('codiWorkStatus');
  window.codiIntentAction = async (phone) => {
    if (!phone?.app) return false;
    try {
      const result = await intents.open({
        app: phone.app, action: phone.action, target: phone.target || '', message: phone.message || '',
        when: phone.when || '', minutes: phone.minutes || '', subject: phone.subject || ''
      });
      if (result?.opened === false && status()) status().textContent = result.message || '';
      return result?.opened !== false;
    } catch (error) {
      if (status()) status().textContent = error.message;
      return false;
    }
  };
})();
