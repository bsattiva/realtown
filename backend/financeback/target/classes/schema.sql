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

create table if not exists finance.accounts (
    id uuid primary key default gen_random_uuid(),
    bank_id text not null,
    owner_uuid uuid,
    account_type text not null,
    balance_units bigint not null default 0,
    allow_negative_balance boolean not null default false,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now(),
    constraint accounts_account_type_check check (account_type in ('user', 'central_bank', 'bank_reserve', 'system')),
    constraint accounts_balance_check check (allow_negative_balance = true or balance_units >= 0)
);

create unique index if not exists accounts_owner_unique_idx
    on finance.accounts (bank_id, owner_uuid, account_type)
    where owner_uuid is not null;

create unique index if not exists accounts_no_owner_unique_idx
    on finance.accounts (bank_id, account_type)
    where owner_uuid is null;

create index if not exists accounts_bank_id_idx
    on finance.accounts (bank_id);

create table if not exists finance.ledger_transactions (
    id uuid primary key default gen_random_uuid(),
    bank_id text not null,
    transaction_type text not null,
    status text not null default 'completed',
    created_by_user_uuid uuid,
    idempotency_key text,
    reason text not null,
    created_at timestamp with time zone not null default now(),
    completed_at timestamp with time zone,
    constraint ledger_transactions_status_check check (status in ('pending', 'completed', 'failed', 'reversed')),
    constraint ledger_transactions_reason_check check (length(trim(reason)) > 0)
);

alter table finance.ledger_transactions
    add column if not exists idempotency_key text;

create index if not exists ledger_transactions_bank_created_idx
    on finance.ledger_transactions (bank_id, created_at desc);

create unique index if not exists ledger_transactions_idempotency_key_idx
    on finance.ledger_transactions (bank_id, transaction_type, idempotency_key)
    where idempotency_key is not null;

create table if not exists finance.coin_ownership_events (
    id uuid primary key default gen_random_uuid(),
    coin_id uuid not null,
    transaction_id uuid references finance.ledger_transactions(id),
    from_owner_uuid uuid,
    to_owner_uuid uuid not null,
    created_at timestamp with time zone not null default now(),
    constraint coin_ownership_events_owner_change_check check (
        from_owner_uuid is null or from_owner_uuid <> to_owner_uuid
    )
);

create index if not exists coin_ownership_events_coin_idx
    on finance.coin_ownership_events (coin_id, created_at desc);

create index if not exists coin_ownership_events_transaction_idx
    on finance.coin_ownership_events (transaction_id);

do $$
begin
    if exists (
        select 1
        from pg_constraint
        where conname = 'coin_ownership_events_coin_id_fkey'
    ) then
        alter table finance.coin_ownership_events
            drop constraint coin_ownership_events_coin_id_fkey;
    end if;
end $$;

create table if not exists finance.cash_notes (
    id uuid primary key default gen_random_uuid(),
    bank_id text not null,
    account_id uuid not null references finance.accounts(id),
    code_hash text not null unique,
    amount_units bigint not null,
    remaining_units bigint not null,
    status text not null default 'active',
    created_from_transaction_id uuid references finance.ledger_transactions(id),
    spent_in_transaction_id uuid references finance.ledger_transactions(id),
    replaced_by_cash_note_id uuid references finance.cash_notes(id),
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now(),
    constraint cash_notes_amount_check check (amount_units > 0),
    constraint cash_notes_remaining_check check (remaining_units >= 0 and remaining_units <= amount_units),
    constraint cash_notes_status_check check (status in ('active', 'spent')),
    constraint cash_notes_spent_check check (
        (status = 'active' and remaining_units > 0 and spent_in_transaction_id is null)
        or (status = 'spent' and remaining_units = 0 and spent_in_transaction_id is not null)
    )
);

create index if not exists cash_notes_bank_status_idx
    on finance.cash_notes (bank_id, status);

create index if not exists cash_notes_account_idx
    on finance.cash_notes (account_id);

drop table if exists finance.cash_wallet_notes;


create table if not exists finance.cash_coins (
    id uuid primary key,
    cash_note_id uuid not null references finance.cash_notes(id),
    sector_id uuid not null references tile_coin_sectors(id),
    share_units bigint not null,
    status text not null default 'active',
    created_from_transaction_id uuid,
    moved_to_cash_transaction_id uuid references finance.ledger_transactions(id),
    moved_from_cash_transaction_id uuid references finance.ledger_transactions(id),
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null default now(),
    constraint cash_coins_share_units_check check (share_units > 0 and share_units <= 1000000),
    constraint cash_coins_status_check check (status in ('active'))
);

create index if not exists cash_coins_cash_note_idx
    on finance.cash_coins (cash_note_id);

create index if not exists cash_coins_sector_idx
    on finance.cash_coins (sector_id);

insert into finance.cash_coins (
    id, cash_note_id, sector_id, share_units, status,
    created_from_transaction_id, moved_to_cash_transaction_id,
    created_at, updated_at
)
select c.id,
       cn.id,
       c.sector_id,
       c.share_units,
       c.status,
       c.created_from_transaction_id,
       cn.created_from_transaction_id,
       c.created_at,
       now()
from finance.coins c
join finance.cash_notes cn on cn.id = c.owner_uuid
where c.status = 'active'
  and not exists (
      select 1
      from finance.cash_coins cc
      where cc.id = c.id
  );

delete from finance.coins c
using finance.cash_notes cn
where c.owner_uuid = cn.id
  and exists (
      select 1
      from finance.cash_coins cc
      where cc.id = c.id
  );

create table if not exists finance.ledger_entries (
    id uuid primary key default gen_random_uuid(),
    transaction_id uuid not null references finance.ledger_transactions(id),
    account_id uuid not null references finance.accounts(id),
    direction text not null,
    amount_units bigint not null,
    created_at timestamp with time zone not null default now(),
    constraint ledger_entries_direction_check check (direction in ('debit', 'credit')),
    constraint ledger_entries_amount_check check (amount_units > 0)
);

create index if not exists ledger_entries_transaction_idx
    on finance.ledger_entries (transaction_id);

create index if not exists ledger_entries_account_created_idx
    on finance.ledger_entries (account_id, created_at desc);
