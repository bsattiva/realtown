create extension if not exists pgcrypto;

create table if not exists tile_layouts (
    id bigserial primary key,
    uuid uuid not null default gen_random_uuid(),
    schema_version integer not null,
    name text not null,
    layout jsonb not null,
    author_id integer,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now()
);

create unique index if not exists tile_layouts_uuid_key on tile_layouts (uuid);
create unique index if not exists tile_layouts_name_key on tile_layouts (name);

create table if not exists world_tiles (
    id bigserial primary key,
    uuid uuid not null default gen_random_uuid(),
    coord_x integer not null,
    coord_z integer not null,
    layout_id bigint not null references tile_layouts(id),
    rotation_degrees integer not null default 0,
    name text,
    user_id integer,
    status text not null default 'draft',
    variant jsonb not null default '{}'::jsonb,
    financed boolean not null default false,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now()
);

create unique index if not exists world_tiles_uuid_key on world_tiles (uuid);
create unique index if not exists world_tiles_coord_key on world_tiles (coord_x, coord_z);
create unique index if not exists world_tiles_id_uuid_key on world_tiles (id, uuid);

create table if not exists buildings (
    id bigserial primary key,
    uuid uuid not null default gen_random_uuid(),
    tile_id bigint not null references world_tiles(id),
    model_key text not null,
    house_number integer,
    name text,
    owner_user_id integer,
    occupancy_type integer not null default 1,
    position_x numeric(8, 2) not null default 0,
    position_z numeric(8, 2) not null default 0,
    rotation_degrees integer not null default 0,
    variant jsonb not null default '{}'::jsonb,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now()
);

create unique index if not exists buildings_uuid_key on buildings (uuid);
create index if not exists buildings_tile_id_idx on buildings (tile_id);

create table if not exists building_units (
    id bigserial primary key,
    uuid uuid not null default gen_random_uuid(),
    building_id bigint not null references buildings(id),
    unit_number integer,
    name text,
    owner_user_id integer,
    occupancy_type integer not null default 1,
    variant jsonb not null default '{}'::jsonb,
    created_at timestamp with time zone not null default now(),
    updated_at timestamp with time zone not null default now()
);

create unique index if not exists building_units_uuid_key on building_units (uuid);
create index if not exists building_units_building_id_idx on building_units (building_id);
