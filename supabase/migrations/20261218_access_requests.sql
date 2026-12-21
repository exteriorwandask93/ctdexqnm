-- In-mod access requests (0.1.5). Additive: existing rows keep working and stay keyed by device_hash.
--
-- status is the single readable state of an allowlist row:
--   pending  - submitted from the access screen, waiting for the operator; can never authenticate
--   active   - allowed (still subject to expires_at)
--   revoked  - explicitly switched off by the operator
-- is_active stays the switch every function reads, and a trigger keeps the two columns in step, so older
-- operator SQL (`set is_active = false`) and older function deployments keep their exact meaning.

alter table public.device_access
    add column if not exists status text not null default 'active',
    add column if not exists requested_username text,
    add column if not exists requested_at timestamptz,
    add column if not exists request_ip_hash text;

-- Rows switched off before this migration were revoked by hand.
update public.device_access
set status = 'revoked'
where is_active = false
  and status = 'active';

create or replace function public.device_access_sync_status()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if tg_op = 'INSERT' then
        -- Legacy inserts that only pass is_active = false mean "revoked".
        if new.status = 'active' and new.is_active = false then
            new.status := 'revoked';
        end if;
    elsif new.status is not distinct from old.status
        and new.is_active is distinct from old.is_active then
        -- Legacy updates that only flip is_active.
        new.status := case when new.is_active then 'active' else 'revoked' end;
    end if;
    -- status wins whenever both were written; a pending or revoked row is never active.
    new.is_active := (new.status = 'active');
    return new;
end;
$$;

revoke all on function public.device_access_sync_status() from public, anon, authenticated;

drop trigger if exists device_access_sync_status on public.device_access;
create trigger device_access_sync_status
    before insert or update on public.device_access
    for each row execute function public.device_access_sync_status();

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'device_access_status_valid'
          and conrelid = 'public.device_access'::regclass
    ) then
        alter table public.device_access
            add constraint device_access_status_valid
            check (status in ('pending', 'active', 'revoked'));
    end if;
    if not exists (
        select 1 from pg_constraint
        where conname = 'device_access_status_matches_active'
          and conrelid = 'public.device_access'::regclass
    ) then
        alter table public.device_access
            add constraint device_access_status_matches_active
            check (is_active = (status = 'active'));
    end if;
    if not exists (
        select 1 from pg_constraint
        where conname = 'device_access_request_username_valid'
          and conrelid = 'public.device_access'::regclass
    ) then
        alter table public.device_access
            add constraint device_access_request_username_valid
            check (requested_username is null or requested_username ~ '^[A-Za-z0-9_]{1,16}$');
    end if;
end
$$;

-- Operator queue and the rate-limit counts in verify-access.
create index if not exists device_access_pending_idx
    on public.device_access (requested_at desc)
    where status = 'pending';

create index if not exists device_access_requested_at_idx
    on public.device_access (requested_at)
    where requested_at is not null;

comment on column public.device_access.status is
    'pending = in-mod request awaiting approval, active = allowed, revoked = switched off. Kept in step with is_active by trigger.';
comment on column public.device_access.requested_username is
    'Minecraft username the client reported when it requested access; informational only, never used for authentication.';
comment on column public.device_access.requested_at is
    'When the in-mod access request was submitted; null for rows the operator added by hand.';
comment on column public.device_access.request_ip_hash is
    'Keyed hash of the requesting address, used only to rate limit access requests.';
