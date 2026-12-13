// Runs the real function against a fake PostgREST.
import { assert, assertEquals } from 'jsr:@std/assert@1';

const SECRET = 'ab'.repeat(24);
async function sha(s: string) {
  const d = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

Deno.test('claude-connector: MCP handshake, reads, writes, bad links', async () => {
  const hash = await sha(SECRET);
  const inbox: any[] = [];
  const fake = Deno.serve({ port: 0, onListen() {} }, async (req) => {
    const u = new URL(req.url);
    assertEquals(req.headers.get('apikey'), 'service');
    if (u.pathname === '/rest/v1/claude_links' && req.method === 'GET') {
      return Response.json(u.searchParams.get('token_hash') === `eq.${hash}` ? [{ user_id: 'u1' }] : []);
    }
    if (u.pathname === '/rest/v1/claude_links') { await req.text(); return new Response(null, { status: 204 }); }
    if (u.pathname === '/rest/v1/backups') {
      assertEquals(u.searchParams.get('user_id'), 'eq.u1');
      return Response.json([{ data: { version: 1, savedAt: '2026-12-13T09:00:00Z', profile: { name: 'Asha', level: 'Class 8' }, settings: {}, decks: [], exams: [], plan: [], conversations: [] } }]);
    }
    if (u.pathname === '/rest/v1/claude_inbox' && req.method === 'GET') return Response.json(inbox);
    if (u.pathname === '/rest/v1/claude_inbox' && req.method === 'POST') { inbox.push(await req.json()); return new Response(null, { status: 201 }); }
    return new Response('?', { status: 404 });
  });
  Deno.env.set('SUPABASE_URL', `http://localhost:${fake.addr.port}`);
  Deno.env.set('SUPABASE_SERVICE_ROLE_KEY', 'service');
  let handler: (r: Request) => Promise<Response> = async () => new Response();
  const real = Deno.serve;
  // deno-lint-ignore no-explicit-any
  (Deno as any).serve = (h: any) => { handler = h; return { finished: Promise.resolve(), shutdown() {} }; };
  await import('./index.ts');
  // deno-lint-ignore no-explicit-any
  (Deno as any).serve = real;

  const post = (secret: string, body: unknown) => handler(new Request(`http://f/functions/v1/claude-connector/${secret}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json, text/event-stream' }, body: JSON.stringify(body),
  }));

  assertEquals((await post('cd'.repeat(24), { jsonrpc: '2.0', id: 1, method: 'initialize', params: {} })).status, 404);
  assertEquals((await post('not-a-secret', { jsonrpc: '2.0', id: 1, method: 'initialize' })).status, 404);
  assertEquals((await handler(new Request(`http://f/claude-connector/${SECRET}`))).status, 405);

  const init = await (await post(SECRET, { jsonrpc: '2.0', id: 1, method: 'initialize', params: { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'claude', version: '1' } } })).json();
  assertEquals(init.result.serverInfo.name, 'study-buddy');
  assertEquals(init.result.protocolVersion, '2025-06-18');
  assertEquals((await post(SECRET, { jsonrpc: '2.0', method: 'notifications/initialized' })).status, 202);
  const list = await (await post(SECRET, { jsonrpc: '2.0', id: 2, method: 'tools/list' })).json();
  assertEquals(list.result.tools.length, 10);

  const overview = await (await post(SECRET, { jsonrpc: '2.0', id: 3, method: 'tools/call', params: { name: 'get_study_overview', arguments: {} } })).json();
  assert(overview.result.content[0].text.includes('Name: Asha'));

  const add = await (await post(SECRET, { jsonrpc: '2.0', id: 4, method: 'tools/call', params: { name: 'add_exam', arguments: { subject: 'Science', date: '2099-01-20' } } })).json();
  assertEquals(add.result.isError, false);
  assertEquals(inbox, [{ user_id: 'u1', action: 'add_exam', args: { subject: 'Science', date: '2099-01-20' } }]);

  const bad = await (await post(SECRET, { jsonrpc: '2.0', id: 5, method: 'tools/call', params: { name: 'add_exam', arguments: { subject: 'X', date: 'soon' } } })).json();
  assertEquals(bad.result.isError, true);
  const unknown = await (await post(SECRET, { jsonrpc: '2.0', id: 6, method: 'nope' })).json();
  assertEquals(unknown.error.code, -32601);
  const batch = await (await post(SECRET, [{ jsonrpc: '2.0', id: 7, method: 'ping' }, { jsonrpc: '2.0', method: 'notifications/x' }])).json();
  assertEquals(batch, [{ jsonrpc: '2.0', id: 7, result: {} }]);
  await fake.shutdown();
});
