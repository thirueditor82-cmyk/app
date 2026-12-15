// Tests the parent-pairing SQL in PGlite (Postgres in WebAssembly) with a stand-in auth schema.
// Run: npm i --no-save --no-package-lock --prefix supabase/tests @electric-sql/pglite && node supabase/tests/parent_pairing.test.mjs supabase/migrations/20261215000000_parent_pairing.sql
import { PGlite } from '@electric-sql/pglite'
import { pgcrypto } from '@electric-sql/pglite/contrib/pgcrypto'
import fs from 'node:fs'
const db = new PGlite({ extensions: { pgcrypto } })
await db.exec(`
create schema extensions; create extension pgcrypto schema extensions;
create schema auth; create table auth.users(id uuid primary key);
create role authenticated; create role anon;
create or replace function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('test.uid', true),'')::uuid $$;
insert into auth.users values ('00000000-0000-0000-0000-00000000000a'),('00000000-0000-0000-0000-00000000000b'),('00000000-0000-0000-0000-00000000000c');
`)
const sql = fs.readFileSync(process.argv[2], 'utf8')
await db.exec(sql); await db.exec(sql) // twice: must be re-runnable
const as = (u) => db.exec(`select set_config('test.uid','00000000-0000-0000-0000-00000000000${u}', false)`)
const one = async (q, p=[]) => Object.values((await db.query(q, p)).rows[0] ?? {})[0]
const err = async (q, p=[]) => { try { await db.query(q, p); return 'ok' } catch (e) { return e.message } }
let ok = 0, bad = 0; const check = (name, cond) => { cond ? ok++ : bad++; console.log(cond ? 'PASS' : 'FAIL', name) }

await as('a'); const code = await one(`select public.create_pair_code('Thiru')`)
check('code is 6 digits', /^\d{6}$/.test(code))
const code2 = await one(`select public.create_pair_code('Thiru')`)
check('new code replaces old', (await one(`select count(*)::int from pair_codes`)) === 1)
check('student cannot claim own code', (await err(`select public.claim_pair_code($1)`, [code2])).includes('own_code'))
check('alert with no parent tells nobody', (await one(`select public.send_limit_alert('YouTube', 30, '2026-12-15')`)) === 0)
await as('b')
check('old code is wrong', (await one(`select public.claim_pair_code($1)`, [code])) === null)
check('parent pairs with code', (await one(`select public.claim_pair_code($1)`, [' ' + code2 + ' '])) === 'Thiru')
check('code used up', (await one(`select public.claim_pair_code($1)`, [code2])) === null)
await as('a')
check('alert reaches parent', (await one(`select public.send_limit_alert('YouTube', 30, '2026-12-15')`)) === 1)
check('same app same day only once', (await one(`select public.send_limit_alert('YouTube', 30, '2026-12-15')`)) === 0)
check('other app alerts', (await one(`select public.send_limit_alert('Instagram', 20, '2026-12-15')`)) === 1)
await as('c')
for (let i = 0; i < 10; i++) await err(`select public.claim_pair_code('000000')`)
check('guessing is limited', (await err(`select public.claim_pair_code('111111')`)).includes('too_many_tries'))
await db.exec(`update pair_codes set expires_at = now() - interval '1 minute'`)
check('alerts stored', (await one(`select count(*)::int from parent_alerts where parent_id='00000000-0000-0000-0000-00000000000b'`)) === 2)
await as('a'); const c3 = await one(`select public.create_pair_code('T')`)
await db.exec(`update pair_codes set expires_at = now() - interval '1 minute'`)
await as('b'); check('expired code refused', (await one(`select public.claim_pair_code($1)`, [c3])) === null)
console.log(`${ok} passed, ${bad} failed`); process.exit(bad ? 1 : 0)
