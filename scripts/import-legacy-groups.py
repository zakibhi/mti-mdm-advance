#!/usr/bin/env python3
"""Map/import old amr_cis permission/group data (mdm.sql) into new MDM DB.
Generates Flyway V3 SQL. Password/PIN hashes imported as md5: prefix, never printed."""
import re,pathlib,sys
src=pathlib.Path(sys.argv[1] if len(sys.argv)>1 else pathlib.Path.home()/'workspace/mdm/docs/database-import/mdm.sql')
out=pathlib.Path(sys.argv[2] if len(sys.argv)>2 else pathlib.Path.home()/'workspace/mdm-advance/src/main/resources/db/migration/V3__legacy_permission_groups_import.sql')
sql=src.read_text(errors='ignore')
def split_vals(s):
    out=[];cur='';inq=False;esc=False
    for ch in s:
        if inq:
            cur+=ch
            if esc:esc=False
            elif ch=='\\':esc=True
            elif ch=="'":inq=False
        else:
            if ch=="'":inq=True;cur+=ch
            elif ch==',':out.append(cur.strip());cur=''
            else:cur+=ch
    out.append(cur.strip());return out
def val(x):
    if x.upper()=='NULL':return None
    if x.startswith("'"):return x[1:-1].replace("\\'","'").replace('\\"','"').replace('\\\\','\\')
    try:return int(x)
    except:
        try:return float(x)
        except:return x
def rows(t):
    out=[]
    for cols,vals in re.findall(rf'INSERT INTO `{t}` \(([^)]*)\) VALUES\s*(.*?);\n',sql,re.S):
        cols=[c.strip(' `') for c in cols.split(',')];i=0
        while i<len(vals):
            if vals[i]=='(':
                depth=1;j=i+1;inq=False;esc=False
                while j<len(vals) and depth:
                    ch=vals[j]
                    if inq:
                        if esc:esc=False
                        elif ch=='\\':esc=True
                        elif ch=="'":inq=False
                    else:
                        if ch=="'":inq=True
                        elif ch=='(':depth+=1
                        elif ch==')':depth-=1
                    j+=1
                out.append(dict(zip(cols,[val(x) for x in split_vals(vals[i+1:j-1])])));i=j
            else:i+=1
    return out
def q(v):
    if v is None:return 'null'
    if isinstance(v,bool):return 'true' if v else 'false'
    if isinstance(v,(int,float)):return str(v)
    return "'"+str(v).replace("'","''")+"'"
MODULES=["dashboard","hierarchy","customers","meters","udil_profiles","operations","parameterization","load_management","sco_mco","pmt","graphs","reports","alarms","users","groups","audit","logs","exports"]
def module_of(text):
    t=(text or '').lower()
    rules=[('dashboard','dashboard|home|mti dashboard'),('hierarchy','hierarchy|level|feeder|grid|division|circle|subdiv'),
    ('customers','customer|consumer|reference'),('meters','meter|msn|un-assigned|unassigned'),
    ('operations','disconnect|reconnect|contacter|contactor|dco|rco|relay|operation'),
    ('parameterization','parameter|setting|config|clock|sync|mdi|tou|tariff|optical|window|sampling|interval'),
    ('load_management','load|shedding|sanction'),('sco_mco','sco|mco|connection order|meter change'),
    ('pmt','pmt|transformer'),('graphs','graph|chart|phasor|profile warning'),
    ('reports','report|billing|consumption|export|e-file|data'),('alarms','alarm|mute|tamper|event|intruder'),
    ('users','user|login|rights|permission'),('groups','group'),('audit','audit|trail|log'),('logs','log|backup'),('exports','export|pdf|excel')]
    for m,pat in rules:
        if re.search(pat,t):return m
    return 'dashboard'
def actions_of(text):
    t=(text or '').lower();a=set()
    if re.search(r'add|create|insert|import|attach|new',t):a.add('write')
    if re.search(r'edit|update|change|setting|sync|apply',t):a.add('update')
    if re.search(r'del|delete|remove',t):a.add('delete')
    if re.search(r'export|pdf|excel|e-file|download',t):a.add('export')
    if re.search(r'search|find',t):a.add('search')
    a.add('read');return a

L=[]
L.append('-- Imported from user-supplied MDM DB (mdm.sql): user-wise C/M/R/N permission data mapped to new DB.')
for tbl in ['hierarchy_node','cs_group','meter_group','rights_group','nav_group','login_group']:
    L.append(f'alter table {tbl} add column if not exists legacy_id bigint;')
    L.append(f'create unique index if not exists {tbl}_legacy_uq on {tbl}(legacy_id) where legacy_id is not null;')
L.append('alter table meter_group_details add column if not exists hierarchy_node_id bigint references hierarchy_node(id);')
L.append('alter table meter_group_details add column if not exists legacy_feeder_id bigint;')
L.append('alter table app_user add column if not exists legacy_login_id bigint;')
L.append('alter table app_user drop constraint if exists app_user_username_key;')
L.append('drop index if exists app_user_login_code_uq;')
# hierarchy from customer
levels={0:'DISCO',1:'DISCO',2:'CIRCLE',3:'DIVISION',4:'SUBDIVISION',5:'GRID',6:'FEEDER',7:'PMT'}
cust=rows('customer');seen=set()
for r in sorted(cust,key=lambda x:(x['hr_level_id'] or 0,x['customer_id'])):
    code=str(r.get('acc_code') or r.get('code') or f"LEGACY-{r['customer_id']}")
    if code in seen:code=f"{code}-{r['customer_id']}"
    seen.add(code)
    parent=f"(select id from hierarchy_node where legacy_id={r['parent_id']})" if r.get('parent_id') else 'null'
    L.append(f"insert into hierarchy_node(parent_id,level,code,name,legacy_id) values({parent},{q(levels.get(r['hr_level_id'],'FEEDER'))},{q(code[:40])},{q((r.get('name') or code)[:160])},{r['customer_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
# C_GROUP
for r in rows('cs_group'):
    L.append(f"insert into cs_group(name,description,legacy_id) values({q('LEGACY-C-'+str(r['cs_group_id'])+' '+(r.get('name') or ''))},{q(r.get('description'))},{r['cs_group_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
for r in rows('cs_group_details'):
    L.append(f"insert into cs_group_details(cs_group_id,hierarchy_node_id) select c.id,h.id from cs_group c,hierarchy_node h where c.legacy_id={r['cs_group_id']} and h.legacy_id={r['customer_id']} on conflict do nothing;")
# M_GROUP (feeder scope)
for r in rows('meter_group'):
    L.append(f"insert into meter_group(name,description,legacy_id) values({q('LEGACY-M-'+str(r['meter_group_id'])+' '+(r.get('name') or ''))},{q(r.get('description'))},{r['meter_group_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
for r in rows('meter_group_details'):
    L.append(f"insert into meter_group_details(meter_group_id,legacy_feeder_id,hierarchy_node_id) select g.id,{r['feeder_id']},h.id from meter_group g left join hierarchy_node h on h.legacy_id={r['feeder_id']} where g.legacy_id={r['meter_group_id']};")
# R_GROUP from global_rights_group + details mapped to module/actions
rights={r['global_rights_id']:r for r in rows('global_rights')}
for r in rows('global_rights_group'):
    L.append(f"insert into rights_group(name,description,legacy_id) values({q('LEGACY-R-'+str(r['global_rights_group_id'])+' '+(r.get('name') or ''))},{q(r.get('description'))},{r['global_rights_group_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
perm={}
for d in rows('global_rights_group_details'):
    e=rights.get(d['global_rights_id'])
    if not e:continue
    mod=module_of((e.get('name') or '')+' '+(e.get('link') or ''))
    perm.setdefault((d['global_rights_group_id'],mod),set()).update(actions_of((e.get('name') or '')+' '+(e.get('link') or '')))
for (gid,mod),acts in sorted(perm.items()):
    cols=['read','write','update','delete','search','export']
    L.append(f"insert into rights_group_details(rights_group_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) select id,{q(mod)},{','.join(q(a in acts) for a in cols)} from rights_group where legacy_id={gid} on conflict(rights_group_id,module) do nothing;")
# also legacy rights_group entities preserved as groups with read rights
for r in rows('rights_group'):
    L.append(f"insert into rights_group(name,description,legacy_id) values({q('LEGACY-RG-'+str(r['rights_group_id'])+' '+(r.get('name') or ''))},{q(r.get('description'))},{100000+r['rights_group_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
# N_GROUP
nav={r['entity_id']:r for r in rows('nav_entities')}
for r in rows('nav_group'):
    L.append(f"insert into nav_group(name,description,legacy_id) values({q('LEGACY-N-'+str(r['nav_group_id'])+' '+(r.get('name') or ''))},{q(r.get('description'))},{r['nav_group_id']}) on conflict(legacy_id) where legacy_id is not null do nothing;")
navperm={}
for d in rows('nav_group_details'):
    e=nav.get(d['entity_id'])
    if not e:continue
    mod=module_of((e.get('name') or '')+' '+(e.get('link') or '')+' '+(e.get('title') or ''))
    cur=navperm.setdefault((d['nav_group_id'],mod),[False,False,None])
    cur[0]=cur[0] or bool(d.get('is_pdf'));cur[1]=cur[1] or bool(d.get('is_excel'))
    if d.get('max_hr_level') is not None:cur[2]=d['max_hr_level'] if cur[2] is None else min(cur[2],d['max_hr_level'])
for (gid,mod),(pdf,excel,maxlvl) in sorted(navperm.items()):
    L.append(f"insert into nav_group_details(nav_group_id,module,visible,can_pdf,can_excel,max_level) select id,{q(mod)},true,{q(pdf)},{q(excel)},{q(maxlvl)} from nav_group where legacy_id={gid} on conflict(nav_group_id,module) do nothing;")
# LOGIN_GROUP bundles
for r in rows('login_group'):
    L.append(f"""insert into login_group(name,cs_group_id,meter_group_id,rights_group_id,nav_group_id,legacy_id)
select {q('LEGACY-LG-'+str(r['login_group_id'])+' '+(r.get('group_name') or ''))},
(select id from cs_group where legacy_id={q(r.get('cs_group_id'))}),
(select id from meter_group where legacy_id={q(r.get('meter_group_id'))}),
(select id from rights_group where legacy_id={q(r.get('global_rights_group_id'))}),
(select id from nav_group where legacy_id={q(r.get('nav_group_id'))}),{r['login_group_id']}
on conflict(legacy_id) where legacy_id is not null do nothing;""")
# users (login): code+username+password, PIN imported hashed (md5: prefix)
for r in rows('login'):
    pw=str(r.get('login_password') or '');pin=str(r.get('pin_code') or '')
    pwh=('md5:'+pw) if len(pw)==32 else pw
    pinh=('md5:'+pin) if len(pin)==32 else (pin or None)
    role='SUPER_ADMIN' if r['login_id']==3 else 'OPERATOR'
    L.append(f"""insert into app_user(login_code,username,password_hash,pin_hash,full_name,role_id,login_group_id,active,legacy_login_id)
select {q(str(r.get('cs_code') or ''))},{q(r.get('login_name'))},{q(pwh)},{q(pinh)},{q(r.get('name'))},
(select id from app_role where name={q(role)}),(select id from login_group where legacy_id={q(r.get('login_group_id'))}),{q(r.get('status')==1)},{r['login_id']}
where not exists(select 1 from app_user where legacy_login_id={r['login_id']});""")
out.write_text('\n'.join(L)+'\n')
print('wrote',out,'lines',len(L))
for t in ['customer','cs_group','cs_group_details','meter_group','meter_group_details','global_rights_group','global_rights_group_details','nav_group','nav_group_details','login_group','login']:
    print(t,len(rows(t)))
