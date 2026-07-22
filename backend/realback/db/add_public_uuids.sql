create extension if not exists pgcrypto;

alter table tile_layouts add column if not exists uuid uuid;
update tile_layouts set uuid = gen_random_uuid() where uuid is null;
alter table tile_layouts alter column uuid set default gen_random_uuid();
alter table tile_layouts alter column uuid set not null;
create unique index if not exists tile_layouts_uuid_key on tile_layouts (uuid);

alter table world_tiles add column if not exists uuid uuid;
update world_tiles set uuid = gen_random_uuid() where uuid is null;
alter table world_tiles alter column uuid set default gen_random_uuid();
alter table world_tiles alter column uuid set not null;
create unique index if not exists world_tiles_uuid_key on world_tiles (uuid);

alter table buildings add column if not exists uuid uuid;
update buildings set uuid = gen_random_uuid() where uuid is null;
alter table buildings alter column uuid set default gen_random_uuid();
alter table buildings alter column uuid set not null;
create unique index if not exists buildings_uuid_key on buildings (uuid);

alter table building_units add column if not exists uuid uuid;
update building_units set uuid = gen_random_uuid() where uuid is null;
alter table building_units alter column uuid set default gen_random_uuid();
alter table building_units alter column uuid set not null;
create unique index if not exists building_units_uuid_key on building_units (uuid);
