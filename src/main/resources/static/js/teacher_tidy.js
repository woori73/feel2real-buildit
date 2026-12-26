// 원장 앱 「휴대폰 정리」: 코디 앱과 같은 일을 코디 손에게 바로 시킨다. 지우기 전 확인은 휴대폰 화면의 코디 말풍선이 묻는다.
// 코디 손이 없거나 넣을 수 없는 휴대폰(아이폰)에서는 지울 곳을 차례로 보여 주고 사용자가 직접 누른다(원장 2026-12-26). PC에서는 보이지 않는다.
(function () {
  'use strict';
  const NOW = '/api/codi/phone/now';

  // 안 쓰는 파일을 먼저 지우고 휴지통을 마지막에 비운다. open은 그 앱을 여는 주소(아이폰만).
  const STEPS = {
    iphone: [
      { title: '안 쓰는 파일 지우기', how: '파일 앱 → 「둘러보기」 → 「다운로드」. 안 쓰는 파일을 길게 눌러 「삭제」', open: 'shareddocuments://', app: '파일 앱 열기' },
      { title: '파일 휴지통 비우기', how: '파일 앱 → 「둘러보기」 → 「최근 삭제된 항목」. 점 세 개 → 「선택」 → 「모두 삭제」', open: 'shareddocuments://', app: '파일 앱 열기' },
      { title: '사진 휴지통 비우기', how: '사진 앱 → 「모음」 → 맨 아래 「최근 삭제된 항목」 → 「앨범 보기」. 「선택」 → 점 세 개 → 「모두 삭제」', open: 'photos-redirect://', app: '사진 앱 열기' },
    ],
    android: [
      { title: '이미 설치한 설치 파일 지우기', how: '「내 파일」 앱 → 맨 아래 「저장공간 관리」 → 「설치 파일」의 「파일 정리」' },
      { title: '파일 휴지통 비우기', how: '「내 파일」 앱 → 맨 아래 「휴지통」 → 「비우기」' },
      { title: '사진 휴지통 비우기', how: '갤러리 앱 → 줄 세 개 메뉴 → 「휴지통」 → 「비우기」' },
    ],
  };
  const phoneOf = (nav) => /iPhone|iPod/.test(nav.userAgent) ? 'iphone' : /Android/.test(nav.userAgent) ? 'android' : null;

  /** 지울 곳 차례. 하나 할 때마다 표시하면 남은 수를 보인다. */
  function guide(doc, list, phone, say) {
    const make = (tag, text) => { const node = doc.createElement(tag); if (text) node.textContent = text; return node; };
    list.append(make('li', '비우면 되살릴 수 없으니 필요한 것이 없는지 먼저 보세요. 휴대폰이 권해도 코디·원장 앱은 지우지 마세요.'));
    const boxes = STEPS[phone].map((step, i) => {
      const item = make('li'), label = make('label'), box = make('input');
      box.type = 'checkbox';
      label.append(box, make('b', (i + 1) + '. ' + step.title));
      item.append(label, make('p', step.how));
      if (step.open) { const link = make('a', step.app); link.href = step.open; link.className = 'na-btn'; item.append(link); }
      list.append(item);
      return box;
    });
    boxes.forEach((box) => box.addEventListener('change', () => {
      const left = boxes.filter((b) => !b.checked).length;
      say(left ? left + '가지 남았어요.' : '정리가 끝났어요.');
    }));
  }

  function wire(doc, hands, http, later, nav) {
    const button = doc.getElementById('taTidy'), line = doc.getElementById('taTidyLine');
    if (!button) return Promise.resolve();
    const goal = hands.STARTERS.find((card) => card.id === 'tidy').goal;
    const say = (text) => { line.textContent = text; };

    async function watch() {
      const now = await http(NOW);
      const view = hands.nowView(now);
      const running = view.mode !== 'done' && view.mode !== 'idle';
      button.disabled = running;
      if (running) say(view.mode === 'run' ? '정리하고 있어요.' : view.line);
      else if (now) { say(view.mode === 'done' ? now.result : '정리가 끝났어요.'); return; }
      later(watch, 3000);
    }

    async function clean() {
      button.disabled = true;
      say('코디 손을 부르고 있어요.');
      const reply = await http(NOW + '/start', { method: 'POST', body: new URLSearchParams({ text: goal }) });
      if (reply && reply.started) { await watch(); return; }
      say((reply && reply.line) || '지금은 휴대폰을 움직일 수 없어요. 잠시 뒤 다시 눌러 주세요.');
      button.disabled = false;
    }

    return http('/api/codi/phone').then((status) => {
      const phone = phoneOf(nav), list = doc.getElementById('taTidySteps');
      // 같은 계정의 코디 손은 다른 휴대폰에 있으니, 아이폰에서는 늘 이 아이폰의 순서를 보인다.
      if (phone !== 'iphone' && hands.handState(status).tone !== 'off') { button.addEventListener('click', clean); button.hidden = false; return; }
      if (!phone) return;
      say('안 쓰는 파일과 휴지통, 지울 곳을 차례로 보여 드려요.');
      button.addEventListener('click', () => {
        if (!list.firstChild) guide(doc, list, phone, say);
        list.hidden = !list.hidden;
        button.setAttribute('aria-expanded', String(!list.hidden));
      });
      button.hidden = false;
    });
  }

  if (typeof module !== 'undefined' && module.exports) { module.exports = { wire }; return; }
  const http = (url, options) => fetch(url, Object.assign({ credentials: 'same-origin', cache: 'no-store' }, options))
    .then((r) => (r.ok ? r.json() : null)).catch(() => null);
  wire(document, window.CodiHands, http, setTimeout, navigator);
})();
