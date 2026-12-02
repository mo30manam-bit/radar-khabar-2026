-- Radar Khabar private member messaging
-- Run once in Supabase SQL Editor. Never put a Supabase secret/service_role key in the website.

create extension if not exists pgcrypto;
create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null default 'کاربر',
  is_admin boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.message_threads (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  subject text not null default 'گفت‌وگوی خصوصی',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.private_messages (
  id uuid primary key default gen_random_uuid(),
  thread_id uuid not null references public.message_threads(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(trim(body)) between 1 and 8000),
  created_at timestamptz not null default now()
);

create index if not exists message_threads_owner_updated_idx
  on public.message_threads(owner_id, updated_at desc);
create index if not exists private_messages_thread_created_idx
  on public.private_messages(thread_id, created_at);

create or replace function public.handle_new_radar_user()
returns trigger language plpgsql security definer set search_path = ''
as $$
begin
  insert into public.profiles (id, display_name)
  values (
    new.id,
    coalesce(nullif(new.raw_user_meta_data ->> 'display_name', ''), split_part(coalesce(new.email, 'کاربر'), '@', 1))
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_radar on auth.users;
create trigger on_auth_user_created_radar
  after insert on auth.users
  for each row execute procedure public.handle_new_radar_user();

create or replace function private.is_admin()
returns boolean language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = (select auth.uid()) and p.is_admin = true
  );
$$;

revoke all on function private.is_admin() from public, anon;
grant execute on function private.is_admin() to authenticated;
revoke all on function public.handle_new_radar_user() from public, anon, authenticated;

alter table public.profiles enable row level security;
alter table public.message_threads enable row level security;
alter table public.private_messages enable row level security;

drop policy if exists "profile_read_self" on public.profiles;
create policy "profile_read_self" on public.profiles
  for select to authenticated using (id = (select auth.uid()));

drop policy if exists "thread_read_owner_or_admin" on public.message_threads;
create policy "thread_read_owner_or_admin" on public.message_threads
  for select to authenticated
  using (owner_id = (select auth.uid()) or (select private.is_admin()));

drop policy if exists "thread_create_for_self" on public.message_threads;
create policy "thread_create_for_self" on public.message_threads
  for insert to authenticated with check (owner_id = (select auth.uid()));

drop policy if exists "message_read_owner_or_admin" on public.private_messages;
create policy "message_read_owner_or_admin" on public.private_messages
  for select to authenticated
  using (
    exists (
      select 1 from public.message_threads t
      where t.id = thread_id
        and (t.owner_id = (select auth.uid()) or (select private.is_admin()))
    )
  );

drop policy if exists "message_send_in_own_thread_or_admin_reply" on public.private_messages;
create policy "message_send_in_own_thread_or_admin_reply" on public.private_messages
  for insert to authenticated
  with check (
    sender_id = (select auth.uid())
    and exists (
      select 1 from public.message_threads t
      where t.id = thread_id
        and (t.owner_id = (select auth.uid()) or (select private.is_admin()))
    )
  );

revoke all on table public.profiles, public.message_threads, public.private_messages from anon, authenticated;
grant select on table public.profiles to authenticated;
grant select, insert on table public.message_threads to authenticated;
grant select, insert on table public.private_messages to authenticated;
