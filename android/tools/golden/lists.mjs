// lists.json: every list and fixed text the Android app copies from the web app.

import { fail } from './common.mjs';

const INDEX = ['DEFAULT_SYMPTOMS', 'GEAR_SUGGESTIONS', 'SHARK_FACTS', 'HEADSUP', 'TIPS_SYSTEM', 'FLOWS',
  'THEMES', 'CHECKINS', 'freshState'];
const SW = ['HEADSUP', 'CHECKIN_SHARK', 'CHECKIN_OTHER'];

const run = (pieces, names) => new Function(pieces.join('\n') + '\nreturn { ' + names.join(', ') + ' };')();
const messages = list => list.map(([title, body]) => ({ title, body }));

export function lists(web) {
  const indexPieces = INDEX.map(web.fromIndex);
  const swPieces = SW.map(web.fromSw);
  const page = run(indexPieces, INDEX);
  const worker = run(swPieces, SW);
  // The page and the service worker each keep a copy of the heads-up messages.
  if (JSON.stringify(page.HEADSUP) !== JSON.stringify(worker.HEADSUP)) {
    fail('HEADSUP differs between index.html and sw.js');
  }
  return {
    sources: [...indexPieces, ...swPieces],
    data: {
      defaultSymptoms: page.DEFAULT_SYMPTOMS,
      gearSuggestions: page.GEAR_SUGGESTIONS,
      sharkFacts: page.SHARK_FACTS,
      headsUp: messages(page.HEADSUP),
      checkinShark: messages(worker.CHECKIN_SHARK),
      checkinOther: messages(worker.CHECKIN_OTHER),
      tipsSystem: page.TIPS_SYSTEM,
      flows: page.FLOWS,
      themes: page.THEMES.map(([key, label]) => ({ key, label })),
      checkins: page.CHECKINS.map(([key, label]) => ({ key, label })),
      defaultSettings: page.freshState().settings,
    },
  };
}
