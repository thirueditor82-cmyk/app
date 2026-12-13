// Runs the real function with fake Supabase and Gemini servers.
import { assert, assertEquals } from 'jsr:@std/assert@1';

Deno.test('ask-buddy: auth, rate limit, streaming', async () => {
  let geminiBody: any = null;
  let count = 0;
  const fake = Deno.serve({ port: 0, onListen() {} }, async (req) => {
    const url = new URL(req.url);
    if (url.pathname === '/auth/v1/user') {
      return req.headers.get('Authorization') === 'Bearer good'
        ? Response.json({ id: '00000000-0000-0000-0000-000000000001' }) : new Response('{}', { status: 401 });
    }
    if (url.pathname === '/rest/v1/rpc/bump_ai_usage') { count++; return Response.json(count <= 2); }
    if (url.pathname.includes(':streamGenerateContent')) {
      assertEquals(req.headers.get('x-goog-api-key'), 'test-key');
      geminiBody = await req.json();
      return new Response('data: {"candidates":[{"content":{"parts":[{"text":"Photosynthesis"}]}}]}\n\n', { headers: { 'Content-Type': 'text/event-stream' } });
    }
    return new Response('?', { status: 404 });
  });
  const base = `http://localhost:${fake.addr.port}`;
  Deno.env.set('SUPABASE_URL', base);
  Deno.env.set('GEMINI_BASE_URL', base);
  Deno.env.set('GEMINI_API_KEY', 'test-key');
  Deno.env.set('SUPABASE_SERVICE_ROLE_KEY', 'service');

  // Capture the handler that index.ts registers with Deno.serve.
  let handler: (req: Request) => Promise<Response> = async () => new Response();
  const realServe = Deno.serve;
  // deno-lint-ignore no-explicit-any
  (Deno as any).serve = (h: any) => { handler = h; return { finished: Promise.resolve(), shutdown() {} }; };
  await import('./index.ts');
  // deno-lint-ignore no-explicit-any
  (Deno as any).serve = realServe;

  const call = (auth: string, body: unknown) => handler(new Request('http://f/ask-buddy', {
    method: 'POST', headers: { Authorization: auth, 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  }));
  const msg = { profile: { name: 'Asha', level: 'Class 8', language: 'Hindi' }, contents: [{ role: 'user', parts: [{ text: 'What is photosynthesis?' }] }] };

  assertEquals((await call('Bearer bad', msg)).status, 401);
  const ok = await call('Bearer good', msg);
  assertEquals(ok.status, 200);
  assertEquals(await ok.text(), 'data: {"text":"Photosynthesis"}\n\ndata: [DONE]\n\n');
  assert(geminiBody.systemInstruction.parts[0].text.includes('- Level: Class 8'));
  assertEquals((await call('Bearer good', { contents: [] })).status, 400);
  assertEquals((await call('Bearer good', msg)).status, 429, 'third call is over the test limit of 2');
  await fake.shutdown();
});
