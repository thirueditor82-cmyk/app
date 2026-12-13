// Pure helpers for the ask-buddy function (no Deno or network APIs, so they are easy to test).
import { STUDY_BUDDY } from './prompt.ts';

export type Part = { text: string } | { inlineData: { mimeType: string; data: string } };
export type Content = { role: 'user' | 'model'; parts: Part[] };
export type Profile = { name?: string; level?: string; language?: string };

/** Same wording as SystemPrompt.withProfile on Android, so both apps get the same Buddy. */
export function systemInstruction(p: Profile = {}): string {
  const clip = (s: unknown, n: number) => String(s ?? '').replace(/\s+/g, ' ').trim().slice(0, n);
  const name = clip(p.name, 40);
  const level = clip(p.level, 40);
  const language = clip(p.language, 20) || 'English';
  let s = STUDY_BUDDY + '\n\nLEARNER PROFILE (from the app)';
  if (name) s += '\n- Name: ' + name;
  if (level) s += '\n- Level: ' + level;
  s += '\n- App language: ' + language;
  s += "\n- When the learner's message language is unclear (for example, a tool request written by the app), reply in the app language.";
  s += '\n- Format answers in Markdown. Write maths with LaTeX between $ signs, e.g. $x^2 + 1$.';
  return s;
}

const MIME = /^(image\/(png|jpeg|webp|heic|heif)|application\/pdf)$/;
export const MAX_TEXT = 60_000;
export const MAX_FILE_B64 = 21_000_000; // ~15 MB file

/**
 * Checks the conversation from the app and makes it valid for Gemini:
 * known roles and part types only, alternating turns that start and end with the learner.
 * Throws Error('bad_request') if nothing usable is left.
 */
export function cleanContents(input: unknown): Content[] {
  if (!Array.isArray(input) || input.length === 0 || input.length > 200) throw new Error('bad_request');
  const out: Content[] = [];
  for (const c of input) {
    const role = c?.role === 'model' ? 'model' : c?.role === 'user' ? 'user' : null;
    if (!role || !Array.isArray(c.parts)) continue;
    const parts: Part[] = [];
    for (const p of c.parts) {
      if (typeof p?.text === 'string' && p.text.trim()) parts.push({ text: p.text.slice(0, MAX_TEXT) });
      else if (role === 'user' && p?.inlineData && MIME.test(p.inlineData.mimeType) &&
        typeof p.inlineData.data === 'string' && p.inlineData.data.length <= MAX_FILE_B64) {
        parts.push({ inlineData: { mimeType: p.inlineData.mimeType, data: p.inlineData.data } });
      }
    }
    if (!parts.length) continue;
    const last = out[out.length - 1];
    if (last && last.role === role) last.parts.push(...parts);
    else out.push({ role, parts });
  }
  while (out.length && out[0].role !== 'user') out.shift();
  if (!out.length || out[out.length - 1].role !== 'user') throw new Error('bad_request');
  return out;
}

/** Text from one Gemini streaming chunk, or an error code when the answer was blocked. */
export function readChunk(json: any): { text?: string; error?: string } {
  if (json?.promptFeedback?.blockReason) return { error: 'blocked' };
  const cand = json?.candidates?.[0];
  if (cand?.finishReason && ['SAFETY', 'PROHIBITED_CONTENT', 'BLOCKLIST', 'SPII'].includes(cand.finishReason)) return { error: 'blocked' };
  const text = (cand?.content?.parts ?? []).map((p: any) => (typeof p?.text === 'string' && !p.thought ? p.text : '')).join('');
  return text ? { text } : {};
}

/** Gemini HTTP error → the short code the apps show a friendly message for. */
export function errorCode(status: number): { status: number; error: string } {
  if (status === 429) return { status: 429, error: 'busy' };
  if (status === 400) return { status: 400, error: 'bad_request' };
  if (status === 401 || status === 403) return { status: 500, error: 'not_configured' };
  return { status: 502, error: 'generic' };
}

/**
 * Turns Gemini's SSE stream into Study Buddy's simpler one:
 *   data: {"text":"..."}  …  data: {"error":"blocked"}  …  data: [DONE]
 */
export function toBuddyStream(gemini: ReadableStream<Uint8Array>): ReadableStream<Uint8Array> {
  const enc = new TextEncoder();
  const dec = new TextDecoder();
  let buf = '';
  const send = (c: TransformStreamDefaultController<Uint8Array>, obj: unknown) =>
    c.enqueue(enc.encode('data: ' + JSON.stringify(obj) + '\n\n'));
  const handle = (line: string, c: TransformStreamDefaultController<Uint8Array>) => {
    if (!line.startsWith('data:')) return;
    const raw = line.slice(5).trim();
    if (!raw) return;
    try {
      const r = readChunk(JSON.parse(raw));
      if (r.error) send(c, { error: r.error });
      else if (r.text) send(c, { text: r.text });
    } catch { /* ignore keep-alives / partial lines */ }
  };
  return gemini.pipeThrough(new TransformStream<Uint8Array, Uint8Array>({
    transform(chunk, c) {
      buf += dec.decode(chunk, { stream: true });
      let i;
      while ((i = buf.indexOf('\n')) >= 0) { handle(buf.slice(0, i).replace(/\r$/, ''), c); buf = buf.slice(i + 1); }
    },
    flush(c) {
      if (buf) handle(buf, c);
      c.enqueue(enc.encode('data: [DONE]\n\n'));
    },
  }));
}
