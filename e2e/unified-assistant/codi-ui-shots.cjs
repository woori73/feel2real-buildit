// 코디 화면 통일 점검용 캡처(390px, 가명 자료만). CODI_UI_SHOTS=before|after 일 때만 docs/codi/ui-unify/<phase>/ 에 저장한다.
// codi-ui-unify.spec.js 가 같은 상태를 만들어 검사하고, 단계 이름이 있을 때 이 함수로 찍는다.
const path = require('node:path');
const fs = require('node:fs');

const phase = process.env.CODI_UI_SHOTS || '';
const dir = phase ? path.resolve(__dirname, '../../docs/codi/ui-unify', phase) : '';

async function shot(page, name, options = {}) {
  if (!dir) return;
  fs.mkdirSync(dir, { recursive: true });
  await page.waitForTimeout(250); // 서랍·시트 등장 움직임이 끝난 뒤 찍는다.
  await page.screenshot({ path: path.join(dir, name + '.png'), ...options });
}

// 휴대폰 앱 안(안드로이드) 흉내: 공유·비서 맡기기 단추가 그려지게 한다. 실제 발송은 없다.
async function android(page) {
  await page.addInitScript(() => {
    window.handoffs = [];
    window.Capacitor = { getPlatform: () => 'android', isPluginAvailable: name => name === 'CodiShare',
      Plugins: { CodiShare: {
        assistants: async () => ({ list: [1, 2, 3].map(slot => ({ slot, source: '비서 ' + slot, label: '가명 ' + slot, durableReceipt: true })) }),
        launchReceipt: async () => ({ opened: false }),
        handoff: async payload => { window.handoffs.push(payload); },
        open: async () => {},
        peek: async () => ({}),
        dismiss: async () => {},
        addListener: async () => {}
      } } };
  });
}

module.exports = { shot, android, phase };
