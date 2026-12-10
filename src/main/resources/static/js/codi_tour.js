// 처음 쓰는 사람에게 코디가 먼저 한 줄로 말을 건다: 「30초만 볼까요?」 → [보여 줘] 넘겨 보는 카드 / [괜찮아요].
// 카드는 이 기기에서 실제로 되는 기능만 보여 준다(휴대폰 앱 기능은 그 기능이 있을 때만).
// 예시를 누르면 입력창만 채우고 보내지는 않는다. 「괜찮아요」·「시작하기」는 계정별로 기억(이 기기 저장소).
// 다시 보기는 ☰ 메뉴 「사용법 다시 보기」.
(() => {
  const KEY = 'codiTour:v1:';
  // 앱에 그 기능이 실제로 있는지: 플러그인 이름(+메서드)으로 확인한다. 예전 앱은 메서드가 없을 수 있다.
  const hasPlugin = (cap, name, method) => {
    if (!cap?.isPluginAvailable?.(name)) return false;
    if (!method) return true;
    const header = cap.PluginHeaders?.find?.(p => p?.name === name);
    if (header) return !!header.methods?.some(m => m?.name === method);
    return typeof cap.Plugins?.[name]?.[method] === 'function';
  };
  const CARDS = [
    {id: 'apps', icon: '📱', title: '말하면 앱을 켜요', example: '카메라 켜 줘', when: env => env.openApp},
    {id: 'assistants', icon: '🤝', title: 'AI 비서들을 대신 부려요', example: '제미나이한테 이거 물어봐 줘', when: env => env.assistants},
    {id: 'morning', icon: '☀️', title: '아침마다 할 일을 먼저 알려요', example: '오늘 할 일 알려 줘', when: env => env.briefing},
    {id: 'checkup', icon: '🩺', title: '휴대폰을 점검해 드려요', example: '휴대폰 점검해 줘', when: env => env.checkup},
    {id: 'approve', icon: '✅', title: '중요한 일은 확인받고 해요', example: '내일 일정 정리해서 보여 줘', when: () => true},
    {id: 'talk', icon: '📞', title: '말로 하거나 사진을 보여 주세요', example: '이 사진 정리해 줘', when: () => true},
  ];
  const features = (cap, win) => ({
    openApp: hasPlugin(cap, 'CodiIntents', 'openApp'),
    assistants: hasPlugin(cap, 'CodiShare'),
    briefing: !!win?.codiFeatures?.briefing,
    checkup: hasPlugin(cap, 'CodiDeviceCheck'),
  });
  const guideCards = env => CARDS.filter(card => card.when(env || {}));
  const storeKey = principal => principal ? KEY + principal : null;
  // 저장소가 막혀도(사생활 모드 등) 화면은 그대로 쓴다: 못 읽으면 「아직 안 봄」, 못 쓰면 이번 화면에서만 기억.
  const seen = (storage, principal) => { try { return storage?.getItem(storeKey(principal)) === 'done'; } catch (_) { return false; } };
  const remember = (storage, principal) => { try { storage?.setItem(storeKey(principal), 'done'); } catch (_) { /* 이번 화면만 */ } };
  // 아침 알림(?briefing=1)으로 들어온 날은 그 카드가 먼저다: 사용법 제안은 다음에.
  const shouldOffer = ({principal, storage, search}) => !!principal && !/[?&]briefing=1\b/.test(search || '') && !seen(storage, principal);

  if (typeof module !== 'undefined' && module.exports) module.exports = {hasPlugin, features, guideCards, shouldOffer, seen, remember, CARDS};
  if (typeof document === 'undefined') return;

  const $ = id => document.getElementById(id);
  let principal = null, offer = null;
  const storage = (() => { try { return window.localStorage; } catch (_) { return null; } })();

  function prefill(text) {
    const input = $('codiWorkCommand');
    if (!input) return;
    input.value = text;
    input.dispatchEvent(new Event('input', {bubbles: true}));
    input.focus();
  }

  function sheet() {
    let dialog = $('codiTour');
    if (dialog) return dialog;
    dialog = document.createElement('dialog');
    dialog.id = 'codiTour';
    dialog.className = 'codi-sheet codi-tour';
    dialog.setAttribute('aria-labelledby', 'codiTourTitle');
    dialog.innerHTML = '<div class="codi-drawer-head"><strong id="codiTourTitle">코디 사용법</strong>'
      + '<button type="button" class="codi-round" data-tour-close aria-label="사용법 닫기">'
      + '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m6 6 12 12M18 6 6 18"/></svg></button></div>'
      + '<ol class="codi-tour-track" aria-label="사용법 카드"></ol>'
      + '<div class="codi-tour-foot"><span class="codi-tour-dots" aria-hidden="true"></span>'
      + '<button type="button" class="codi-sheet-primary" data-tour-next>다음</button></div>';
    document.body.append(dialog);
    const track = dialog.querySelector('.codi-tour-track'), next = dialog.querySelector('[data-tour-next]');
    const index = () => Math.round(track.scrollLeft / Math.max(1, track.clientWidth));
    const sync = () => {
      const i = index(), last = i >= track.children.length - 1;
      next.textContent = last ? '시작하기' : '다음';
      dialog.querySelectorAll('.codi-tour-dots i').forEach((dot, n) => dot.classList.toggle('on', n === i));
    };
    track.addEventListener('scroll', sync, {passive: true});
    next.addEventListener('click', () => {
      const i = index();
      if (i >= track.children.length - 1) { finish(); return; }
      track.children[i + 1].scrollIntoView({behavior: 'smooth', inline: 'start', block: 'nearest'});
    });
    dialog.querySelector('[data-tour-close]').addEventListener('click', finish);
    dialog.addEventListener('cancel', () => remember(storage, principal));
    dialog.sync = sync;
    return dialog;
  }

  function finish() {
    remember(storage, principal);
    $('codiTour')?.close();
    offer?.remove(); offer = null;
  }

  function show() {
    offer?.remove(); offer = null;
    $('codiDrawer')?.open && $('codiDrawer').close();
    const dialog = sheet(), track = dialog.querySelector('.codi-tour-track');
    const cards = guideCards(features(window.Capacitor, window));
    track.replaceChildren(...cards.map((card, n) => {
      const li = document.createElement('li');
      li.className = 'codi-tour-card';
      li.dataset.card = card.id;
      const icon = document.createElement('span'); icon.className = 'codi-tour-icon'; icon.setAttribute('aria-hidden', 'true'); icon.textContent = card.icon;
      const title = document.createElement('h3'); title.textContent = card.title;
      const example = document.createElement('button');
      example.type = 'button'; example.className = 'codi-pill codi-tour-example';
      example.textContent = '「' + card.example + '」';
      example.setAttribute('aria-label', '입력창에 넣기: ' + card.example);
      example.addEventListener('click', () => { finish(); prefill(card.example); });
      li.setAttribute('aria-label', (n + 1) + ' / ' + cards.length);
      li.append(icon, title, example);
      return li;
    }));
    dialog.querySelector('.codi-tour-dots').replaceChildren(...cards.map(() => document.createElement('i')));
    if (!dialog.open) dialog.showModal();
    track.scrollLeft = 0;
    dialog.sync();
  }

  function offerGuide() {
    if (offer || !shouldOffer({principal, storage, search: location.search})) return;
    const area = $('codiWorkArea'), log = $('codiWorkLog');
    if (!area || !log) return;
    offer = document.createElement('article');
    offer.className = 'codi-tour-offer';
    offer.setAttribute('aria-label', '코디 사용법 안내');
    const line = document.createElement('p');
    line.textContent = '저는 휴대폰과 AI 비서들을 대신 움직이는 비서실장이에요. 30초만 볼까요?';
    const actions = document.createElement('div');
    const yes = document.createElement('button'); yes.type = 'button'; yes.className = 'codi-sheet-primary'; yes.textContent = '보여 줘';
    const no = document.createElement('button'); no.type = 'button'; no.className = 'codi-pill'; no.textContent = '괜찮아요';
    yes.addEventListener('click', show);
    no.addEventListener('click', finish);
    actions.append(yes, no);
    offer.append(line, actions);
    area.insertBefore(offer, log);
  }

  $('codiTourOpen')?.addEventListener('click', show);
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (!next) return; // 화면 복귀 때 잠깐 null 이 온다: 제안을 지우지 않는다.
    if (principal && principal !== next) { offer?.remove(); offer = null; $('codiTour')?.close(); }
    principal = next;
    offerGuide();
  });
  window.codiTour = {show};
})();
