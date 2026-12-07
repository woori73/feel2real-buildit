'use strict';
const element = id => document.getElementById(id);
window.dispatchEvent(new CustomEvent('codi-session', { detail: { principal: 'local-voice-test' } }));
element('clearDraft').onclick = () => {
  const input = element('codiWorkCommand');
  input.dispatchEvent(new Event('beforeinput'));
  input.value = '';
};
element('copyReport').onclick = async () => {
  const report = element('voiceReport').textContent;
  if (!report) { element('copyStatus').textContent = '먼저 반응 시간 측정을 켜고 말해 주세요.'; return; }
  try {
    await navigator.clipboard.writeText(report);
    element('copyStatus').textContent = '측정 결과를 복사했습니다.';
  } catch {
    const range = document.createRange();
    range.selectNodeContents(element('voiceReport'));
    const selection = window.getSelection();
    selection.removeAllRanges(); selection.addRange(range);
    element('copyStatus').textContent = '선택한 측정 결과를 길게 눌러 복사해 주세요.';
  }
};
