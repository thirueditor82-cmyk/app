// AI test mode on the computer: the learner's own Gemini key and the model to try. While a key is
// set, Buddy talks to Google directly (any model), so Buddy can be tried before Study Buddy's
// Supabase server is set up. The key stays on this computer and is sent only to Google.
import buddyPrompt from './gen/buddy-prompt.js';
import { DEFAULT_MODEL, validModel, systemText, requestBody, parseLine, errorCode } from '../shared/gemini.mjs';

const KEY = 'studybuddy.aitest';
const API = 'https://generativelanguage.googleapis.com';

export function testMode() {
  try { return { key: '', model: DEFAULT_MODEL, ...JSON.parse(localStorage.getItem(KEY) || '{}') }; } catch { return { key: '', model: DEFAULT_MODEL }; }
}
export const testOn = () => !!testMode().key;
const save = (m) => localStorage.setItem(KEY, JSON.stringify(m));
export const setTestKey = (key) => save({ ...testMode(), key: key.trim() });
export const clearTestKey = () => save({ ...testMode(), key: '' });
export function setTestModel(model) {
  const m = model.trim().toLowerCase().replace(/^models\//, '');
  if (validModel(m)) save({ ...testMode(), model: m });
}

const fail = (code) => Object.assign(new Error(code), { code });

/** Streams a reply straight from Google. Same arguments and result as ai.streamReply. */
export async function streamDirect({ profile, languageName, contents, json = false, onText, signal, model }) {
  const mode = testMode();
  if (!mode.key) throw fail('not_configured');
  const body = requestBody(systemText(buddyPrompt, { name: profile?.name, level: profile?.level, language: languageName }), contents, json);
  let res;
  try {
    res = await fetch(`${API}/v1beta/models/${model || mode.model}:streamGenerateContent?alt=sse`, {
      method: 'POST', signal, body: JSON.stringify(body),
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': mode.key },
    });
  } catch (e) {
    if (signal?.aborted) return '';
    throw fail('offline');
  }
  if (!res.ok) throw fail(errorCode(res.status, await res.text().catch(() => '')));
  let text = '';
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let nl;
      while ((nl = buffer.indexOf('\n')) >= 0) {
        const r = parseLine(buffer.slice(0, nl).trim());
        buffer = buffer.slice(nl + 1);
        if (!r) continue;
        if (r.error) throw fail(r.error);
        text += r.text;
        onText?.(text);
      }
    }
    const r = parseLine(buffer.trim());
    if (r?.error) throw fail(r.error);
    if (r?.text) { text += r.text; onText?.(text); }
  } catch (e) {
    if (signal?.aborted) return text;
    throw e;
  }
  return text;
}

/** Settings → "Test this model": a one-line hello and how long it took (ms). */
export async function tryModel(profile, languageName) {
  const start = Date.now();
  const text = await streamDirect({ profile, languageName, contents: [{ role: 'user', parts: [{ text: 'Say hello to me in one short, friendly sentence.' }] }] });
  return { text: text.trim(), ms: Date.now() - start };
}
