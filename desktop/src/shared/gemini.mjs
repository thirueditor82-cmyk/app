// AI test mode helpers: talk to Google's Gemini API directly with the learner's own key.
// Pure functions (no DOM, no network) so they can be unit-tested; they mirror the ask-buddy
// server function so Buddy behaves the same either way.

export const DEFAULT_MODEL = 'gemma-4-26b-a4b-it';

/** Models offered in Settings (any other name can be typed in). */
export const MODELS = [
  ['gemma-4-26b-a4b-it', 'Gemma 4 (26B, quick)'],
  ['gemma-4-31b-it', 'Gemma 4 (31B, larger)'],
  ['gemini-2.5-flash', 'Gemini 2.5 Flash'],
  ['gemini-2.5-flash-lite', 'Gemini 2.5 Flash-Lite'],
  ['gemini-2.5-pro', 'Gemini 2.5 Pro'],
];

export const validModel = (m) => /^[a-z0-9][a-z0-9.-]{1,63}$/.test(m || '');
export const modelLabel = (m) => MODELS.find(([id]) => id === m)?.[1] ?? m;

/** Buddy's personality plus the learner profile (same wording as SystemPrompt.withProfile). */
export function systemText(prompt, { name = '', level = '', language = 'English' } = {}) {
  const clip = (s, n) => String(s ?? '').replace(/\s+/g, ' ').trim().slice(0, n);
  let s = prompt + '\n\nLEARNER PROFILE (from the app)';
  if (clip(name, 40)) s += '\n- Name: ' + clip(name, 40);
  if (clip(level, 40)) s += '\n- Level: ' + clip(level, 40);
  s += '\n- App language: ' + (clip(language, 20) || 'English');
  s += "\n- When the learner's message language is unclear (for example, a tool request written by the app), reply in the app language.";
  s += '\n- Format answers in Markdown. Write maths with LaTeX between $ signs, e.g. $x^2 + 1$.';
  return s;
}

/** Merges repeated roles and drops a leading Buddy turn, like Gemini needs. */
export function cleanContents(contents) {
  const out = [];
  for (const c of contents) {
    if (!c?.parts?.length) continue;
    const last = out[out.length - 1];
    if (last && last.role === c.role) last.parts.push(...c.parts);
    else out.push({ role: c.role, parts: [...c.parts] });
  }
  while (out.length && out[0].role !== 'user') out.shift();
  return out;
}

export function requestBody(system, contents, json = false) {
  return {
    systemInstruction: { parts: [{ text: system }] },
    contents: cleanContents(contents),
    generationConfig: { temperature: json ? 0.4 : 0.7, ...(json ? { responseMimeType: 'application/json' } : {}) },
  };
}

const BLOCKED = ['SAFETY', 'PROHIBITED_CONTENT', 'BLOCKLIST', 'SPII'];

/** One SSE line from Gemini → {text} | {error} | null. */
export function parseLine(line) {
  if (!line.startsWith('data:')) return null;
  let j;
  try { j = JSON.parse(line.slice(5).trim()); } catch { return null; }
  if (j?.promptFeedback?.blockReason) return { error: 'blocked' };
  const cand = j?.candidates?.[0];
  if (BLOCKED.includes(cand?.finishReason)) return { error: 'blocked' };
  const text = (cand?.content?.parts ?? []).map((p) => (typeof p?.text === 'string' && !p.thought ? p.text : '')).join('');
  return text ? { text } : null;
}

/** Gemini HTTP error → short code the app shows a friendly message for. */
export function errorCode(status, body = '') {
  if (status === 400 && /API_KEY_INVALID|API key not valid/.test(body)) return 'bad_key';
  if (status === 401 || status === 403) return 'bad_key';
  if (status === 404 || (status === 400 && /not supported|is not found/.test(body))) return 'bad_model';
  if (status === 429 || status >= 500) return 'busy';
  return 'generic';
}
