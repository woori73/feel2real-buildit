/*
 * F2R 웹앱 service worker (2026-11-19).
 * 학생 기록·장부 같은 개인 자료는 절대 저장하지 않는다 — 모든 요청은 그대로 네트워크로 보낸다.
 * 화면 이동(navigate)이 인터넷 끊김으로 실패했을 때, 또는 배포로 서버가 다시 켜지는 동안 앞단(nginx)이
 * 502·504를 돌려줄 때만 미리 넣어 둔 /offline.html(자동 다시 연결)을 보여 준다.
 * 코디 앱도 이 service worker를 쓰므로, 여기서 막지 않으면 앱 자체의 연결 안내 대신 날 것의 502 화면이 남는다.
 */
if (typeof importScripts === 'function') importScripts('/js/codi_local_attachments.js');
const CACHE = 'f2r-offline-v2';
const OFFLINE_URL = '/offline.html';

function isNavigation(request) {
  return request.mode === 'navigate' && request.method === 'GET';
}

/** 앞단이 서버에 닿지 못했다는 응답(배포 중 재시작 등). 서버가 직접 준 오류 화면(4xx·500·503)은 그대로 보여 준다. */
function isGatewayError(response) {
  return Boolean(response) && (response.status === 502 || response.status === 504);
}

/** 화면 이동 하나: 네트워크 응답을 그대로 주되, 끊김·게이트웨이 오류면 연결 안내 화면을 준다. */
async function navigate(request, net = self) {
  let response;
  try {
    response = await net.fetch(request);
  } catch (_) {
    return net.caches.match(OFFLINE_URL);
  }
  if (!isGatewayError(response)) return response;
  return (await net.caches.match(OFFLINE_URL)) || response;
}

self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.add(new Request(OFFLINE_URL, { cache: 'reload' }))));
  self.skipWaiting();
});

self.addEventListener('activate', event => {
  event.waitUntil(caches.keys()
    .then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});

self.addEventListener('fetch', event => {
  if (event.request.method === 'POST' && new URL(event.request.url).origin === self.location.origin
      && new URL(event.request.url).pathname === '/api/auth/logout') {
    event.waitUntil(codiLocalAttachments.activate(null).then(async () => {
      for (const client of await self.clients.matchAll({type:'window'})) client.postMessage('codi-local-logout');
    }));
    return;
  }
  if (!isNavigation(event.request)) return; // 화면 이동 말고는 손대지 않는다(브라우저 기본 동작).
  event.respondWith(navigate(event.request));
});

/** 학생 앱 숙제 알림: 신호만 오므로 내용은 학생 로그인으로, 원장용 앱이면 선생님 로그인으로 가져온다. 로그인이 풀렸으면 앱을 열어 보라고만 한다. */
async function pushMessage(net = self) {
  try {
    const sub = await net.registration.pushManager.getSubscription();
    for (const [api, url] of [['/api/naesintest/app/codi/push/message', '/student'], ['/api/tutor/easy/teacher-app/push/message', '/teacher?app=1']]) {
      const res = await net.fetch(api, { method: 'POST', credentials: 'same-origin', cache: 'no-store',
        headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ endpoint: sub && sub.endpoint }) });
      if (res.ok) return Object.assign(await res.json(), { url });
    }
  } catch (_) { /* 아래 기본 글 */ }
  return { title: '코디 알림', body: '코디 앱을 열어 숙제를 확인해 줘.' };
}

self.addEventListener('push', event => {
  event.waitUntil(pushMessage().then(m => self.registration.showNotification(m.title,
    { body: m.body, icon: '/img/pwa/codi-192.png', tag: 'codi-homework', renotify: true, data: { url: m.url || '/student' } })));
});

self.addEventListener('notificationclick', event => {
  event.notification.close();
  event.waitUntil(self.clients.openWindow((event.notification.data && event.notification.data.url) || '/student'));
});

if (typeof module === 'object' && module.exports) module.exports = { isNavigation, isGatewayError, navigate, pushMessage, OFFLINE_URL, CACHE };
