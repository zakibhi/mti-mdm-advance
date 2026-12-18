-- Real MicroTech meters only; demo wording removed.
update hierarchy_node set name='DISCO' where name ilike '%demo%';
alter table reading_snapshot alter column source set default 'MDC';
update reading_snapshot set source='MDC' where source='DEMO';
delete from reading_snapshot where meter_id in
  (select id from meter where msn in ('3612345678','3998900001','4099000012','3799000034','3899000056','3599000078'));
delete from alarm where meter_id in
  (select id from meter where msn in ('3612345678','3998900001','4099000012','3799000034','3899000056','3599000078'));
delete from meter where msn in ('3612345678','3998900001','4099000012','3799000034','3899000056','3599000078');
delete from customer where reference_no like 'REF-100%' and name like 'Consumer %';
update cs_group set name=replace(replace(name,' Demo',''),' demo','') where name ilike '%demo%';
update meter_group set name=replace(replace(name,' Demo',''),' demo',''),
  description=nullif(replace(description,'demo',''),'') where name ilike '%demo%' or description ilike '%demo%';
update rights_group set name=replace(name,' for Demo','') where name ilike '%demo%';
update nav_group set name=replace(name,' for Demo','') where name ilike '%demo%';
