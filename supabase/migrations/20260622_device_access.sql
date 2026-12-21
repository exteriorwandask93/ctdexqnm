create extension if not exists pgcrypto;

create table if not exists public.device_access (
    id uuid primary key default gen_random_uuid(),
    device_hash text not null unique,
    label text,
    is_active boolean not null default true,
    expires_at timestamptz,
    last_seen_at timestamptz,
    last_seen_version text,
    last_seen_platform text,
    created_at timestamptz not null default timezone('utc', now())
);

alter table public.device_access enable row level security;

revoke all on public.device_access from anon, authenticated;

comment on table public.device_access is 'Remote allowlist for Furrynix Client devices.';
