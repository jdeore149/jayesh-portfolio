-- Run this SQL in your Supabase Project -> SQL Editor
create table if not exists public.inquiries (
  id bigint generated always as identity primary key,
  name text not null,
  email text not null,
  subject text not null default 'Portfolio Inquiry',
  message text not null,
  created_at timestamptz not null default now()
);

create index if not exists idx_inquiries_created_at
  on public.inquiries (created_at desc);

alter table public.inquiries enable row level security;

grant usage on schema public to anon, authenticated;
grant insert on table public.inquiries to anon, authenticated;

-- Allow inserts when using the Supabase publishable/anon key from the Java backend
drop policy if exists "Allow insert inquiries" on public.inquiries;
create policy "Allow insert inquiries"
  on public.inquiries
  for insert
  to anon, authenticated
  with check (true);
