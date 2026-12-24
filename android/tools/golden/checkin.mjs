// checkin.json: whether the web app would show a check-in, and from which list.
//
// Three pieces of the web app's own code run here: syncStateToCache (the page) makes the state the
// service worker reads out of the stored data, then shouldCheckin and checkInMaybe (sw.js) decide.

import { addDays, fail, generator, randomWeeks } from './common.mjs';

const SEED = 6723;
const COUNT = 420; // the plan asks for at least 200
const DAY = '2025-06-15';

// A case is { name, today, hour, random, mode, lastCheckin, starts, ends, loggedDays }.
function handBuilt() {
  const list = [];
  const add = (name, c = {}) => list.push({
    name, today: DAY, hour: 12, random: 0.25, mode: 'shark', lastCheckin: null,
    starts: [addDays(DAY, -2)], ends: {}, loggedDays: [], ...c,
  });
  const ago = n => addDays(DAY, -n);

  for (let hour = 0; hour < 24; hour++) add('hour ' + hour, { hour });
  for (const mode of ['off', 'shark', 'more']) {
    add('mode ' + mode + ' while active', { mode });
    add('mode ' + mode + ' with no starts', { mode, starts: [] });
  }
  for (const n of [-1, 0, 1, 2, 3, 4, 30]) {
    add('active, last check-in ' + n + ' days ago', { lastCheckin: ago(n) });
    add('not active, last check-in ' + n + ' days ago', { mode: 'more', starts: [], lastCheckin: ago(n) });
  }
  add('today is the latest logged day', { loggedDays: [ago(3), DAY] });
  add('yesterday is the latest logged day', { loggedDays: [ago(1)] });
  add('a later day is logged as well as today', { loggedDays: [DAY, addDays(DAY, 1)] });

  // Active, and which list. With no end the shark list goes on after the 10 active days.
  for (const n of [-1, 0, 10, 11, 60]) {
    for (const mode of ['shark', 'more']) add('open start ' + n + ' days ago, mode ' + mode, { mode, starts: [ago(n)] });
  }
  for (const n of [-1, 0, 3, 5, 6]) {
    const start = '2025-06-01';
    for (const mode of ['shark', 'more']) {
      add('start to end of 5 days, day ' + n + ', mode ' + mode,
        { mode, today: addDays(start, n), starts: [start], ends: { [start]: addDays(start, 5) } });
    }
  }
  add('a long shark week is still active', { starts: [ago(25)], ends: { [ago(25)]: addDays(DAY, 5) } });
  add('end before the start', { mode: 'more', starts: [ago(2)], ends: { [ago(2)]: ago(4) } });
  add('only an older week holds today', { mode: 'more', starts: [ago(3), addDays(DAY, 20)], ends: { [ago(3)]: DAY } });

  // Chance: outside an active one it takes a random number under 0.5.
  for (const random of [0, 0.25, 0.4999999, 0.5, 0.5000001, 0.75, 0.9999999]) {
    add('not active, random ' + random, { mode: 'more', starts: [], random });
    add('not active with an open start, random ' + random, { mode: 'more', starts: [ago(20)], random });
    add('active, random ' + random, { random });
  }
  return list;
}

function random(r, name) {
  const { starts, ends } = randomWeeks(r, r.pick([0, 1, 2, 4]));
  const last = starts.length ? starts[starts.length - 1] : addDays('2024-01-01', r.int(0, 600));
  const today = addDays(last, r.chance(0.6) ? r.int(-2, 13) : r.int(-5, 60));
  const loggedDays = new Set();
  for (let i = r.int(0, 3); i > 0; i--) loggedDays.add(addDays(today, r.pick([-6, -2, -1, -1, 0, 2])));
  return {
    name, today,
    hour: r.chance(0.75) ? r.int(9, 20) : r.int(0, 23),
    random: r.pick([r.int(0, 499), r.int(500, 999)]) / 1000,
    mode: r.pick(['off', 'shark', 'shark', 'more', 'more', 'more']),
    lastCheckin: r.chance(0.5) ? null : addDays(today, -r.int(0, 6)),
    starts, ends, loggedDays: [...loggedDays].sort(),
  };
}

// The page's syncStateToCache, with stand-ins for the browser's cache.
function stateMaker(web) {
  const sources = [web.predict, web.fromIndex('syncStateToCache')];
  const make = new Function(`
    let S, old, saved;
    const window = { caches: true }, navigator = { serviceWorker: true };
    const stateKey = async () => 'state';
    class Response { constructor(body) { this.body = body; } }
    const cache = { match: async () => ({ json: async () => old }), put: async (key, r) => { saved = r.body; } };
    const caches = { open: async () => cache };
    ${sources.join('\n')}
    return async (stored, before) => {
      S = stored; old = before; saved = null;
      await syncStateToCache();
      return saved && JSON.parse(saved);
    };`)();
  return { sources, make };
}

// The service worker's decision, with stand-ins for its clock, chance, state and notifications.
function serviceWorker(web) {
  const names = ['localDateOf', 'dayNum', 'CHECKIN_SHARK', 'CHECKIN_OTHER', 'shouldCheckin', 'checkInMaybe'];
  const sources = names.map(web.fromSw);
  const load = new Function('Date', 'Math', 'self', 'readState', 'writeState',
    sources.join('\n') + '\nreturn { ' + names.join(', ') + ' };');

  const decide = async (state, now, chance) => {
    let shown = null;
    let draws = 0;
    class FixedDate extends Date {
      constructor(...args) { super(...(args.length ? args : [now])); }
    }
    // The first number decides; the second picks the message, and any would do.
    const fixedMath = Object.assign(Object.create(Math), { random: () => (draws++ ? 0 : chance) });
    const self = { registration: { showNotification: async (title, options) => { shown = [title, options.body]; } } };
    const sw = load(FixedDate, fixedMath, self, async () => ({ ...state }), async () => {});
    const should = sw.shouldCheckin(state, new Date(now), chance);
    await sw.checkInMaybe();
    if (should !== (shown !== null)) fail('checkInMaybe and shouldCheckin disagree for ' + JSON.stringify(state));
    if (!shown) return null;
    const holds = list => list.some(([title, body]) => title === shown[0] && body === shown[1]);
    const from = [['shark', sw.CHECKIN_SHARK], ['other', sw.CHECKIN_OTHER]].filter(([, list]) => holds(list));
    if (from.length !== 1) fail('cannot tell which check-in list "' + shown[0] + '" came from');
    return from[0][0];
  };
  return { sources, decide };
}

export async function checkin(web) {
  const page = stateMaker(web);
  const worker = serviceWorker(web);
  const r = generator(SEED);
  const states = handBuilt();
  for (let i = 1; states.length < COUNT; i++) states.push(random(r, 'random ' + i));

  const cases = [];
  for (const c of states) {
    const stored = {
      starts: c.starts,
      ends: c.ends,
      logs: Object.fromEntries(c.loggedDays.map(date => [date, {}])),
      settings: { headsUp: 3, notify: false, lastNotified: null, checkin: c.mode },
    };
    const state = await page.make(stored, { lastCheckin: c.lastCheckin });
    if (!state) fail('syncStateToCache saved nothing for "' + c.name + '"');
    const now = Date.parse(c.today + 'T00:00:00Z') + c.hour * 3600000 + 59 * 60000;
    cases.push({ ...c, list: await worker.decide(state, now, c.random) });
  }
  return { sources: [...page.sources, ...worker.sources], data: { seed: SEED, cases } };
}
