(function () {
  const params = new URLSearchParams(location.search);
  if (params.get('login') !== 'required') return;
  const target = window.safeInternalReturnUrl(params.get('returnUrl'));
  window.__f2rLoginReturnUrl = target;
  params.delete('login');
  params.delete('returnUrl');
  const remaining = params.toString();
  history.replaceState(null, '', location.pathname + (remaining ? '?' + remaining : '') + location.hash);
  window.addEventListener('f2r:login', () => location.assign(target), { once: true });
  document.addEventListener('DOMContentLoaded', () => window.openLoginModal(), { once: true });
})();
