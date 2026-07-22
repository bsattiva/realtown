begin;

truncate table building_units, buildings, world_tiles, tile_layouts restart identity cascade;

insert into tile_layouts (schema_version, name, layout)
values
(
  1,
  'hedge_st_straight',
  '{
    "kind": "street",
    "streetName": "Hedge st",
    "tileSize": 120,
    "roads": [
      { "id": "hedge-st-main", "type": "line", "path": [{ "x": -60, "z": 0 }, { "x": 60, "z": 0 }], "width": 10 }
    ],
    "sidewalks": [
      { "side": "north", "width": 4, "curb": true },
      { "side": "south", "width": 4, "curb": true }
    ],
    "placements": {
      "buildingRows": [
        { "side": "north", "modelKey": "semidetached_street_house_v2", "count": 4, "z": 18, "spacing": 26, "rotationDegrees": 180 },
        { "side": "south", "modelKey": "semidetached_street_house_v2", "count": 4, "z": -18, "spacing": 26, "rotationDegrees": 0 }
      ],
      "lampPosts": { "betweenBuildings": true, "style": "wrought_iron" },
      "doorPaths": true,
      "frontHedges": true,
      "backyards": true
    }
  }'::jsonb
),
(
  1,
  'hedge_st_crossroads',
  '{
    "kind": "crossroads",
    "streetName": "Hedge st",
    "crossStreetName": "Cottage Street",
    "tileSize": 120,
    "roads": [
      { "id": "hedge-st-main", "type": "line", "path": [{ "x": -60, "z": 0 }, { "x": 60, "z": 0 }], "width": 10 },
      { "id": "cottage-cross", "type": "line", "path": [{ "x": 0, "z": -60 }, { "x": 0, "z": 60 }], "width": 10 }
    ],
    "sidewalks": [
      { "roadId": "hedge-st-main", "side": "north", "width": 4, "curb": true },
      { "roadId": "hedge-st-main", "side": "south", "width": 4, "curb": true },
      { "roadId": "cottage-cross", "side": "west", "width": 4, "curb": true },
      { "roadId": "cottage-cross", "side": "east", "width": 4, "curb": true }
    ],
    "placements": {
      "buildingRows": [
        { "side": "north", "modelKey": "semidetached_street_house_v2", "count": 4, "z": 18, "spacing": 26, "rotationDegrees": 180 },
        { "side": "south", "modelKey": "semidetached_street_house_v2", "count": 4, "z": -18, "spacing": 26, "rotationDegrees": 0 }
      ],
      "lampPosts": { "betweenBuildings": true, "style": "wrought_iron" },
      "doorPaths": true,
      "frontHedges": true,
      "backyards": true,
      "junctionOverlap": true
    }
  }'::jsonb
),
(
  1,
  'cottage_straight',
  '{
    "kind": "street",
    "streetName": "Cottage Street",
    "tileSize": 120,
    "roads": [
      { "id": "cottage-main", "type": "line", "path": [{ "x": 0, "z": -60 }, { "x": 0, "z": 60 }], "width": 10 }
    ],
    "sidewalks": [
      { "side": "west", "width": 4, "curb": true },
      { "side": "east", "width": 4, "curb": true }
    ],
    "placements": {
      "buildingRows": [
        { "side": "west", "modelKey": "georgian_cottage", "count": 4, "x": -18, "spacing": 24, "rotationDegrees": 270 },
        { "side": "east", "modelKey": "georgian_cottage", "count": 4, "x": 18, "spacing": 24, "rotationDegrees": 90 }
      ],
      "lampPosts": { "betweenBuildings": true, "style": "wrought_iron" },
      "doorPaths": true,
      "frontHedges": true,
      "backyards": true
    }
  }'::jsonb
);

insert into world_tiles (coord_x, coord_z, layout_id, name, status, variant)
select x, 0, l.id, 'Hedge st tile ' || x, 'published',
       jsonb_build_object('streetName', 'Hedge st', 'tileRole', case when x = 2 then 'crossroads' else 'straight' end)
from generate_series(-3, 3) as x
join tile_layouts l on l.name = case when x = 2 then 'hedge_st_crossroads' else 'hedge_st_straight' end;

insert into world_tiles (coord_x, coord_z, layout_id, name, status, variant)
select 2, z, l.id, 'Cottage Street tile ' || z, 'published',
       jsonb_build_object('streetName', 'Cottage Street', 'tileRole', 'straight')
from (
  select generate_series(-3, -1) as z
  union all
  select generate_series(1, 3) as z
) zs
join tile_layouts l on l.name = 'cottage_straight';

insert into buildings (
  tile_id, model_key, house_number, name, occupancy_type,
  position_x, position_z, rotation_degrees, variant
)
select
  wt.id,
  'semidetached_street_house_v2',
  case when row_side = 'north'
    then 1 + (wt.coord_x + 3) * 16 + building_index * 4
    else 2 + (wt.coord_x + 3) * 16 + building_index * 4
  end,
  null,
  1,
  ((building_index - 1.5) * 26)::numeric(8, 2),
  case when row_side = 'north' then 18 else -18 end,
  case when row_side = 'north' then 180 else 0 end,
  jsonb_build_object('streetName', 'Hedge st', 'row', row_side)
from world_tiles wt
cross join (values ('north'), ('south')) rows(row_side)
cross join generate_series(0, 3) building_index
where wt.coord_z = 0;

insert into building_units (
  building_id, unit_number, name, occupancy_type, variant
)
select
  b.id,
  b.house_number + unit_offset,
  null,
  1,
  jsonb_build_object('streetName', 'Hedge st')
from buildings b
cross join (values (0), (2)) units(unit_offset)
where b.model_key = 'semidetached_street_house_v2';

insert into buildings (
  tile_id, model_key, house_number, name, occupancy_type,
  position_x, position_z, rotation_degrees, variant
)
select
  wt.id,
  'georgian_cottage',
  case when row_side = 'west'
    then 101 + (wt.coord_z + 3) * 16 + cottage_index * 2
    else 102 + (wt.coord_z + 3) * 16 + cottage_index * 2
  end,
  null,
  1,
  case when row_side = 'west' then -18 else 18 end,
  ((cottage_index - 1.5) * 24)::numeric(8, 2),
  case when row_side = 'west' then 270 else 90 end,
  jsonb_build_object('streetName', 'Cottage Street', 'row', row_side)
from world_tiles wt
cross join (values ('west'), ('east')) rows(row_side)
cross join generate_series(0, 3) cottage_index
where wt.coord_x = 2
  and wt.coord_z <> 0;

insert into building_units (
  building_id, unit_number, name, occupancy_type, variant
)
select
  b.id,
  b.house_number,
  null,
  1,
  jsonb_build_object('streetName', 'Cottage Street')
from buildings b
where b.model_key = 'georgian_cottage';

commit;
