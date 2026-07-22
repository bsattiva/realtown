create extension if not exists pgcrypto;

create schema if not exists finance;

alter table world_tiles add column if not exists uuid uuid;
update world_tiles set uuid = gen_random_uuid() where uuid is null;
alter table world_tiles alter column uuid set default gen_random_uuid();
alter table world_tiles alter column uuid set not null;

alter table world_tiles add column if not exists financed boolean;
update world_tiles set financed = false where financed is null;
alter table world_tiles alter column financed set default false;
alter table world_tiles alter column financed set not null;

create unique index if not exists world_tiles_id_uuid_key
    on world_tiles (id, uuid);

create unique index if not exists world_tiles_uuid_key
    on world_tiles (uuid);

create table if not exists tile_coin_sectors (
    id uuid primary key default gen_random_uuid(),
    tile_id bigint not null,
    tile_uuid uuid not null,
    coin_x integer not null,
    coin_z integer not null,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now(),
    constraint tile_coin_sectors_tile_id_uuid_fkey foreign key (tile_id, tile_uuid) references world_tiles(id, uuid),
    constraint tile_coin_sectors_coin_x_check check (coin_x >= 0 and coin_x < 120),
    constraint tile_coin_sectors_coin_z_check check (coin_z >= 0 and coin_z < 120),
    constraint tile_coin_sectors_tile_uuid_position_key unique (tile_uuid, coin_x, coin_z)
);

do $$
begin
    if not exists (
        select 1
        from pg_constraint
        where conname = 'tile_coin_sectors_tile_id_uuid_fkey'
    ) then
        alter table tile_coin_sectors
            add constraint tile_coin_sectors_tile_id_uuid_fkey
            foreign key (tile_id, tile_uuid) references world_tiles(id, uuid);
    end if;
end $$;

create or replace function enforce_tile_coin_sector_financed()
returns trigger
language plpgsql
as $$
begin
    if not exists (
        select 1
        from world_tiles
        where id = new.tile_id
          and uuid = new.tile_uuid
          and financed = true
    ) then
        raise exception 'Cannot issue coin sector for an unfinanced tile';
    end if;

    return new;
end;
$$;

drop trigger if exists tile_coin_sectors_financed_check on tile_coin_sectors;

create trigger tile_coin_sectors_financed_check
before insert or update of tile_id, tile_uuid
on tile_coin_sectors
for each row
execute function enforce_tile_coin_sector_financed();

create index if not exists tile_coin_sectors_tile_id_idx
    on tile_coin_sectors (tile_id);

create index if not exists tile_coin_sectors_tile_uuid_idx
    on tile_coin_sectors (tile_uuid);

create table if not exists finance.coins (
    id uuid primary key default gen_random_uuid(),
    sector_id uuid not null references tile_coin_sectors(id),
    owner_uuid uuid not null,
    share_units bigint not null,
    status text not null default 'active',
    created_from_transaction_id uuid,
    spent_in_transaction_id uuid,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now(),
    constraint coins_share_units_check check (share_units > 0 and share_units <= 1000000),
    constraint coins_status_check check (status in ('active', 'spent')),
    constraint coins_spent_transaction_check check (
        (status = 'active' and spent_in_transaction_id is null)
        or (status = 'spent' and spent_in_transaction_id is not null)
    )
);

create index if not exists coins_sector_id_idx
    on finance.coins (sector_id);

create index if not exists coins_owner_uuid_idx
    on finance.coins (owner_uuid);

create index if not exists coins_active_owner_idx
    on finance.coins (owner_uuid, sector_id)
    where status = 'active';

create index if not exists coins_active_sector_idx
    on finance.coins (sector_id)
    where status = 'active';

create table if not exists finance.emission_requests (
    id uuid primary key default gen_random_uuid(),
    amount bigint not null,
    status text not null default 'pending',
    requested_by_user_id bigint not null,
    requested_by_user_uuid uuid not null,
    requested_by_email text not null,
    cancel_token_hash text not null,
    requested_at timestamp with time zone not null default now(),
    execute_after timestamp with time zone not null,
    cancelled_at timestamp with time zone,
    executed_at timestamp with time zone,
    failed_at timestamp with time zone,
    failure_reason text,
    result jsonb not null default '{}'::jsonb,
    constraint emission_requests_amount_check check (amount > 0),
    constraint emission_requests_status_check check (status in ('pending', 'cancelled', 'executing', 'executed', 'failed'))
);

create index if not exists emission_requests_due_idx
    on finance.emission_requests (execute_after)
    where status = 'pending';

create index if not exists emission_requests_requested_by_idx
    on finance.emission_requests (requested_by_user_uuid, requested_at desc);
