const CACHE_NAME = 'atul-salon-web-v6';
const ASSETS = [
  './',
  './index.html',
  './privacy.html',
  './delete-account.html',
  './styles.css',
  './i18n.js',
  './data.js',
  './supabase-config.example.js',
  './supabase-client.js',
  './features.js',
  './app.js',
  './manifest.webmanifest',
  './assets/gpay_qr_code.png',
  './assets/icon-192.png',
  './assets/icon-512.png',
  './assets/splash.png',
  './assets/app_icon.jpeg',
  './assets/ic_launcher_art.jpg',
  './assets/img_service_haircut.webp',
  './assets/img_service_beard.webp',
  './assets/img_service_shave.webp',
  './assets/img_service_hair_wash.webp',
  './assets/img_service_head_massage.webp',
  './assets/img_service_hair_colour.webp',
  './assets/img_cat_facial.webp',
  './assets/img_service_cleanup.webp',
  './assets/img_service_combo.webp',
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
  if (!event.request.url.startsWith(self.location.origin)) return;
  event.respondWith(
    caches.match(event.request).then((cached) => cached || fetch(event.request))
  );
});
