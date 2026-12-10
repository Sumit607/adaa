// Adaa service worker: always fetch the newest app when online (so updates arrive by themselves),
// fall back to the saved copy when offline. Live search (/api) and photos go straight to the network.
const CACHE = 'adaa-v3';
const SHELL = ['/', '/index.html', '/styles.css', '/js/app.js', '/js/ui.js', '/js/camera.js', '/js/editor.js', '/js/engine.js', '/js/logic.js',
  '/js/pose.js', '/js/worker.js', '/data/library.json', '/data/photos.json', '/data/trends.json', '/icon.svg', '/icon-192.png',
  '/manifest.webmanifest', '/img/sample.jpg'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
  if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/apk') || url.pathname.endsWith('.apk')) return;
  e.respondWith(fetch(e.request).then(res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); }
    return res;
  }).catch(() => caches.match(e.request).then(r => r || caches.match('/index.html'))));
});
