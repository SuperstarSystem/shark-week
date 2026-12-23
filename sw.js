// Tidal Watch service worker: offline cache + gentle heads-up notifications.
const CACHE = 'shark-app-v14';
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
function localDateOf(d) {
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
function localToday() { return localDateOf(new Date()); }
function dayNum(s) { const [y, m, d] = s.split('-').map(Number); return Date.UTC(y, m - 1, d) / 86400000; }

// Playful heads-up messages; keep in step with the list in index.html.
const HEADSUP = [
  ['🦈 Sharks are in the water', 'Shark week might start in the next few days. Pack your supplies.'],
  ['🦈 Fin spotted on the horizon', 'Shark week could surface in the next few days.'],
  ['🌊 The tide is turning', 'Shark week may be on its way. Maybe pack a heat pack too.'],
  ['🦈 Shark sighting likely', 'Keep supplies close for the next few days.'],
  ['🌊 Choppy waters ahead', 'Shark week might be close. Be gentle with yourself.']
];
// Check-in messages (title, body): during shark week, and the rest of the time.
const CHECKIN_SHARK = [
  ['🌊 How\'s the water today?', 'Tap to note how you feel.'],
  ['🦈 Quick check-in: how are you feeling?', 'Tap to note it in a few seconds.'],
  ['🌊 Checking in', 'How are the waves today? Tap to log.'],
  ['🦈 Hello from the deep end', 'Anything you want to note about today?'],
  ['🌊 Gentle check-in', 'Be kind to yourself. Tap to note how today feels.']
];
const CHECKIN_OTHER = [
  ['🐚 Quick check-in: any aches or moods today?', 'Tap to note them.'],
  ['🌊 Calm waters? Tap to note how you feel.', 'A few taps is plenty.'],
  ['🐚 Checking in', 'Anything to note today? Small things count.'],
  ['🦈 Fin-free day?', 'Tap to note how you feel, if you like.'],
  ['🌊 Quick check-in', 'How are you doing today? Tap to log.']
];

// Pure decision: should a check-in notification show now? state is what the page saved; random is 0..1.
function shouldCheckin(st, now, random) {
  if (!st || (st.checkin !== 'shark' && st.checkin !== 'more')) return false;
  const h = now.getHours();
  if (h < 9 || h >= 21) return false;
  const today = localDateOf(now);
  if (st.lastCheckin === today || st.lastLog === today) return false;
  const n = dayNum(today);
  const active = !!st.lastStart && (st.lastEnd
    ? dayNum(st.lastStart) <= n && n <= dayNum(st.lastEnd)
    : n - dayNum(st.lastStart) >= 0 && n - dayNum(st.lastStart) <= 10);
  if (active) return true;
  if (st.checkin !== 'more') return false;
  const since = st.lastCheckin ? n - dayNum(st.lastCheckin) : Infinity;
  return since >= 3 && random < 0.5;
}

const STATE_URL = () => new URL('__state', self.registration.scope).href;
async function readState() {
  const c = await caches.open(STATE_CACHE);
  const r = await c.match(STATE_URL());
  return r ? r.json() : null;
}
async function writeState(st) {
  const c = await caches.open(STATE_CACHE);
  await c.put(STATE_URL(), new Response(JSON.stringify(st)));
}

// Show one notification per predicted shark week, if inside the heads-up window.
async function checkAndNotify() {
  const st = await readState();
  if (!st || !st.notify || !st.next || st.notified === st.next) return;
  const until = dayNum(st.next) - dayNum(localToday());
  if (until > st.headsUp || until < -3) return;
  const [title, body] = HEADSUP[Math.floor(Math.random() * HEADSUP.length)];
  await self.registration.showNotification(title, {
    body,
    icon: 'icon-192.png', badge: 'icon-192.png', tag: 'shark-headsup'
  });
  st.notified = st.next;
  await writeState(st);
}

async function checkInMaybe() {
  const st = await readState();
  const now = new Date();
  if (!shouldCheckin(st, now, Math.random())) return;
  const today = localDateOf(now), n = dayNum(today);
  const inWeek = !!st.lastStart && (st.lastEnd ? n <= dayNum(st.lastEnd) : true) && n >= dayNum(st.lastStart);
  const list = inWeek ? CHECKIN_SHARK : CHECKIN_OTHER;
  const [title, body] = list[Math.floor(Math.random() * list.length)];
  await self.registration.showNotification(title, {
    body, icon: 'icon-192.png', badge: 'icon-192.png', tag: 'shark-checkin', data: { go: 'log' }
  });
  st.lastCheckin = today;
  await writeState(st);
}

async function runChecks() {
  try { await checkAndNotify(); } catch (e) { /* keep going */ }
  try { await checkInMaybe(); } catch (e) { /* ignore */ }
}

self.addEventListener('periodicsync', e => {
  if (e.tag === 'shark-check') e.waitUntil(runChecks());
});
self.addEventListener('message', e => {
  if (e.data === 'check') e.waitUntil(runChecks());
});
self.addEventListener('notificationclick', e => {
  e.notification.close();
  const toLog = !!(e.notification.data && e.notification.data.go === 'log');
  e.waitUntil(self.clients.matchAll({ type: 'window' }).then(list => {
    if (list.length) {
      if (toLog) list[0].postMessage({ go: 'log' });
      return list[0].focus();
    }
    return self.clients.openWindow(toLog ? './index.html#log' : './index.html');
  }));
});
