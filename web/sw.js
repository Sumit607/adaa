// Adaa service worker: always fetch the newest app when online (so updates arrive by themselves),
// fall back to the saved copy when offline. Unsplash photos are kept once seen.
const CACHE = 'adaa-v1';
const SHELL = ['/', '/index.html', '/styles.css', '/js/app.js', '/js/engine.js', '/js/logic.js', '/js/pose.js', '/js/worker.js',
  '/data/library.json', '/data/photos.json', '/icon.svg', '/icon-192.png', '/manifest.webmanifest', '/img/sample.jpg'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET') return;
  if (url.hostname === 'images.unsplash.com') {
    e.respondWith(caches.open('adaa-photos').then(async c => {
      const hit = await c.match(e.request);
      if (hit) return hit;
      const res = await fetch(e.request);
      if (res.ok || res.type === 'opaque') c.put(e.request, res.clone());
      return res;
    }));
    return;
  }
  if (url.origin !== location.origin || url.pathname.startsWith('/apk') || url.pathname.endsWith('.apk')) return;
  e.respondWith(fetch(e.request).then(res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); }
    return res;
  }).catch(() => caches.match(e.request).then(r => r || caches.match('/index.html'))));
});
