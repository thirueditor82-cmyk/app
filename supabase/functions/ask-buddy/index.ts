// ask-buddy: Study Buddy's only way to reach Gemini.
// The Gemini API key lives in this function's secrets (GEMINI_API_KEY), never in the apps.
// Every request must come from a signed-in user (a guest/anonymous account is fine) and is
// counted against a daily limit so the key can't be abused.
import { cleanContents, errorCode, systemInstruction, toBuddyStream } from './logic.ts';

const MODEL = 'gemini-2.5-flash';
const GEMINI_BASE = Deno.env.get('GEMINI_BASE_URL') ?? 'https://generativelanguage.googleapis.com'; // overridable for tests
const GEMINI = `${GEMINI_BASE}/v1beta/models/${MODEL}:streamGenerateContent?alt=sse`;
const DAILY_LIMIT = Number(Deno.env.get('BUDDY_DAILY_LIMIT') ?? '300');
const MAX_BODY = 24_000_000;

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, apikey, content-type, x-client-info',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
};
const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { ...CORS, 'Content-Type': 'application/json' } });

async function currentUser(req: Request): Promise<{ id: string } | null> {
  const auth = req.headers.get('Authorization') ?? '';
  if (!auth.startsWith('Bearer ')) return null;
  const res = await fetch(`${Deno.env.get('SUPABASE_URL')}/auth/v1/user`, {
    headers: { Authorization: auth, apikey: Deno.env.get('SUPABASE_ANON_KEY') ?? '' },
  });
  if (!res.ok) return null;
  const user = await res.json();
  return user?.id ? { id: user.id } : null;
}

async function withinLimit(uid: string): Promise<boolean> {
  const key = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const res = await fetch(`${Deno.env.get('SUPABASE_URL')}/rest/v1/rpc/bump_ai_usage`, {
    method: 'POST',
    headers: { apikey: key, Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ uid, lim: DAILY_LIMIT }),
  });
  if (!res.ok) { console.error('rate limit check failed', res.status, await res.text()); return true; }
  return (await res.json()) === true;
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });
  if (req.method !== 'POST') return json(405, { error: 'bad_request' });

  const key = Deno.env.get('GEMINI_API_KEY');
  if (!key) return json(500, { error: 'not_configured' });

  const user = await currentUser(req);
  if (!user) return json(401, { error: 'signed_out' });
  if (Number(req.headers.get('content-length') ?? '0') > MAX_BODY) return json(413, { error: 'too_big' });
  if (!(await withinLimit(user.id))) return json(429, { error: 'limit' });

  let body: any;
  let contents;
  try {
    body = await req.json();
    contents = cleanContents(body?.contents);
  } catch {
    return json(400, { error: 'bad_request' });
  }

  const gemini = await fetch(GEMINI, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: systemInstruction(body?.profile) }] },
      contents,
      generationConfig: {
        temperature: body?.json ? 0.4 : 0.7,
        ...(body?.json ? { responseMimeType: 'application/json' } : {}),
      },
    }),
  });
  if (!gemini.ok || !gemini.body) {
    console.error('gemini error', gemini.status, (await gemini.text()).slice(0, 500));
    const e = errorCode(gemini.status);
    return json(e.status, { error: e.error });
  }
  return new Response(toBuddyStream(gemini.body), {
    headers: { ...CORS, 'Content-Type': 'text/event-stream; charset=utf-8', 'Cache-Control': 'no-cache' },
  });
});
