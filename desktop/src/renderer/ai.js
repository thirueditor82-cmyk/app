// Gemini through Study Buddy's Supabase Edge Function "ask-buddy". No Gemini API key in the app:
// it is stored on Supabase, and the function only answers signed-in users (a guest is fine).
// The function adds Buddy's personality and the learner profile on the server.
import { isConfigured as cloudConfigured, accessToken, tokenRejected, functionsUrl, anonKey } from './cloud.js';
import { t } from './i18n.js';
import { testOn, streamDirect } from './testmode.js';

/** True when Buddy can answer: AI test mode (own key) or Study Buddy's server. */
export const isConfigured = () => testOn() || cloudConfigured();

/** A File (image or PDF) → Gemini inline data part. */
export async function filePart(file) {
  const buf = new Uint8Array(await file.arrayBuffer());
  let bin = '';
  for (let i = 0; i < buf.length; i += 0x8000) bin += String.fromCharCode(...buf.subarray(i, i + 0x8000));
  return { inlineData: { mimeType: file.type || 'application/octet-stream', data: btoa(bin) } };
}

export const MAX_FILE_BYTES = 15 * 1024 * 1024;
export const isSupportedFile = (f) => f && f.size <= MAX_FILE_BYTES && (f.type.startsWith('image/') || f.type === 'application/pdf');

/**
 * Streams a reply. `history` = [{user:boolean, text}], earlier turns only.
 * Calls onText(fullTextSoFar) as words arrive; resolves to the full text.
 * `signal` (AbortSignal) stops streaming early and keeps what arrived.
 */
export async function streamReply({ profile, languageName, history, prompt, attachment, onText, signal }) {
  if (!isConfigured()) throw Object.assign(new Error('not configured'), { code: 'not_configured' });
  const contents = history.filter((m) => m.text).map((m) => ({ role: m.user ? 'user' : 'model', parts: [{ text: m.text }] }));
  contents.push({ role: 'user', parts: attachment ? [attachment, { text: prompt }] : [{ text: prompt }] });
  // AI test mode: the learner's own key, straight to Google with the chosen model.
  if (testOn()) return streamDirect({ profile, languageName, contents, onText, signal });
  const body = JSON.stringify({ contents, profile: { name: profile.name, level: profile.level, language: languageName } });

  let res;
  for (let attempt = 0; attempt < 2; attempt++) {
    const token = await accessToken();
    try {
      res = await fetch(functionsUrl('ask-buddy'), {
        method: 'POST', body, signal,
        headers: { Authorization: `Bearer ${token}`, apikey: anonKey(), 'Content-Type': 'application/json' },
      });
    } catch (e) {
      if (signal?.aborted) return '';
      throw Object.assign(new Error('offline'), { code: 'offline', cause: e });
    }
    if (res.status !== 401 || attempt) break;
    tokenRejected();               // stale session: get a fresh token and try once more
  }
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw Object.assign(new Error(err.error || `http_${res.status}`), { code: err.error || 'generic' });
  }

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
        const line = buffer.slice(0, nl).trim();
        buffer = buffer.slice(nl + 1);
        if (!line.startsWith('data:')) continue;
        const payload = line.slice(5).trim();
        if (payload === '[DONE]') return text;
        const msg = JSON.parse(payload);
        if (msg.error) throw Object.assign(new Error(msg.error), { code: msg.error });
        text += msg.text || '';
        onText?.(text);
      }
    }
  } catch (e) {
    if (signal?.aborted) return text;
    throw e;
  }
  return text;
}

/** One-shot answer (tools). */
export async function generate({ profile, languageName, prompt, attachment, onText, signal }) {
  return streamReply({ profile, languageName, history: [], prompt, attachment, onText, signal });
}

/** Friendly message for an error (same wording as the phone app). */
export function errorMessage(e) {
  switch (e?.code) {
    case 'not_configured': return t('error_not_configured');
    case 'offline': return navigator.onLine ? t('error_generic') : t('error_offline');
    case 'busy': return t('error_busy');
    case 'limit': return t('error_limit');
    case 'bad_key': return t('error_bad_key');
    case 'bad_model': return t('error_bad_model');
    case 'blocked': return t('error_blocked');
    default: return navigator.onLine ? t('error_generic') : t('error_offline');
  }
}
