// Makes the golden test data for :core by running the web app's own code (HANDOFF.md section 7).
//
//   mise run golden         write the files in android/core/src/test/resources/golden/, and those
//                           that both modules' tests read in .../src/testFixtures/resources/golden/
//   mise run golden-check   write nothing; fail if a file no longer matches the web app
//
// Every date here is made up, every symptom is one of the app's built-in words and every note is
// invented. The output depends only on index.html, sw.js and these scripts: no clock, no
// Math.random, and the time zone is UTC.

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';

import { backup } from './backup.mjs';
import { checkin } from './checkin.mjs';
import {
  DAY_MS, ROOT, addDays, fail, generator, lastCommit, plain, predictBlock, readSource, sha256,
} from './common.mjs';
import { extract } from './extract.mjs';
import { lists } from './lists.mjs';
import { request } from './request.mjs';
import { summary } from './summary.mjs';
import { tide } from './tide.mjs';

process.env.TZ = 'UTC'; // before any date is made

const OUT_DIR = 'android/core/src/test/resources/golden';
// Files that the tests of :app read too.
const SHARED_DIR = 'android/core/src/testFixtures/resources/golden';
const SHARED = ['backup-v1.json', 'lists.json', 'request.json'];
const ROWS = ['histories', 'cases', 'answers']; // written one to a line, and compared one by one
const SEED = 6705;
const HISTORY_COUNT = 320; // the plan asks for at least 300
const FUNCTIONS = ['predict', 'symptomHints', 'symptomHintsAfter', 'mostUsedSymptoms', 'factOfDay'];

// ---------- The web app ----------

function loadWebApp() {
  const html = readSource('index.html');
  const sw = readSource('sw.js');
  const block = predictBlock(html);

  const found = FUNCTIONS.map(f => f + ': typeof ' + f + " === 'function' ? " + f + ' : undefined');
  const web = new Function(block + '\nreturn { ' + found.join(', ') + ' };')();
  for (const f of FUNCTIONS) {
    if (!web[f]) fail('the predict block in index.html does not define ' + f);
  }

  const version = html.match(/\bconst APP_VERSION = (\d+)\s*;/);
  if (!version) fail('index.html has no APP_VERSION');
  const fromIndex = name => extract(html, 'index.html', name);

  return {
    ...web,
    appVersion: Number(version[1]),
    defaultSymptoms: new Function(fromIndex('DEFAULT_SYMPTOMS') + '\nreturn DEFAULT_SYMPTOMS;')(),
    sha256: sha256(block),
    predictSource: block,
    fromIndex,
    fromSw: name => extract(sw, 'sw.js', name),
  };
}

// ---------- Building histories ----------

// A history is { name, starts, ends: {start: end}, logs: {date: [symptom]} }.
function history(name, starts = []) {
  return { name, starts, ends: {}, logs: {} };
}

// Logs a day, with no symptom or with some. A day with no symptom still counts as logged.
function log(h, date, ...symptoms) {
  const day = h.logs[date] || (h.logs[date] = []);
  for (const s of symptoms) if (!day.includes(s)) day.push(s);
}

function fromGaps(name, first, gaps) {
  const starts = [first];
  for (const g of gaps) starts.push(addDays(starts[starts.length - 1], g));
  return history(name, starts);
}

// `count` starts, 30 days apart.
const monthly = (name, count, first = '2025-01-10') => fromGaps(name, first, Array(count - 1).fill(30));

// Logs `symptom` `offset` days before each of the chosen starts.
function before(h, offset, symptom, which) {
  for (const i of which) log(h, addDays(h.starts[i], -offset), symptom);
}

// Gives every start an end `length` days after it.
function endAll(h, length) {
  for (const s of h.starts) h.ends[s] = addDays(s, length);
}

// Logs `symptom` `offset` days after the end of each of the chosen starts.
function after(h, offset, symptom, which) {
  for (const i of which) log(h, addDays(h.ends[h.starts[i]], offset), symptom);
}

// The cases the plan lists by name. Each is built here so that none is left to chance.
function handBuilt() {
  const list = [];
  const add = (h, build) => {
    if (build) build(h);
    list.push(h);
  };

  // Starts and gaps.
  add(history('empty'));
  add(history('no starts, some logs'), h => {
    log(h, '2025-03-01', 'cramps', 'headache');
    log(h, '2025-03-02', 'headache');
    log(h, '2025-03-03');
  });
  add(history('one start', ['2025-04-02']));
  add(history('one start with logs', ['2025-04-02']), h => {
    log(h, '2025-04-01', 'cramps');
    h.ends['2025-04-02'] = '2025-04-07';
    log(h, '2025-04-08', 'tiredness');
  });
  add(fromGaps('regular', '2025-01-03', Array(5).fill(28)));
  add(fromGaps('irregular', '2025-01-03', [24, 37, 29, 45, 21]));
  add(history('repeated and unsorted starts',
    ['2025-03-30', '2025-01-05', '2025-03-01', '2025-01-05', '2025-02-02', '2025-03-30']), h => {
    h.ends['2025-01-05'] = '2025-01-10';
    h.ends['2025-03-30'] = '2025-04-03';
    log(h, '2025-03-28', 'cramps');
    log(h, '2025-02-27', 'cramps');
  });
  add(history('one date repeated', ['2025-05-05', '2025-05-05', '2025-05-05']));
  add(fromGaps('gap of 14', '2025-01-01', [14]));
  add(fromGaps('gap of 15', '2025-01-01', [15]));
  add(fromGaps('gap of 90', '2025-01-01', [90]));
  add(fromGaps('gap of 91', '2025-01-01', [91]));
  add(fromGaps('gaps under 15 and over 90 only', '2025-01-01', [3, 120, 14, 91]));
  add(fromGaps('gaps under 15 and over 90 skipped', '2025-01-01', [28, 5, 30, 200, 29]));
  add(fromGaps('exactly 15 and 90 with 14 and 91', '2025-01-01', [15, 14, 90, 91]));
  add(fromGaps('median ends in .5', '2025-01-01', [28, 29]));
  add(fromGaps('median ends in .5, four gaps', '2025-01-01', [31, 26, 33, 30]));
  add(fromGaps('range widened to two either side', '2025-01-01', [28, 28, 28]));
  add(fromGaps('six gaps', '2025-01-01', [45, 28, 29, 28, 30, 28]));
  add(fromGaps('seven gaps, first leaves the range', '2025-01-01', [45, 28, 29, 28, 30, 28, 29]));
  add(fromGaps('ten gaps', '2024-06-01', [80, 16, 60, 27, 28, 29, 30, 31, 27, 28]));

  // Month, year and leap-day crossings.
  add(fromGaps('month crossing', '2025-04-29', [31]));
  add(fromGaps('year crossing', '2025-11-05', [28, 28]));
  add(fromGaps('leap day next', '2024-01-03', [28]));
  add(history('leap day as a start', ['2024-02-01', '2024-02-29', '2024-03-28']));
  add(history('February without a leap day', ['2025-02-01', '2025-03-01']));
  add(history('hints across a year end', ['2025-01-02', '2025-12-03', '2026-01-02']), h => {
    log(h, '2025-12-31', 'cramps');
    log(h, '2024-12-31', 'cramps');
    h.ends['2025-12-03'] = '2025-12-30';
    h.ends['2025-01-02'] = '2025-01-07';
  });
  add(history('hints across a leap day', ['2024-03-02', '2025-03-02']), h => {
    log(h, '2024-02-29', 'bloating'); // 2 days before
    log(h, '2025-02-28', 'bloating'); // 2 days before
  });
  add(history('after hints across a leap day and a year end', ['2024-02-22', '2025-12-26']), h => {
    h.ends['2024-02-22'] = '2024-02-27';
    h.ends['2025-12-26'] = '2025-12-30';
    log(h, '2024-02-29', 'tiredness'); // 2 days after
    log(h, '2026-01-01', 'tiredness'); // 2 days after
  });

  // Hints before a start: how many hits are enough.
  add(monthly('before: exactly half', 4), h => {
    before(h, 2, 'cramps', [0, 1]);
    for (const i of [2, 3]) log(h, addDays(h.starts[i], -2));
  });
  add(monthly('before: just under half, 2 of 5', 5), h => {
    before(h, 2, 'cramps', [0, 1]);
    for (const i of [2, 3, 4]) log(h, addDays(h.starts[i], -2));
  });
  add(monthly('before: just under half, 3 of 7', 7), h => {
    before(h, 2, 'cramps', [0, 1, 2]);
    for (const i of [3, 4, 5, 6]) log(h, addDays(h.starts[i], -2));
  });
  add(monthly('before: 1 hit', 2), h => {
    before(h, 2, 'cramps', [0]);
    log(h, addDays(h.starts[1], -2));
  });
  add(monthly('before: 1 hit of 1 counted start', 3), h => before(h, 2, 'cramps', [1]));
  add(monthly('before: 2 hits', 2), h => before(h, 2, 'cramps', [0, 1]));
  add(monthly('before: starts with nothing logged are not counted', 6), h => before(h, 1, 'nausea', [1, 4]));

  // Hints before a start: offsets.
  add(monthly('before: offset 4', 2), h => before(h, 4, 'headache', [0, 1]));
  add(monthly('before: offset 5', 2), h => {
    before(h, 5, 'headache', [0, 1]);
    for (const i of [0, 1]) log(h, addDays(h.starts[i], -1));
  });
  add(monthly('before: tie between offsets', 3), h => {
    before(h, 3, 'cramps', [0, 1]);
    before(h, 1, 'cramps', [1, 2]);
  });
  add(monthly('before: later offset has more hits', 3), h => {
    before(h, 1, 'cramps', [0, 1]);
    before(h, 3, 'cramps', [0, 1, 2]);
  });
  add(monthly('before: equal hits between symptoms', 2), h => {
    before(h, 3, 'tiredness', [0, 1]); // logged first, so the web app lists it first
    before(h, 2, 'cramps', [0, 1]);
    before(h, 1, 'back pain', [0, 1]);
  });
  add(monthly('before: more hits come first', 3), h => {
    before(h, 4, 'bloating', [0, 1]);
    before(h, 2, 'tiredness', [0, 1, 2]);
  });

  // Hints after an end: how many hits are enough.
  const ended = (name, count, length = 5) => {
    const h = monthly(name, count);
    endAll(h, length);
    return h;
  };
  add(ended('after: exactly half', 4), h => {
    after(h, 2, 'tiredness', [0, 1]);
    for (const i of [2, 3]) log(h, addDays(h.ends[h.starts[i]], 2));
  });
  add(ended('after: just under half, 2 of 5', 5), h => {
    after(h, 2, 'tiredness', [0, 1]);
    for (const i of [2, 3, 4]) log(h, addDays(h.ends[h.starts[i]], 2));
  });
  add(ended('after: 1 hit', 2), h => {
    after(h, 2, 'tiredness', [0]);
    log(h, addDays(h.ends[h.starts[1]], 2));
  });
  add(ended('after: 2 hits', 2), h => after(h, 2, 'tiredness', [0, 1]));
  add(ended('after: ends with nothing logged are not counted', 6), h => after(h, 1, 'nausea', [1, 4]));

  // Hints after an end: offsets.
  add(ended('after: offset 5', 2), h => after(h, 5, 'headache', [0, 1]));
  add(ended('after: offset 6', 2), h => {
    after(h, 6, 'headache', [0, 1]);
    for (const i of [0, 1]) log(h, addDays(h.ends[h.starts[i]], 1));
  });
  add(ended('after: tie between offsets', 3), h => {
    after(h, 4, 'cramps', [0, 1]);
    after(h, 2, 'cramps', [1, 2]);
  });
  add(ended('after: later offset has more hits', 3), h => {
    after(h, 1, 'cramps', [0, 1]);
    after(h, 4, 'cramps', [0, 1, 2]);
  });
  add(ended('after: equal hits between symptoms', 2), h => {
    after(h, 1, 'tiredness', [0, 1]);
    after(h, 2, 'cramps', [0, 1]);
    after(h, 3, 'back pain', [0, 1]);
  });

  // Ends: which of them count.
  for (const length of [-1, 0, 19, 20, 25]) {
    add(ended('after: end ' + length + ' days after the start', 2, length), h => after(h, 1, 'low mood', [0, 1]));
  }
  add(monthly('after: no ends', 3), h => {
    for (const s of h.starts) log(h, addDays(s, 6), 'low mood');
  });
  // The first and last ends count. A log follows each of the other two as well, so counting
  // either of them by mistake would change the answer.
  add(monthly('after: only some ends count', 4), h => {
    [5, 20, -3, 5].forEach((length, i) => { h.ends[h.starts[i]] = addDays(h.starts[i], length); });
    for (const i of [0, 1, 2, 3]) log(h, addDays(h.ends[h.starts[i]], 1), 'anxious');
  });

  // Most used symptoms.
  add(history('most used: ties go by name'), h => {
    log(h, '2025-06-01', 'trouble sleeping', 'nausea', 'cravings', 'anxious');
    log(h, '2025-06-02', 'irritable', 'bloating', 'back pain', 'tiredness');
  });
  add(history('most used: counts, then defaults'), h => {
    log(h, '2025-06-01', 'nausea');
    log(h, '2025-06-02', 'nausea', 'bloating');
  });

  return list;
}

function randomHistory(r, symptoms, name) {
  const count = r.chance(0.06) ? r.int(0, 1) : r.int(2, 11);
  const style = r.pick(['regular', 'regular', 'irregular', 'wild']);
  const usualGap = r.int(22, 36);
  const gap = () => {
    if (style === 'regular') return usualGap + r.int(-2, 2);
    if (style === 'irregular') return r.int(18, 55);
    return r.pick([r.int(1, 14), r.int(91, 150), r.int(15, 90), r.int(24, 34), 14, 15, 90, 91]);
  };

  const starts = [];
  let date = addDays('2023-01-01', r.int(0, 1200));
  for (let i = 0; i < count; i++) {
    starts.push(date);
    date = addDays(date, gap());
  }
  const h = history(name, starts.slice());

  const endChance = r.pick([0, 0.6, 0.9, 1]);
  const usual = r.int(3, 7);
  for (const s of starts) {
    if (!r.chance(endChance)) continue;
    const odd = r.pick([-3, -1, 0, 19, 20, 24]);
    h.ends[s] = addDays(s, r.chance(0.85) ? usual + r.int(-1, 1) : odd);
  }

  // Habits: a symptom that tends to come a set number of days from a start or an end.
  const habits = [];
  for (let i = r.int(0, 4); i > 0; i--) {
    const isAfter = r.chance(0.45);
    habits.push({
      isAfter,
      symptom: r.pick(symptoms),
      offset: isAfter ? r.int(1, 6) : r.int(1, 5),
      often: r.pick([0.35, 0.5, 0.75, 1]),
    });
  }
  for (const s of starts) {
    for (const habit of habits) {
      const anchor = habit.isAfter ? h.ends[s] : s;
      if (anchor && r.chance(habit.often)) {
        log(h, addDays(anchor, habit.isAfter ? habit.offset : -habit.offset), habit.symptom);
      }
    }
  }

  // Noise, including days logged with no symptom.
  const noise = r.int(0, 2 * count + 3);
  const first = starts[0] || date;
  const span = Math.round((Date.parse(date) - Date.parse(first)) / DAY_MS);
  for (let i = 0; i < noise; i++) {
    const day = addDays(first, r.int(-6, span + 6));
    const some = [];
    for (let j = r.int(0, 2); j > 0; j--) some.push(r.pick(symptoms));
    log(h, day, ...some);
  }

  // Sometimes out of order and with repeats, as the input may be.
  if (r.chance(0.2) && h.starts.length) {
    for (let i = r.int(1, 2); i > 0; i--) h.starts.push(r.pick(starts));
    for (let i = h.starts.length - 1; i > 0; i--) {
      const j = r.int(0, i);
      [h.starts[i], h.starts[j]] = [h.starts[j], h.starts[i]];
    }
  }
  return h;
}

// ---------- The answers ----------

const byDate = map => Object.fromEntries(Object.entries(map).sort((a, b) => plain(a[0], b[0])));

// The web app leaves equal hits in the order the days were first logged. The app's rule is
// hits, then name (DESIGN.md section 5); nothing else about the answer changes.
const byHitsThenName = hints => hints.slice().sort((a, b) => b.hit - a.hit || plain(a.name, b.name));

function answer(web, h) {
  const ends = byDate(h.ends);
  const days = byDate(h.logs);
  const logs = Object.fromEntries(Object.entries(days).map(([d, symptoms]) => [d, { symptoms }]));
  return {
    name: h.name,
    starts: h.starts,
    ends,
    logs: days,
    predict: web.predict(h.starts),
    symptomHints: byHitsThenName(web.symptomHints(h.starts, logs)),
    symptomHintsAfter: byHitsThenName(web.symptomHintsAfter(h.starts, ends, logs)),
    mostUsedSymptoms: {
      3: web.mostUsedSymptoms(logs, 3, web.defaultSymptoms),
      6: web.mostUsedSymptoms(logs, 6, web.defaultSymptoms),
    },
  };
}

function factCases(web, r) {
  const items = ['one', 'two', 'three', 'four', 'five', 'six', 'seven'];
  const dates = ['2024-02-28', '2024-02-29', '2024-03-01', '2025-12-31', '2026-01-01', '2000-01-01', '2099-12-31'];
  while (dates.length < 30) {
    const date = addDays('2023-01-01', r.int(0, 2000));
    if (!dates.includes(date)) dates.push(date);
  }
  return { items, cases: dates.map(date => ({ date, item: web.factOfDay(date, items) })) };
}

function predictData(web) {
  const r = generator(SEED);
  const histories = handBuilt();
  for (let i = 1; histories.length < HISTORY_COUNT; i++) {
    histories.push(randomHistory(r, web.defaultSymptoms, 'random ' + i));
  }
  return {
    appVersion: web.appVersion,
    indexCommit: lastCommit('index.html'),
    seed: SEED,
    predictSha256: web.sha256,
    defaultSymptoms: web.defaultSymptoms,
    factOfDay: factCases(web, r),
    histories: histories.map(h => answer(web, h)),
  };
}

// The other files share a header. The hash covers every piece of source the file was made from.
function withHeader(web, usesSw, { sources, data }) {
  return {
    appVersion: web.appVersion,
    indexCommit: lastCommit('index.html'),
    ...(usesSw && { swCommit: lastCommit('sw.js') }),
    sourceSha256: sha256(sources.join('\n')),
    ...data,
  };
}

async function makeFiles(web) {
  const extracted = { ...web, predict: web.predictSource };
  return {
    'predict.json': predictData(web),
    'lists.json': withHeader(web, true, lists(extracted)),
    'tide.json': withHeader(web, false, tide(extracted)),
    'checkin.json': withHeader(web, true, await checkin(extracted)),
    'summary.json': withHeader(web, false, summary(extracted)),
    'backup-v1.json': withHeader(web, false, backup(extracted)),
    'request.json': withHeader(web, false, await request(extracted)),
  };
}

// One line for each header field and each case, so that a diff can be read. lists.json has no
// cases and is indented instead.
function format(data) {
  const many = ROWS.filter(key => key in data);
  if (!many.length) return JSON.stringify(data, null, 2) + '\n';
  const lines = Object.entries(data)
    .filter(([key]) => !many.includes(key))
    .map(([key, value]) => JSON.stringify(key) + ': ' + JSON.stringify(value) + ',');
  const tables = many.map(key => '"' + key + '": [\n' + data[key].map(row => JSON.stringify(row)).join(',\n') + '\n]');
  return '{\n' + lines.join('\n') + '\n' + tables.join(',\n') + '\n}\n';
}

// ---------- Write or check ----------

const count = data => (data.histories ? data.histories.length + ' histories'
  : data.cases ? data.cases.length + ' cases' : data.backup ? 'a sample file' : 'lists');

// What is wrong with the file on disk, or null. The version and commits are only noted.
function outOfDate(name, data) {
  let old;
  try {
    old = JSON.parse(readFileSync(join(ROOT, name), 'utf8'));
  } catch (e) {
    return 'cannot read ' + name + ': ' + e.message;
  }
  const noted = ['appVersion', 'indexCommit', 'swCommit'];
  for (const key of noted) {
    if (old[key] !== data[key]) {
      console.log('golden: note: ' + name + ': ' + key + ' was ' + old[key] + ', is now ' + data[key]);
    }
  }

  const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);
  const differs = [];
  for (const key of new Set([...Object.keys(data), ...Object.keys(old)])) {
    if (noted.includes(key) || same(old[key], data[key])) continue;
    if (!ROWS.includes(key)) {
      differs.push(key);
      continue;
    }
    const before = old[key] || [];
    const now = data[key] || [];
    const changed = [];
    for (let i = 0; i < Math.max(before.length, now.length); i++) {
      if (!same(before[i], now[i])) changed.push((now[i] || before[i]).name);
    }
    differs.push(changed.length + ' ' + key + ' (first: ' + changed.slice(0, 3).join('; ') + ')');
  }
  return differs.length ? name + ' is out of date. Differs: ' + differs.join(', ') : null;
}

const args = process.argv.slice(2);
if (args.some(a => a !== '--check')) fail('usage: generate.mjs [--check]');

const files = Object.entries(await makeFiles(loadWebApp()))
  .map(([file, data]) => [(SHARED.includes(file) ? SHARED_DIR : OUT_DIR) + '/' + file, data]);
if (args.includes('--check')) {
  const wrong = [];
  for (const [name, data] of files) {
    const problem = outOfDate(name, data);
    if (problem) wrong.push(problem);
    else console.log('golden: ' + name + ' matches (' + count(data) + ')');
  }
  if (wrong.length) fail(wrong.join('\ngolden: ') + '\ngolden: run "mise run golden" and review.');
} else {
  for (const [name, data] of files) {
    mkdirSync(join(ROOT, dirname(name)), { recursive: true });
    writeFileSync(join(ROOT, name), format(data));
    console.log('golden: wrote ' + name + ' (' + count(data) + ', app version ' + data.appVersion + ')');
  }
}
