/* FoodNova service worker: keeps the app shell (HTML, the one stylesheet, scripts)
   available offline so kitchen and counter screens still render with no network.
   API calls always go to the network. */
const SHELL = 'foodnova-shell-v3';
const ASSETS = [
  '/', '/index.html', '/track.html', '/kitchen.html', '/counter.html', '/admin.html', '/staff.html',
  '/css/foodnova.css', '/js/fn.js', '/js/order.js', '/js/track.js',
  '/manifest.webmanifest', '/icons/icon.svg', '/icons/icon-192.png'
];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(SHELL).then(c => Promise.all(ASSETS.map(a => c.add(a).catch(() => null)))));
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== SHELL).map(k => caches.delete(k)))));
  self.clients.claim();
});

self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
  if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/ws')) return;
  // Network first (fresh code), cache fallback (offline), and refresh the cache.
  e.respondWith(
    fetch(e.request).then(res => {
      if (res.ok) { const copy = res.clone(); caches.open(SHELL).then(c => c.put(e.request, copy)); }
      return res;
    }).catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r || caches.match('/index.html')))
  );
});
