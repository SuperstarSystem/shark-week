// Shark Week service worker: offline cache + gentle heads-up notifications.
const CACHE = 'shark-app-v7';
const STATE_CACHE = 'shark-state'; // the page writes the stored prediction here
const FILES = ['./', './index.html', './manifest.webmanifest', './icon.svg', './icon-192.png', './icon-512.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' })))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys()
    .then(keys => Promise.all(keys.filter(k => k !== CACHE && k !== STATE_CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});
// Network first (so updates arrive straight away), saved copy when offline.
self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET' || new URL(req.url).origin !== self.location.origin) return;
  e.respondWith(
    fetch(req, { cache: 'no-cache' }).then(res => {
      if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(req, copy)); }
      return res;
    }).catch(() => caches.match(req, { ignoreSearch: true }).then(hit => hit || caches.match('./index.html')))
  );
});

// Local date as YYYY-MM-DD and day arithmetic (no timezone drift).
function localToday() {
  const d = new Date();
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
function dayNum(s) { const [y, m, d] = s.split('-').map(Number); return Date.UTC(y, m - 1, d) / 86400000; }

// Playful heads-up messages; keep in step with the list in index.html.
const HEADSUP = [
  ['🦈 Sharks are in the water', 'Shark week might start in the next few days. Pack your supplies.'],
  ['🦈 Fin spotted on the horizon', 'Shark week could surface in the next few days.'],
  ['🌊 The tide is turning', 'Shark week may be on its way. Maybe pack a heat pack too.'],
  ['🦈 Shark sighting likely', 'Keep supplies close for the next few days.'],
  ['🌊 Choppy waters ahead', 'Shark week might be close. Be gentle with yourself.']
];

// Show one notification per predicted shark week, if inside the heads-up window.
async function checkAndNotify() {
  const c = await caches.open(STATE_CACHE);
  const r = await c.match(new URL('__state', self.registration.scope).href);
  if (!r) return;
  const st = await r.json();
  if (!st.notify || !st.next || st.notified === st.next) return;
  const until = dayNum(st.next) - dayNum(localToday());
  if (until > st.headsUp || until < -3) return;
  const [title, body] = HEADSUP[Math.floor(Math.random() * HEADSUP.length)];
  await self.registration.showNotification(title, {
    body,
    icon: 'icon-192.png', badge: 'icon-192.png', tag: 'shark-headsup'
  });
  st.notified = st.next;
  await c.put(new URL('__state', self.registration.scope).href, new Response(JSON.stringify(st)));
}

self.addEventListener('periodicsync', e => {
  if (e.tag === 'shark-check') e.waitUntil(checkAndNotify());
});
self.addEventListener('message', e => {
  if (e.data === 'check') e.waitUntil(checkAndNotify());
});
self.addEventListener('notificationclick', e => {
  e.notification.close();
  e.waitUntil(self.clients.matchAll({ type: 'window' }).then(list =>
    list.length ? list[0].focus() : self.clients.openWindow('./index.html')));
});
