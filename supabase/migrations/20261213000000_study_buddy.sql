-- Study Buddy on Supabase. Safe to run more than once.

-- Cloud backup: one snapshot of study data per signed-in learner (not for guest/anonymous users).
-- Never contains Focus Guard / app-usage data: the apps leave it out.
create table if not exists public.backups (
  user_id    uuid primary key default auth.uid() references auth.users (id) on delete cascade,
  data       jsonb not null,
  device     text,
  updated_at timestamptz not null default now()
);
alter table public.backups enable row level security;

drop policy if exists "own backup: read"   on public.backups;
drop policy if exists "own backup: insert" on public.backups;
drop policy if exists "own backup: update" on public.backups;
drop policy if exists "own backup: delete" on public.backups;
create policy "own backup: read"   on public.backups for select to authenticated
  using ((select auth.uid()) = user_id);
create policy "own backup: insert" on public.backups for insert to authenticated
  with check ((select auth.uid()) = user_id and coalesce((select auth.jwt() ->> 'is_anonymous')::boolean, false) = false);
create policy "own backup: update" on public.backups for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id and coalesce((select auth.jwt() ->> 'is_anonymous')::boolean, false) = false);
create policy "own backup: delete" on public.backups for delete to authenticated
  using ((select auth.uid()) = user_id);

-- Daily request counter for Buddy (protects the Gemini key from abuse). Only the server function uses it.
create table if not exists public.ai_usage (
  user_id uuid not null references auth.users (id) on delete cascade,
  day     date not null default current_date,
  count   integer not null default 0,
  primary key (user_id, day)
);
alter table public.ai_usage enable row level security;  -- no policies: apps can't read or write it

create or replace function public.bump_ai_usage(uid uuid, lim integer)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare n integer;
begin
  insert into public.ai_usage as u (user_id, day, count) values (uid, current_date, 1)
  on conflict (user_id, day) do update set count = u.count + 1
  returning u.count into n;
  delete from public.ai_usage where day < current_date - 7;
  return n <= lim;
end;
$$;
revoke all on function public.bump_ai_usage(uuid, integer) from public, anon, authenticated;
grant execute on function public.bump_ai_usage(uuid, integer) to service_role;

-- Public bucket for the app downloads (APK, Claude extension). Only CI (service role) uploads.
insert into storage.buckets (id, name, public)
values ('downloads', 'downloads', true)
on conflict (id) do update set public = true;
