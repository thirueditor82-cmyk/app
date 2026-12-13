-- Claude on the phone: Study Buddy as a custom connector in Claude (claude.ai and the Claude apps).
-- Claude reads the account's latest backup; changes it makes wait in claude_inbox until the
-- Study Buddy app is opened and applies them. Safe to run more than once.

-- One private connector link per account. Only a SHA-256 of the secret is stored.
create table if not exists public.claude_links (
  user_id uuid primary key references auth.users (id) on delete cascade,
  token_hash text not null unique,
  created_at timestamptz not null default now(),
  last_used_at timestamptz
);
alter table public.claude_links enable row level security;
drop policy if exists "own claude link: read" on public.claude_links;
create policy "own claude link: read" on public.claude_links for select to authenticated
  using (user_id = auth.uid());
drop policy if exists "own claude link: delete" on public.claude_links;
create policy "own claude link: delete" on public.claude_links for delete to authenticated
  using (user_id = auth.uid());

-- Makes (or replaces) the account's connector link and returns the secret once.
-- Only real accounts (not guests) can have one.
create or replace function public.create_claude_link()
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  uid uuid := auth.uid();
  secret text;
begin
  if uid is null or coalesce((auth.jwt() ->> 'is_anonymous')::boolean, false) then
    raise exception 'sign_in_required';
  end if;
  secret := encode(extensions.gen_random_bytes(24), 'hex');
  insert into public.claude_links (user_id, token_hash) values (uid, encode(extensions.digest(secret, 'sha256'), 'hex'))
  on conflict (user_id) do update set token_hash = excluded.token_hash, created_at = now(), last_used_at = null;
  return secret;
end;
$$;
revoke all on function public.create_claude_link() from public, anon;
grant execute on function public.create_claude_link() to authenticated;

-- Changes Claude asked for (add exam, flashcards, ...), applied by the app, then deleted.
create table if not exists public.claude_inbox (
  id bigserial primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  action text not null,
  args jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists claude_inbox_user on public.claude_inbox (user_id, id);
alter table public.claude_inbox enable row level security;
drop policy if exists "own inbox: read" on public.claude_inbox;
create policy "own inbox: read" on public.claude_inbox for select to authenticated
  using (user_id = auth.uid());
drop policy if exists "own inbox: delete" on public.claude_inbox;
create policy "own inbox: delete" on public.claude_inbox for delete to authenticated
  using (user_id = auth.uid());
-- No insert policy: only the claude-connector function (service role) adds rows.
