import { assert, assertEquals, assertThrows } from 'jsr:@std/assert@1';
import { cleanContents, errorCode, readChunk, systemInstruction, toBuddyStream } from './logic.ts';

Deno.test('system instruction adds the learner profile like the Android app', () => {
  const s = systemInstruction({ name: 'Asha', level: 'Creator', language: 'Tamil' });
  assert(s.startsWith('You are Study Buddy'));
  assert(s.includes('- Name: Asha\n- Level: Creator\n- App language: Tamil'));
  assert(!systemInstruction({}).includes('- Name:'));
});

Deno.test('contents are merged, trimmed to user→model→user, unknown parts dropped', () => {
  const c = cleanContents([
    { role: 'model', parts: [{ text: 'hi' }] },
    { role: 'user', parts: [{ text: 'a' }] },
    { role: 'user', parts: [{ text: 'b' }, { inlineData: { mimeType: 'image/jpeg', data: 'AAAA' } }, { inlineData: { mimeType: 'text/html', data: 'x' } }] },
    { role: 'system', parts: [{ text: 'ignore me' }] },
    { role: 'model', parts: [{ text: 'answer' }] },
    { role: 'user', parts: [{ text: 'next' }] },
  ]);
  assertEquals(c.map((x) => x.role), ['user', 'model', 'user']);
  assertEquals(c[0].parts.length, 3);
  assertThrows(() => cleanContents([{ role: 'user', parts: [{ text: 'q' }] }, { role: 'model', parts: [{ text: 'a' }] }]));
  assertThrows(() => cleanContents('nope'));
});

Deno.test('chunks and errors', () => {
  assertEquals(readChunk({ candidates: [{ content: { parts: [{ text: 'Hel' }, { text: 'lo' }] } }] }), { text: 'Hello' });
  assertEquals(readChunk({ promptFeedback: { blockReason: 'SAFETY' } }), { error: 'blocked' });
  assertEquals(readChunk({ candidates: [{ finishReason: 'SAFETY' }] }), { error: 'blocked' });
  assertEquals(errorCode(429).error, 'busy');
});

Deno.test('Gemini SSE becomes Buddy SSE, even when split mid-line', async () => {
  const src = 'data: {"candidates":[{"content":{"parts":[{"text":"Hi "}]}}]}\r\n\r\ndata: {"candidates":[{"content":{"parts":[{"text":"there"}]}}]}\n\n';
  const enc = new TextEncoder();
  const input = new ReadableStream<Uint8Array>({ start(c) { c.enqueue(enc.encode(src.slice(0, 30))); c.enqueue(enc.encode(src.slice(30))); c.close(); } });
  const out = await new Response(toBuddyStream(input)).text();
  assertEquals(out, 'data: {"text":"Hi "}\n\ndata: {"text":"there"}\n\ndata: [DONE]\n\n');
});
