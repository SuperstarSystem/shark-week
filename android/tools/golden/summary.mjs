// summary.json: the text the web app's buildSummary sends with a tips request.

import { addDays, generator, randomWeeks } from './common.mjs';

const SEED = 6724;
const COUNT = 160; // the plan asks for at least 100
const DAY = '2025-06-15';
const NOTES = ['', '', 'slept badly', 'the heat pack helped', 'said "not today"; stayed in', 'two\nlines', 'calm day 🌊'];

const day = (flow = '', symptoms = [], note = '') => ({ flow, symptoms, note });

// A case is { name, today, includeNotes, gear, starts, ends, logs: {date: {flow, symptoms, note}} }.
function handBuilt() {
  const list = [];
  const add = (name, c = {}) => list.push({
    name, today: DAY, includeNotes: false, gear: [], starts: [], ends: {}, logs: {}, ...c,
  });
  const ago = n => addDays(DAY, -n);
  const every = (gap, count, lastAgo) => Array.from({ length: count }, (_, i) => ago(lastAgo + gap * (count - 1 - i)));

  add('nothing at all');
  add('nothing at all, notes on', { includeNotes: true });
  add('gear, no logs', { gear: ['binder', 'pads'] });
  add('one item of gear', { gear: ['tape'] });
  add('one start, no prediction', { starts: [ago(30)] });
  add('gap that does not count', { starts: [ago(130), ago(30)] });
  for (const count of [2, 3, 4, 8]) add((count - 1) + ' gaps', { starts: every(28, count, 20) });
  add('uneven gaps', { starts: [ago(100), ago(76), ago(41), ago(12)] });
  for (const n of [-1, 0, 1, 10, 11]) add('open start ' + n + ' days ago', { starts: [ago(n)] });
  add('an end, even today, is not active', { starts: [ago(2)], ends: { [ago(2)]: DAY } });
  add('an end before the start is not active', { starts: [ago(2)], ends: { [ago(2)]: ago(5) } });

  const logs = {
    [ago(0)]: day('heavy', ['cramps', 'tiredness'], 'the heat pack helped'),
    [ago(1)]: day('none', [], 'said "not today"; stayed in'),
    [ago(3)]: day('', ['low mood']),
    [ago(4)]: day('', [], 'two\nlines'),
    [ago(7)]: day('spotting'),
    [ago(8)]: day('light', ['nausea'], 'eight days ago is left out'),
    [addDays(DAY, 1)]: day('medium', [], 'tomorrow is left out'),
  };
  for (const includeNotes of [false, true]) {
    add('eight days of logs, notes ' + (includeNotes ? 'on' : 'off'), { includeNotes, logs, starts: [ago(1)], gear: ['binder', 'STP'] });
    add('today not logged, notes ' + (includeNotes ? 'on' : 'off'), { includeNotes, logs: { [ago(2)]: day('light', ['headache'], 'calm day 🌊') } });
  }
  for (const flow of ['none', 'spotting', 'light', 'medium', 'heavy']) add('flow ' + flow + ' today', { logs: { [DAY]: day(flow) } });
  return list;
}

function random(r, symptoms, gearList, name) {
  const { starts, ends } = randomWeeks(r, r.pick([0, 1, 2, 3, 4, 5, 8]),
    r.chance(0.2) ? () => r.pick([10, 28, 31, 95]) : undefined);
  const last = starts.length ? starts[starts.length - 1] : addDays('2024-01-01', r.int(0, 600));
  const today = addDays(last, r.chance(0.6) ? r.int(-1, 12) : r.int(0, 50));
  const logs = {};
  for (let i = r.int(0, 7); i > 0; i--) {
    const flow = r.pick(['', '', 'none', 'spotting', 'light', 'medium', 'heavy']);
    const some = new Set();
    for (let j = r.int(0, 3); j > 0; j--) some.add(r.pick(symptoms));
    const note = r.pick(NOTES);
    // A day with nothing in it is never stored.
    if (flow || some.size || note) logs[addDays(today, r.int(-10, 1))] = day(flow, [...some], note);
  }
  const gear = new Set();
  for (let i = r.pick([0, 0, 1, 2, 4]); i > 0; i--) gear.add(r.pick(gearList));
  return { name, today, includeNotes: r.chance(0.5), gear: [...gear], starts, ends, logs };
}

export function summary(web) {
  const sources = [web.predict, ...['activeStart', 'plural', 'buildSummary'].map(web.fromIndex)];
  const build = new Function(`
    let S, TODAY;
    const todayStr = () => TODAY;
    ${sources.join('\n')}
    return (stored, today) => { S = stored; TODAY = today; return buildSummary(); };`)();
  const listed = ['DEFAULT_SYMPTOMS', 'GEAR_SUGGESTIONS'].map(web.fromIndex);
  const words = new Function(listed.join('\n') + '\nreturn { DEFAULT_SYMPTOMS, GEAR_SUGGESTIONS };')();

  const r = generator(SEED);
  const states = handBuilt();
  for (let i = 1; states.length < COUNT; i++) {
    states.push(random(r, words.DEFAULT_SYMPTOMS, words.GEAR_SUGGESTIONS, 'random ' + i));
  }
  const cases = states.map(c => {
    const stored = { starts: c.starts, ends: c.ends, logs: c.logs, settings: { includeNotes: c.includeNotes, gear: c.gear } };
    return { ...c, summary: build(stored, c.today) };
  });
  return { sources: [...sources, ...listed], data: { seed: SEED, cases } };
}
