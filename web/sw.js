// Offline-Cache für die App-Hülle. Karte, Suche und Route brauchen Internet.
const CACHE = 'taxipreis-v44';
const SHELL = [
  './',
  './index.html',
  './manifest.webmanifest',
  './icons/icon-180.png',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './config.js',
  './vendor/leaflet.css',
  './vendor/leaflet.js',
  './vendor/maplibre-gl.css',
  './vendor/maplibre-gl.js',
  './vendor/leaflet-maplibre-gl.js',
  './vendor/wien.json',
  './vendor/airport.json',
  './pay/visa.png','./pay/mastercard.png','./pay/amex.png','./pay/applepay.png','./pay/googlepay.png','./pay/maestro.png','./pay/paypal.png','./pay/kontaktlos.png'
];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => Promise.all(SHELL.map(u => c.add(u).catch(() => {})))).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(
    caches.keys()
      .then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  // Live-Daten nie aus dem Cache
  if (/nominatim|osrm|photon|openfreemap|tile\.openstreetmap|tomtom/.test(url.hostname)) return;

  // Seite und Einstellungen: zuerst Netz (für Updates), sonst Cache
  if (req.mode === 'navigate' || url.pathname.endsWith('/config.js')) {
    e.respondWith(
      fetch(req).then(r => {
        const copy = r.clone();
        caches.open(CACHE).then(c => c.put(req.mode === 'navigate' ? './index.html' : req, copy));
        return r;
      }).catch(() => caches.match(req.mode === 'navigate' ? './index.html' : req))
    );
    return;
  }

  // Rest: Cache zuerst
  e.respondWith(
    caches.match(req).then(hit => hit || fetch(req).then(r => {
      if (r.ok && (url.origin === location.origin || /cdnjs|fonts\.(googleapis|gstatic)/.test(url.hostname))) {
        const copy = r.clone();
        caches.open(CACHE).then(c => c.put(req, copy));
      }
      return r;
    }))
  );
});
