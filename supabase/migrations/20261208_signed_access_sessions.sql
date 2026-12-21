-- Existing devices remain unbound until an operator assigns their known Minecraft UUID.
alter table public.device_access
    add column if not exists player_uuid uuid;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'device_access_player_uuid_required'
          and conrelid = 'public.device_access'::regclass
    ) then
        alter table public.device_access
            add constraint device_access_player_uuid_required
            check (player_uuid is not null) not valid;
    end if;
end
$$;

create index if not exists device_access_player_device_idx
    on public.device_access (player_uuid, device_hash)
    where player_uuid is not null;

comment on column public.device_access.player_uuid is
    'Preassigned Minecraft UUID bound to this allowlist device; null rows cannot authenticate.';
