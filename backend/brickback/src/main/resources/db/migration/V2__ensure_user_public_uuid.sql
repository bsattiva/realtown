create extension if not exists pgcrypto;

alter table users add column if not exists user_id uuid;
update users set user_id = gen_random_uuid() where user_id is null;
alter table users alter column user_id set default gen_random_uuid();
alter table users alter column user_id set not null;
create unique index if not exists users_user_id_key on users (user_id);
