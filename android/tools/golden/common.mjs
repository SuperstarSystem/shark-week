// What the parts of the golden data script share. Nothing here makes a date until it is asked to.

import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

export const ROOT = resolve(import.meta.dirname, '../../..');

export function fail(message) {
  console.error('golden: ' + message);
  process.exit(1);
}

export const readSource = name => readFileSync(join(ROOT, name), 'utf8');

export const lastCommit = name =>
  execFileSync('git', ['log', '-1', '--format=%H', '--', name], { cwd: ROOT, encoding: 'utf8' }).trim();

export const sha256 = text => createHash('sha256').update(text, 'utf8').digest('hex');

// The marked block of pure functions in index.html.
export function predictBlock(html) {
  const open = '// <predict>';
  const close = '// </predict>';
  const from = html.indexOf(open);
  const to = html.indexOf(close);
  if (from < 0) fail('index.html has no "' + open + '" marker');
  if (to < 0) fail('index.html has no "' + close + '" marker');
  if (to < from) fail('index.html has the predict markers in the wrong order');
  return html.slice(from + open.length, to);
}

// ---------- Dates and random numbers ----------

export const DAY_MS = 86400000;
export const addDays = (date, n) => new Date(Date.parse(date + 'T00:00:00Z') + n * DAY_MS).toISOString().slice(0, 10);
export const plain = (a, b) => (a < b ? -1 : a > b ? 1 : 0); // never localeCompare

// mulberry32: small, seeded, the same everywhere.
export function generator(seed) {
  let a = seed >>> 0;
  const next = () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  const int = (lo, hi) => lo + Math.floor(next() * (hi - lo + 1)); // both included
  const chance = p => next() < p;
  const pick = list => list[int(0, list.length - 1)];
  return { int, chance, pick };
}

// Starts and ends as the web app stores them: unique and in date order. Each gap is 14 to 45 days
// unless `gap` says otherwise.
export function randomWeeks(r, count, gap = () => r.int(14, 45)) {
  const starts = [];
  const ends = {};
  let date = addDays('2023-01-01', r.int(0, 1200));
  const endChance = r.pick([0, 0.6, 0.9, 1]);
  for (let i = 0; i < count; i++) {
    starts.push(date);
    if (r.chance(endChance)) ends[date] = addDays(date, r.chance(0.85) ? r.int(2, 8) : r.pick([-2, 0, 19, 20, 25]));
    date = addDays(date, gap());
  }
  return { starts, ends };
}
