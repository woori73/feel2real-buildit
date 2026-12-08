// 코디 앱 위쪽 둥근 버튼 두 개: 왼쪽 메뉴 서랍, 오른쪽 카카오톡 친구 초대.
(() => {
  const $ = id => document.getElementById(id);
  const drawer = $('codiDrawer'), openButton = $('codiMenuButton'), inviteButton = $('codiInvite');
  if (!drawer || !openButton) return;

  function setOpen(open) {
    if (open && !drawer.open) drawer.showModal();
    if (!open && drawer.open) drawer.close();
    openButton.setAttribute('aria-expanded', String(open));
  }
  openButton.addEventListener('click', () => setOpen(true));
  $('codiMenuClose')?.addEventListener('click', () => setOpen(false));
  drawer.addEventListener('close', () => { openButton.setAttribute('aria-expanded', 'false'); openButton.focus(); });
  // 서랍 바깥(어두운 배경)을 누르면 닫는다.
  drawer.addEventListener('click', event => { if (event.target === drawer) setOpen(false); });
  drawer.addEventListener('click', event => { if (event.target.closest('a')) setOpen(false); });

  const inviteText = '학원 일을 말로 맡기는 AI 비서 「코디」를 같이 써 봐요. 출결·채점·수강료·학부모 안내를 대신 정리해 줘요.';
  const inviteLink = () => location.origin + '/?from=codi-invite';
  function say(text) { const box = $('codiInviteStatus'); if (box) box.textContent = text; }

  // 카카오톡 공유 창은 원장님의 카카오톡 친구·대화방 전체를 보여 주고, 원장님이 고른 사람에게 보낸다.
  async function invite() {
    const key = document.body.dataset.kakaoKey, link = inviteLink();
    try {
      if (!key || !window.Kakao) throw new Error('kakao unavailable');
      if (!window.Kakao.isInitialized()) window.Kakao.init(key);
      window.Kakao.Share.sendDefault({ objectType: 'text', text: inviteText,
        link: { mobileWebUrl: link, webUrl: link }, buttonTitle: '코디 보러 가기' });
      say('카카오톡에서 초대할 친구를 고르세요. 여러 명을 함께 고를 수 있어요.');
      return;
    } catch (_) { /* 카카오톡을 못 열면 휴대폰 공유나 링크 복사로 넘어간다 */ }
    if (navigator.share) {
      try { await navigator.share({ title: '코디 초대', text: inviteText, url: link }); say('공유 창에서 카카오톡을 고르세요.'); return; }
      catch (error) { if (error?.name === 'AbortError') return; }
    }
    try { await navigator.clipboard.writeText(inviteText + '\n' + link); say('초대 글과 링크를 복사했어요. 카카오톡에 붙여 넣으세요.'); }
    catch (_) { say('초대 링크: ' + link); }
  }
  inviteButton?.addEventListener('click', () => void invite());
})();
