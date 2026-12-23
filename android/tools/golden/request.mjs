// request.json: the tips request the web app's requestTips would send, and what it makes of each
// kind of answer. fetch is a stand-in that records what it is given: nothing is sent anywhere.

import { addDays } from './common.mjs';

const DAY = '2025-06-15';
const KEY = 'not-a-real-key';
const MODELS = ['claude-opus-5-5', 'claude-sonnet-5-5', 'claude-haiku-5-5'];

const ago = n => addDays(DAY, -n);
const day = (flow = '', symptoms = [], note = '') => ({ flow, symptoms, note });

const HISTORIES = [
  { history: 'nothing logged', gear: [], starts: [], ends: {}, logs: {} },
  {
    history: 'active with notes', gear: ['binder', 'STP'], starts: [ago(57), ago(29), ago(1)], ends: {},
    logs: {
      [ago(0)]: day('heavy', ['cramps', 'tiredness'], 'the heat pack helped'),
      [ago(1)]: day('light', [], 'said "not today"; stayed in 🌊'),
    },
  },
  {
    history: 'between two', gear: ['tape'], starts: [ago(40), ago(12)], ends: { [ago(12)]: ago(7) },
    logs: { [ago(6)]: day('none', ['low mood'], 'two\nlines') },
  },
];

const EARLIER = [
  ['no earlier tips', ''],
  ['earlier tips of several lines', 'Sip something warm.\nRest when you can.\n\nKeep a heat pack close.'],
  ['earlier tips with quotes and more', 'Try a "slow" morning – café, crème, 茶 🌊.\nBackslash \\ and <tags> & such.'],
];

// What fetch gives back: { status, body } as the server would, or a failure to connect.
const text = (...parts) => JSON.stringify({ stop_reason: 'end_turn', content: parts.map(t => ({ type: 'text', text: t })) });
const error = type => JSON.stringify({ type: 'error', error: { type, message: 'made up' } });
const ANSWERS = [
  { name: '200 with one text part', status: 200, body: text('Rest a little.') },
  { name: '200 with several text parts', status: 200, body: text('Rest a little.\n', 'Drink water.', ' Stay warm.') },
  { name: '200 with space around the text', status: 200, body: text('\n\n  Rest a little.  \n') },
  {
    name: '200 with thinking before the text', status: 200,
    body: JSON.stringify({ stop_reason: 'end_turn', content: [{ type: 'thinking', thinking: 'made up', signature: 'x' }, { type: 'text', text: 'Rest a little.' }] }),
  },
  { name: '200 with no text part', status: 200, body: JSON.stringify({ stop_reason: 'max_tokens', content: [{ type: 'thinking', thinking: 'made up', signature: 'x' }] }) },
  { name: '200 with only white space', status: 200, body: text('  \n ') },
  { name: '200 with empty content', status: 200, body: text() },
  { name: '200 refusal with text', status: 200, body: JSON.stringify({ stop_reason: 'refusal', content: [{ type: 'text', text: 'made up' }] }) },
  { name: '400', status: 400, body: error('invalid_request_error') },
  { name: '401', status: 401, body: error('authentication_error') },
  { name: '403', status: 403, body: error('permission_error') },
  { name: '404', status: 404, body: error('not_found_error') },
  { name: '413', status: 413, body: error('request_too_large') },
  { name: '429', status: 429, body: error('rate_limit_error') },
  { name: '500', status: 500, body: error('api_error') },
  { name: '529', status: 529, body: error('overloaded_error') },
  { name: '200 with a body that is not JSON', status: 200, body: '<html>made up</html>' },
  { name: 'fetch throws', throws: true },
];

export async function request(web) {
  const sources = [web.predict, ...['activeStart', 'plural', 'TIPS_SYSTEM', 'buildSummary', 'requestTips'].map(web.fromIndex)];
  const load = new Function('fetch', `
    let S, TODAY;
    const todayStr = () => TODAY;
    ${sources.join('\n')}
    return (stored, today) => { S = stored; TODAY = today; return { buildSummary, requestTips }; };`);

  let sent;
  let answer;
  const fakeFetch = async (url, options) => {
    sent = { url, ...options };
    if (answer.throws) throw new TypeError('made up');
    const { status, body } = answer;
    return { ok: status >= 200 && status < 300, status, json: async () => JSON.parse(body) };
  };
  const app = load(fakeFetch);
  const stored = (c, model, includeNotes) => ({
    starts: c.starts, ends: c.ends, logs: c.logs,
    settings: { apiKey: KEY, model, includeNotes, gear: c.gear },
  });

  let shared;
  const cases = [];
  answer = ANSWERS[0];
  for (const model of MODELS) {
    for (const [earlier, alreadyGiven] of EARLIER) {
      for (const includeNotes of [false, true]) {
        for (const c of HISTORIES) {
          const name = [model, c.history, earlier, 'notes ' + (includeNotes ? 'on' : 'off')].join(', ');
          const web = app(stored(c, model, includeNotes), DAY);
          const summary = web.buildSummary();
          await web.requestTips(alreadyGiven);
          const body = JSON.parse(sent.body);
          shared = { url: sent.url, method: sent.method, headers: sent.headers };
          cases.push({
            name, model, includeNotes, today: DAY, gear: c.gear, starts: c.starts, ends: c.ends, logs: c.logs,
            alreadyGiven, summary, userMessage: body.messages[0].content, body,
          });
        }
      }
    }
  }

  const answers = [];
  for (answer of ANSWERS) {
    const web = app(stored(HISTORIES[0], MODELS[0], false), DAY);
    const result = await web.requestTips('');
    answers.push({ ...answer, ok: result.ok, text: result.text });
  }

  return { sources, data: { request: shared, answers, cases } };
}
