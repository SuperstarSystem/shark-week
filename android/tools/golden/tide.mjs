// tide.json: the web app's tideLevel for made-up states and dates.

import { addDays, generator, randomWeeks } from './common.mjs';

const SEED = 6722;
const COUNT = 320; // the plan asks for at least 200

// A case is { name, today, starts, ends: {start: end}, logs: {date: flow} }. A flow of "" is a day
// that was logged with no flow.
function handBuilt() {
  const list = [];
  const add = (name, today, starts = [], ends = {}, logs = {}) => list.push({ name, today, starts, ends, logs });
  const day = '2025-06-15';
  const ago = n => addDays(day, -n);

  // The latest start has no end: tide is 1 from the start day to 10 days after it.
  for (const n of [-1, 0, 1, 10, 11]) add('open start ' + n + ' days ago', day, [ago(n)]);

  // The latest start has an end: from the start to the end, both included.
  for (const n of [-1, 0, 3, 5, 6]) {
    add('start to end of 5 days, today is day ' + n, addDays('2025-06-01', n), ['2025-06-01'], { '2025-06-01': '2025-06-06' });
  }
  add('end on the start day', '2025-06-01', ['2025-06-01'], { '2025-06-01': '2025-06-01' });
  add('end before the start', '2025-06-03', ['2025-06-01'], { '2025-06-01': '2025-05-30' });
  add('a very late end still counts', '2025-07-10', ['2025-06-01'], { '2025-06-01': '2025-07-15' });

  // Today inside an older start to end.
  for (const [n, what] of [[-1, 'the day before'], [0, 'the first day'], [5, 'the last day'], [6, 'the day after']]) {
    add('older shark week, ' + what, addDays('2025-03-01', n), ['2025-03-01', '2025-09-01'], { '2025-03-01': '2025-03-06' });
  }
  add('older start with no end', '2025-03-02', ['2025-03-01', '2025-09-01']);

  // With a prediction: by days until the guess. Gaps of 28, so the guess is 28 days after the last.
  const starts = ['2025-01-01', '2025-01-29', '2025-02-26'];
  const next = '2025-03-26';
  const ends = { '2025-02-26': '2025-03-01' };
  const untils = [20, 15, 14];
  for (let d = 13; d >= -8; d--) untils.push(d);
  untils.push(-30);
  for (const until of untils) {
    add('guess in ' + until + ' days', addDays(next, -until), starts, ends);
    if (until <= 13) add('guess in ' + until + ' days, no ends', addDays(next, -until), starts);
  }
  add('flow today does not change a prediction', addDays(next, -20), starts, ends, { [addDays(next, -20)]: 'heavy' });
  add('open start wins over the guess', '2025-01-18', ['2025-01-01', '2025-01-16']);
  add('latest start in the future', '2025-01-20', ['2025-01-01', '2025-01-29']);

  // With no prediction: flow today or yesterday.
  for (const flow of ['', 'none', 'spotting', 'light', 'medium', 'heavy']) {
    add('no starts, flow "' + flow + '" today', day, [], {}, { [day]: flow });
    add('no starts, flow "' + flow + '" yesterday', day, [], {}, { [ago(1)]: flow });
  }
  add('no starts, no logs', day);
  add('no starts, flow two days ago', day, [], {}, { [ago(2)]: 'heavy' });
  add('no starts, flow tomorrow', day, [], {}, { [addDays(day, 1)]: 'heavy' });
  add('no starts, no flow today but flow yesterday', day, [], {}, { [day]: 'none', [ago(1)]: 'light' });
  add('one old start, nothing logged', day, [ago(40)]);
  add('one old start, flow today', day, [ago(40)], {}, { [day]: 'medium' });
  add('only gaps that do not count', day, [ago(140), ago(40)]);
  return list;
}

function random(r, name) {
  const { starts, ends } = randomWeeks(r, r.pick([0, 1, 2, 3, 4, 6, 8]),
    r.chance(0.15) ? () => r.pick([5, 14, 91, 120]) : undefined);
  const last = starts.length ? starts[starts.length - 1] : addDays('2024-01-01', r.int(0, 600));
  const today = r.chance(0.2) && starts.length ? addDays(r.pick(starts), r.int(-2, 9)) : addDays(last, r.int(-3, 55));
  const logs = {};
  for (let i = r.int(0, 4); i > 0; i--) {
    logs[addDays(today, r.int(-3, 1))] = r.pick(['', 'none', 'spotting', 'light', 'medium', 'heavy']);
  }
  return { name, today, starts, ends, logs };
}

export function tide(web) {
  const sources = [web.predict, web.fromIndex('tideLevel')];
  const tideLevel = new Function(sources.join('\n') + '\nreturn tideLevel;')();
  const r = generator(SEED);
  const states = handBuilt();
  for (let i = 1; states.length < COUNT; i++) states.push(random(r, 'random ' + i));
  const cases = states.map(c => {
    const logs = Object.fromEntries(Object.entries(c.logs).map(([date, flow]) => [date, { flow }]));
    return { ...c, level: tideLevel({ starts: c.starts, ends: c.ends, logs }, c.today) };
  });
  return { sources, data: { seed: SEED, cases } };
}
