// backup-v1.json: a backup file as the web app saves it, made from made-up data.
//
// The state goes through the web app's own freshState and normalise, as stored data does when the
// app opens. What "Save a backup" then does to it is in an anonymous handler in index.html
// ($('bk').onclick), which cannot be taken out by name: its three steps are repeated in saved().

import { fail, readSource } from './common.mjs';

// The handler's own line for those steps. If it changes, saved() has to follow.
const HANDLER = "const copy = JSON.parse(JSON.stringify(S)); copy.settings.apiKey = ''; " +
  'delete copy.settings.lock; delete copy.settings.bio; copy.settings.lastTips = null;';

function saved(state) {
  const copy = JSON.parse(JSON.stringify(state)); // 1. a copy
  copy.settings.apiKey = ''; delete copy.settings.lock; delete copy.settings.bio; // 2. no key, no lock
  copy.settings.lastTips = null; // 3. no saved tips
  return copy;
}

const day = (flow = '', symptoms = [], note = '') => ({ flow, symptoms, note });

// What is stored on the phone: every setting that goes into a backup is away from its default.
const STORED = {
  starts: ['2025-02-01', '2025-03-03', '2025-03-30', '2025-04-28'],
  ends: { '2025-02-01': '2025-02-06', '2025-03-03': '2025-03-08', '2025-03-30': '2025-04-03' },
  logs: {
    '2025-03-28': day('', ['cramps', 'low mood']),
    '2025-03-29': day('', [], 'said "not today"; stayed in 🌊'),
    '2025-03-30': day('medium', ['cramps'], 'first line\nsecond line'),
    '2025-03-31': day('heavy'),
    '2025-04-01': day('light', ['tiredness', 'headache']),
    '2025-04-02': day('spotting'),
    '2025-04-03': day('none', ['bloating']),
  },
  settings: {
    headsUp: 5, notify: true, lastNotified: '2025-04-28', gear: ['binder', 'tape'],
    customGear: ['heat pack'], customSymptoms: ['nausea'], notStart: ['2025-02-14', '2025-02-15'],
    apiKey: 'fake-fake-fake', model: 'claude-haiku-5-5', includeNotes: true, theme: 'ocean',
    checkin: 'more', tide: false,
    lock: { on: true, salt: 'fake-salt', hash: 'fake-hash' },
    bio: { on: true, credId: 'fake-id', pubKey: 'fake-public', alg: -7 },
    autoTips: true, autoTipsDate: '2025-04-30', lastTips: { date: '2025-04-30', text: 'made-up tips' },
  },
};

export function backup(web) {
  if (!readSource('index.html').includes(HANDLER)) {
    fail('the "Save a backup" handler in index.html has changed; update saved() in backup.mjs');
  }
  const sources = ['freshState', 'normalise'].map(web.fromIndex);
  const normalise = new Function(sources.join('\n') + '\nreturn normalise;')();
  const file = saved(normalise(JSON.parse(JSON.stringify(STORED))));
  return { sources: [...sources, HANDLER], data: { backup: file } };
}
