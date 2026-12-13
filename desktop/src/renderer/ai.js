// Gemini through Firebase AI Logic (web SDK). No Gemini API key in the app: Firebase keeps it on
// Google's side. The Firebase web config only holds public project identifiers.
import { initializeApp } from 'firebase/app';
import { getAI, getGenerativeModel, GoogleAIBackend } from 'firebase/ai';
import firebaseConfig from './gen/firebase-config.js';
import SYSTEM_PROMPT from './gen/system-prompt.js';
import { t } from './i18n.js';

const MODEL = 'gemini-2.5-flash';
export const isConfigured = () => !!(firebaseConfig && firebaseConfig.apiKey && firebaseConfig.projectId);

let ai = null;
function service() {
  if (!isConfigured()) throw Object.assign(new Error('not configured'), { notConfigured: true });
  if (!ai) ai = getAI(initializeApp(firebaseConfig), { backend: new GoogleAIBackend() });
  return ai;
}

/** Buddy's personality plus what we know about the learner (same as the Android app). */
function systemInstruction(profile, languageName) {
  let s = SYSTEM_PROMPT + '\n\nLEARNER PROFILE (from the app)';
  if (profile.name) s += `\n- Name: ${profile.name}`;
  if (profile.level) s += `\n- Level: ${profile.level}`;
  s += `\n- App language: ${languageName}`;
  s += "\n- When the learner's message language is unclear (for example, a tool request written by the app), reply in the app language.";
  s += '\n- Format answers in Markdown. Write maths with LaTeX between $ signs, e.g. $x^2 + 1$.';
  return s;
}

function model(profile, languageName) {
  return getGenerativeModel(service(), { model: MODEL, systemInstruction: systemInstruction(profile, languageName) });
}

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
  const chat = model(profile, languageName).startChat({
    history: history.filter((m) => m.text).map((m) => ({ role: m.user ? 'user' : 'model', parts: [{ text: m.text }] })),
  });
  const parts = [{ text: prompt }];
  if (attachment) parts.unshift(attachment);
  const result = await chat.sendMessageStream(parts);
  let text = '';
  for await (const chunk of result.stream) {
    if (signal?.aborted) break;
    text += chunk.text();
    onText?.(text);
  }
  return text;
}

/** One-shot answer (tools). */
export async function generate({ profile, languageName, prompt, attachment, onText, signal }) {
  return streamReply({ profile, languageName, history: [], prompt, attachment, onText, signal });
}

/** Friendly message for an error (same wording as the phone app). */
export function errorMessage(e) {
  const text = String(e?.message || e) + ' ' + String(e?.cause?.message || '');
  if (e?.notConfigured) return t('dg_not_configured');
  if (!navigator.onLine || /Failed to fetch|NetworkError|network|timeout/i.test(text)) return t('error_offline');
  if (/quota|429|RESOURCE_EXHAUSTED/i.test(text)) return t('error_busy');
  if (/API key|PERMISSION_DENIED|403|api-not-enabled|not been used in project/i.test(text)) return t('dg_not_configured');
  if (/SAFETY|blocked/i.test(text)) return t('error_blocked');
  return t('error_generic');
}
