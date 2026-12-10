// 코디 「초대」 화면: 나만의 초대 링크, 복사·카카오톡·휴대폰 공유, 내 링크로 가입한 수(숫자만), 주소록 찾기.
// 초대 메시지는 사용자가 버튼을 눌러 직접 보낸다. 코디는 자동으로 보내지 않는다.
(() => {
  const $ = id => document.getElementById(id);
  const sheet = $('codiInviteSheet'), openButton = $('codiInvite');
  if (!sheet || !openButton) return;
  const API = '/api/dashboard/codi-agent/invite';
  const inviteText = '학원 일을 말로 맡기는 AI 비서 「코디」를 같이 써 봐요. 출결·채점·수강료·학부모 안내를 대신 정리해 줘요.';
  let link = '';

  // 가입 수는 작은 숫자 칩, 복사·공유 결과는 그 아래 한 줄(codiInviteNote)에 따로 보인다.
  function joinedText(n) { return `가입 ${n}명`; }
  function note(text) { const line = $('codiInviteNote'); if (line) line.textContent = text; }

  async function load() {
    $('codiInviteJoined').textContent = '가입 …';
    try {
      const res = await fetch(API, { credentials: 'same-origin' });
      if (!res.ok) throw new Error(String(res.status));
      const v = await res.json();
      link = location.origin + v.path;
      $('codiInviteLink').value = link;
      $('codiInviteJoined').textContent = joinedText(Number(v.joined) || 0);
    } catch (_) {
      link = '';
      $('codiInviteLink').value = '';
      $('codiInviteJoined').textContent = '가입 -';
      note('초대 링크를 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.');
    }
  }

  function status(text) { note(text); setTimeout(() => note(''), 4000); }

  async function copy() {
    if (!link) return;
    try { await navigator.clipboard.writeText(link); status('링크를 복사했어요. 카카오톡·문자에 붙여 넣으세요.'); }
    catch (_) { $('codiInviteLink').select(); status('링크를 길게 눌러 복사해 주세요.'); }
  }

  // 카카오톡 공유 창은 사용자의 친구·대화방을 보여 주고, 사용자가 고른 사람에게만 보낸다.
  function kakao() {
    if (!link) return;
    const key = document.body.dataset.kakaoKey;
    try {
      if (!key || !window.Kakao) throw new Error('kakao unavailable');
      if (!window.Kakao.isInitialized()) window.Kakao.init(key);
      window.Kakao.Share.sendDefault({ objectType: 'text', text: inviteText,
        link: { mobileWebUrl: link, webUrl: link }, buttonTitle: '코디 보러 가기' });
      status('카카오톡에서 초대할 친구를 고르세요.');
    } catch (_) { void share(); }
  }

  async function share() {
    if (!link) return;
    if (navigator.share) {
      try { await navigator.share({ title: '코디 초대', text: inviteText, url: link }); return; }
      catch (error) { if (error?.name === 'AbortError') return; }
    }
    await copy();
  }

  openButton.addEventListener('click', () => { if (!sheet.open) sheet.showModal(); void load(); });
  // 개인 비서 메뉴의 「친구 초대」: 메뉴를 닫고 같은 초대 창을 연다.
  $('codiMenuInvite')?.addEventListener('click', () => { $('codiMenuInvite').closest('dialog')?.close(); openButton.click(); });
  $('codiInviteClose').addEventListener('click', () => sheet.close());
  sheet.addEventListener('click', event => { if (event.target === sheet) sheet.close(); });
  sheet.addEventListener('close', () => openButton.focus());
  $('codiInviteCopy').addEventListener('click', () => void copy());
  $('codiInviteKakao').addEventListener('click', kakao);
  $('codiInviteShare').addEventListener('click', () => void share());
})();
