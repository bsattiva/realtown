create table if not exists profile (
    id integer primary key,
    level integer not null
);

create table if not exists resource_profile (
    resource varchar(255) primary key,
    level integer not null
);
