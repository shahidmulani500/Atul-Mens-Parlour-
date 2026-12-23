const CACHE_NAME = 'atul-salon-web-v2';
const ASSETS = [
  './',
  './index.html',
  './styles.css',
  './data.js',
  './app.js',
  './manifest.webmanifest',
  './assets/gpay_qr_code.png',
  './assets/ic_launcher_art.jpg',
  './assets/img_service_haircut.webp',
  './assets/img_service_beard.webp',
  './assets/img_service_combo.webp',
  './assets/img_cat_facial.webp',
  './fonts/plus_jakarta_sans.ttf',
  './fonts/source_code_pro.ttf'
];

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE_NAME).then((cache) => cache.addAll(ASSETS)));
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    )
  );
  self.clients.claim();
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;
  event.respondWith(
    caches.match(event.request).then((cached) => cached || fetch(event.request))
  );
});
