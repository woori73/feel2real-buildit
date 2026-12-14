// 코디 앱 위쪽 왼쪽 둥근 버튼: 메뉴 서랍. 오른쪽 「초대」 버튼은 codi_invite.js(나만의 초대 링크 화면).
(() => {
  const $ = id => document.getElementById(id);
  const drawer = $('codiDrawer'), openButton = $('codiMenuButton');
  if (!drawer || !openButton) return;

  function setOpen(open) {
    if (open && !drawer.open) drawer.showModal();
    if (!open && drawer.open) drawer.close();
    openButton.setAttribute('aria-expanded', String(open));
  }
  openButton.addEventListener('click', () => setOpen(true));
  openButton.disabled = false;
  $('codiMenuClose')?.addEventListener('click', () => setOpen(false));
  drawer.addEventListener('close', () => { openButton.setAttribute('aria-expanded', 'false'); openButton.focus(); });
  // 서랍 바깥(어두운 배경)을 누르면 닫는다.
  drawer.addEventListener('click', event => { if (event.target === drawer) setOpen(false); });
  drawer.addEventListener('click', event => { if (event.target.closest('a')) setOpen(false); });

})();
