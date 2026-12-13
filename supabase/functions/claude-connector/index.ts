// claude-connector: Study Buddy as a remote MCP server ("custom connector") for Claude on
// claude.ai and the Claude phone apps. URL: https://<project>.supabase.co/functions/v1/claude-connector/<secret>
// The secret comes from Study Buddy (Settings → Claude) and is stored here only as a SHA-256.
// Stateless Streamable HTTP: every POST is answered with plain JSON.
import { INSTRUCTIONS, protocolVersion, runTool, toolList, ToolError } from './logic.ts';

const MAX_BODY = 512_000;
const MAX_PENDING = 200;
const CORS = { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': '*', 'Access-Control-Allow-Methods': 'POST, GET, OPTIONS' };

const env = (k: string) => Deno.env.get(k) ?? '';
const json = (status: number, body: unknown, headers: Record<string, string> = {}) =>
  new Response(body === null ? null : JSON.stringify(body), { status, headers: { ...CORS, 'Content-Type': 'application/json', ...headers } });

/** PostgREST call with the service role (this function checks the secret itself). */
async function db(path: string, init: RequestInit = {}): Promise<any> {
  const key = env('SUPABASE_SERVICE_ROLE_KEY');
  const res = await fetch(`${env('SUPABASE_URL')}/rest/v1/${path}`, {
    ...init,
    headers: { apikey: key, Authorization: `Bearer ${key}`, 'Content-Type': 'application/json', ...(init.headers ?? {}) },
  });
  if (!res.ok) throw new Error(`db ${res.status}`);
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

async function sha256(s: string): Promise<string> {
  const d = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** The account a connector secret belongs to, or null. */
async function userFor(secret: string): Promise<string | null> {
  if (!/^[0-9a-f]{48}$/.test(secret)) return null;
  const rows = await db(`claude_links?select=user_id&token_hash=eq.${await sha256(secret)}`);
  const uid = rows?.[0]?.user_id ?? null;
  if (uid) db(`claude_links?user_id=eq.${uid}`, { method: 'PATCH', body: JSON.stringify({ last_used_at: new Date().toISOString() }) }).catch(() => {});
  return uid;
}

/** Today (UTC). Dates in Study Buddy are plain calendar days. */
function today(): string { return new Date().toISOString().slice(0, 10); }

async function handle(msg: any, uid: string): Promise<any | null> {
  const { id, method, params } = msg ?? {};
  const reply = (result: unknown) => ({ jsonrpc: '2.0', id, result });
  const error = (code: number, message: string) => ({ jsonrpc: '2.0', id: id ?? null, error: { code, message } });
  if (id === undefined || id === null) return null; // a notification: nothing to answer
  switch (method) {
    case 'initialize':
      return reply({
        protocolVersion: protocolVersion(params?.protocolVersion),
        capabilities: { tools: { listChanged: false } },
        serverInfo: { name: 'study-buddy', title: 'Study Buddy', version: '1.0.0' },
        instructions: INSTRUCTIONS,
      });
    case 'ping': return reply({});
    case 'tools/list': return reply({ tools: toolList() });
    case 'tools/call': {
      const name = String(params?.name ?? '');
      try {
        const [backup, pending] = await Promise.all([
          db(`backups?select=data&user_id=eq.${uid}`),
          db(`claude_inbox?select=action,args,created_at&user_id=eq.${uid}&order=id`),
        ]);
        const r = runTool(name, params?.arguments ?? {}, backup?.[0]?.data ?? null, pending ?? [], today());
        if (r.inbox) {
          if ((pending ?? []).length >= MAX_PENDING) throw new ToolError('Too many changes are waiting. Ask the student to open Study Buddy first.');
          await db('claude_inbox', { method: 'POST', headers: { Prefer: 'return=minimal' }, body: JSON.stringify({ user_id: uid, ...r.inbox }) });
        }
        return reply({ content: [{ type: 'text', text: r.text }], isError: false });
      } catch (e) {
        const text = e instanceof ToolError ? e.message : 'Study Buddy could not do that right now. Please try again.';
        return reply({ content: [{ type: 'text', text }], isError: true });
      }
    }
    default: return error(-32601, `Method not found: ${method}`);
  }
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response(null, { headers: CORS });
  const secret = new URL(req.url).pathname.split('/').filter(Boolean).pop() ?? '';
  if (!env('SUPABASE_SERVICE_ROLE_KEY')) return json(500, { error: 'not_configured' });
  if (req.method !== 'POST') return json(405, { error: 'method_not_allowed' }, { Allow: 'POST' });
  if (Number(req.headers.get('content-length') ?? 0) > MAX_BODY) return json(413, { error: 'too_big' });
  let uid: string | null;
  try { uid = await userFor(secret); } catch { return json(503, { error: 'unavailable' }); }
  if (!uid) return json(404, { error: 'unknown_link' });

  let body: any;
  try { body = JSON.parse(await req.text()); } catch {
    return json(400, { jsonrpc: '2.0', id: null, error: { code: -32700, message: 'Parse error' } });
  }
  if (Array.isArray(body)) {
    const out = (await Promise.all(body.map((m) => handle(m, uid!)))).filter(Boolean);
    return out.length ? json(200, out) : new Response(null, { status: 202, headers: CORS });
  }
  const out = await handle(body, uid);
  return out ? json(200, out) : new Response(null, { status: 202, headers: CORS });
});
