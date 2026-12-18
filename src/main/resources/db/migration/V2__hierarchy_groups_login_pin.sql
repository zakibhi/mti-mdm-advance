-- Old amr_cis concept exactly: C_GROUP hierarchy visibility, M_GROUP meters,
-- R_GROUP action rights, N_GROUP navigation menus; login_group bundles one of each.
create table if not exists cs_group(id bigserial primary key,name varchar(80) unique not null,description varchar(250),created_at timestamptz default now());
create table if not exists cs_group_details(id bigserial primary key,cs_group_id bigint references cs_group(id) on delete cascade,hierarchy_node_id bigint references hierarchy_node(id) on delete cascade,unique(cs_group_id,hierarchy_node_id));
create table if not exists meter_group(id bigserial primary key,name varchar(80) unique not null,description varchar(250),created_at timestamptz default now());
create table if not exists meter_group_details(id bigserial primary key,meter_group_id bigint references meter_group(id) on delete cascade,meter_id bigint references meter(id) on delete cascade,unique(meter_group_id,meter_id));
create table if not exists rights_group(id bigserial primary key,name varchar(80) unique not null,description varchar(250),created_at timestamptz default now());
create table if not exists rights_group_details(id bigserial primary key,rights_group_id bigint references rights_group(id) on delete cascade,module varchar(60) not null,can_read boolean default false,can_write boolean default false,can_update boolean default false,can_delete boolean default false,can_search boolean default false,can_export boolean default false,unique(rights_group_id,module));
create table if not exists nav_group(id bigserial primary key,name varchar(80) unique not null,description varchar(250),created_at timestamptz default now());
create table if not exists nav_group_details(id bigserial primary key,nav_group_id bigint references nav_group(id) on delete cascade,module varchar(60) not null,visible boolean default true,can_pdf boolean default true,can_excel boolean default true,max_level int,unique(nav_group_id,module));
create table if not exists login_group(id bigserial primary key,name varchar(80) unique not null,cs_group_id bigint references cs_group(id),meter_group_id bigint references meter_group(id),rights_group_id bigint references rights_group(id),nav_group_id bigint references nav_group(id),created_at timestamptz default now());
alter table app_user add column if not exists login_code varchar(30);
alter table app_user add column if not exists pin_hash varchar(200);
alter table app_user add column if not exists login_group_id bigint references login_group(id);
create unique index if not exists app_user_login_code_uq on app_user(login_code) where login_code is not null;
alter table user_session add column if not exists pin_until timestamptz;
