-- Parent pairing: a student's phone shows a 6-digit code, the parent types it into the Study Buddy
-- Parent app, and from then on the parent gets an alert when one of the student's app limits runs out.
-- Only the alert ("YouTube limit reached, 30 min") is sent: no screen-time history.
-- Safe to run more than once.

-- Codes waiting to be typed in by a parent. One live code per student; it lasts 10 minutes.
create table if not exists public.pair_codes (
  code text primary key,
  student_id uuid not null unique references auth.users (id) on delete cascade,
  student_name text not null default '',
  expires_at timestamptz not null
);
alter table public.pair_codes enable row level security;
-- No policies: only the functions below touch this table.

-- Who is paired with whom. A student may have more than one parent.
create table if not exists public.parent_pairs (
  student_id uuid not null references auth.users (id) on delete cascade,
  parent_id uuid not null references auth.users (id) on delete cascade,
  student_name text not null default '',
  created_at timestamptz not null default now(),
  primary key (student_id, parent_id)
);
create index if not exists parent_pairs_parent on public.parent_pairs (parent_id);
alter table public.parent_pairs enable row level security;
drop policy if exists "pairs: read own" on public.parent_pairs;
create policy "pairs: read own" on public.parent_pairs for select to authenticated
  using (student_id = auth.uid() or parent_id = auth.uid());
-- Only the parent can end a pairing (the student can't remove their parent).
drop policy if exists "pairs: parent removes" on public.parent_pairs;
create policy "pairs: parent removes" on public.parent_pairs for delete to authenticated
  using (parent_id = auth.uid());

-- Wrong codes typed by a parent account, to stop guessing.
create table if not exists public.pair_attempts (
  parent_id uuid not null references auth.users (id) on delete cascade,
  at timestamptz not null default now()
);
create index if not exists pair_attempts_parent on public.pair_attempts (parent_id, at);
alter table public.pair_attempts enable row level security;

-- "Limit reached" alerts for parents. At most one per app per student per day.
create table if not exists public.parent_alerts (
  id bigserial primary key,
  parent_id uuid not null references auth.users (id) on delete cascade,
  student_id uuid not null references auth.users (id) on delete cascade,
  student_name text not null default '',
  app_label text not null,
  limit_minutes int not null,
  day date not null,
  created_at timestamptz not null default now(),
  unique (parent_id, student_id, app_label, day)
);
create index if not exists parent_alerts_parent on public.parent_alerts (parent_id, id);
alter table public.parent_alerts enable row level security;
drop policy if exists "alerts: parent reads" on public.parent_alerts;
create policy "alerts: parent reads" on public.parent_alerts for select to authenticated
  using (parent_id = auth.uid());
drop policy if exists "alerts: parent deletes" on public.parent_alerts;
create policy "alerts: parent deletes" on public.parent_alerts for delete to authenticated
  using (parent_id = auth.uid());

-- Student: make a new pairing code (replaces any earlier one) and return it.
create or replace function public.create_pair_code(name text)
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  uid uuid := auth.uid();
  new_code text;
begin
  if uid is null then raise exception 'sign_in_required'; end if;
  delete from public.pair_codes where student_id = uid or expires_at < now();
  loop
    -- 6 random digits from a secure source.
    new_code := lpad((('x' || encode(extensions.gen_random_bytes(4), 'hex'))::bit(32)::bigint % 1000000)::text, 6, '0');
    begin
      insert into public.pair_codes (code, student_id, student_name, expires_at)
      values (new_code, uid, left(coalesce(name, ''), 60), now() + interval '10 minutes');
      exit;
    exception when unique_violation then
      -- That code is in use by someone else right now: pick another.
    end;
  end loop;
  return new_code;
end;
$$;
revoke all on function public.create_pair_code(text) from public, anon;
grant execute on function public.create_pair_code(text) to authenticated;

-- Parent: type a code to pair. Returns the student's name, or null for a wrong or expired code.
-- At most 10 wrong codes an hour.
create or replace function public.claim_pair_code(pair_code text)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  uid uuid := auth.uid();
  rec public.pair_codes%rowtype;
begin
  if uid is null then raise exception 'sign_in_required'; end if;
  if (select count(*) from public.pair_attempts where parent_id = uid and at > now() - interval '1 hour') >= 10 then
    raise exception 'too_many_tries';
  end if;
  select * into rec from public.pair_codes where code = trim(pair_code) and expires_at > now();
  if rec.code is null then
    -- Returned, not raised: raising would also undo the attempt being counted.
    insert into public.pair_attempts (parent_id) values (uid);
    return null;
  end if;
  if rec.student_id = uid then raise exception 'own_code'; end if;
  insert into public.parent_pairs (student_id, parent_id, student_name)
  values (rec.student_id, uid, rec.student_name)
  on conflict (student_id, parent_id) do update set student_name = excluded.student_name;
  delete from public.pair_codes where code = rec.code;
  return rec.student_name;
end;
$$;
revoke all on function public.claim_pair_code(text) from public, anon;
grant execute on function public.claim_pair_code(text) to authenticated;

-- Student's phone: an app limit ran out. Tells every paired parent (once per app per day).
-- Returns how many parents were told.
create or replace function public.send_limit_alert(app text, minutes int, local_day date)
returns int
language plpgsql
security definer
set search_path = public
as $$
declare
  uid uuid := auth.uid();
  n int;
begin
  if uid is null then raise exception 'sign_in_required'; end if;
  insert into public.parent_alerts (parent_id, student_id, student_name, app_label, limit_minutes, day)
  select p.parent_id, uid, p.student_name, left(app, 80), greatest(minutes, 0), local_day
  from public.parent_pairs p where p.student_id = uid
  on conflict (parent_id, student_id, app_label, day) do nothing;
  get diagnostics n = row_count;
  return n;
end;
$$;
revoke all on function public.send_limit_alert(text, int, date) from public, anon;
grant execute on function public.send_limit_alert(text, int, date) to authenticated;
