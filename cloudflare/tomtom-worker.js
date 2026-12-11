// Taxi Preis Wien – TomTom-Vermittler (Cloudflare Worker)
// Der TomTom-Schlüssel liegt nur hier als geheime Variable TOMTOM_KEY – nie in der App.
// Erlaubt sind nur zwei Dinge: Route mit Verkehr und Verkehrs-Kacheln.

const ALLOWED = [
  'https://foragario4-collab.github.io',      // iPhone-Web-App
  'https://appassets.androidplatform.net'     // Android-App
];

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const origin = req.headers.get('Origin') || '';
    const referer = req.headers.get('Referer') || '';

    const cors = {
      'Access-Control-Allow-Origin': ALLOWED.includes(origin) ? origin : ALLOWED[0],
      'Access-Control-Allow-Methods': 'GET, OPTIONS',
      'Vary': 'Origin'
    };
    if (req.method === 'OPTIONS') return new Response(null, { headers: cors });
    if (req.method !== 'GET') return new Response('Nur GET', { status: 405, headers: cors });

    // Nur Anfragen aus der eigenen App annehmen
    const fromApp = ALLOWED.includes(origin) || ALLOWED.some(a => referer.startsWith(a + '/'));
    if (!fromApp) return new Response('Nicht erlaubt', { status: 403 });
    if (!env.TOMTOM_KEY) return new Response('TOMTOM_KEY fehlt im Worker', { status: 500, headers: cors });

    const key = encodeURIComponent(env.TOMTOM_KEY);
    const num = '(-?\\d{1,3}(?:\\.\\d+)?)';
    let target = null, isTile = false;

    const r = url.pathname.match(new RegExp(`^/route/${num},${num}:${num},${num}$`));
    if (r) {
      target = `https://api.tomtom.com/routing/1/calculateRoute/${r[1]},${r[2]}:${r[3]},${r[4]}/json` +
        `?traffic=true&travelMode=car&routeType=fastest&instructionsType=coded&language=de-DE` +
        `&routeRepresentation=polyline&computeTravelTimeFor=all&sectionType=traffic&key=${key}`;
    }
    const t = url.pathname.match(/^\/traffic\/(\d{1,2})\/(\d{1,7})\/(\d{1,7})\.png$/);
    if (t) {
      isTile = true;
      target = `https://api.tomtom.com/traffic/map/4/tile/flow/relative-delay/${t[1]}/${t[2]}/${t[3]}.png?tileSize=256&key=${key}`;
    }
    if (!target) return new Response('Nicht gefunden', { status: 404, headers: cors });

    const res = await fetch(target, isTile ? { cf: { cacheTtl: 60, cacheEverything: true } } : {});
    const h = new Headers(cors);
    h.set('Content-Type', res.headers.get('Content-Type') || (isTile ? 'image/png' : 'application/json'));
    h.set('Cache-Control', isTile ? 'public, max-age=60' : 'no-store');
    return new Response(res.body, { status: res.status, headers: h });
  }
};
