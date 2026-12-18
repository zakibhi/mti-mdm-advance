package com.mti.mdm;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import java.sql.*;
import java.time.*;
import java.util.*;
@Component
public class Store {
 public final JdbcTemplate jdbc; private final Crypto crypto;
 @Value("${mdm.admin-password}") String adminPassword;
 @Value("${mdm.udil-default-url}") String udilUrl;
 @Value("${mdm.udil-default-username}") String udilUser;
 @Value("${mdm.udil-default-password}") String udilPass;
 @Value("${mdm.udil-default-code}") String udilCode;
 public static final List<String> MODULES=List.of("dashboard","hierarchy","customers","meters","udil_profiles","operations","parameterization","load_management","sco_mco","pmt","graphs","reports","alarms","users","groups","audit","logs","exports");
 public Store(JdbcTemplate jdbc,Crypto crypto){this.jdbc=jdbc;this.crypto=crypto;}
 @PostConstruct public void init(){jdbc.execute("set search_path to mdm,mdc,public");seed();ensureGroups();}
 public List<Map<String,Object>> q(String sql,Object...a){return jdbc.queryForList(sql,a);}
 public Map<String,Object> one(String sql,Object...a){List<Map<String,Object>> r=q(sql,a);return r.isEmpty()?null:r.get(0);}
 public long insert(String sql,Object...a){
  GeneratedKeyHolder k=new GeneratedKeyHolder();
  jdbc.update(c->{PreparedStatement p=c.prepareStatement(sql,new String[]{"id"});for(int i=0;i<a.length;i++)p.setObject(i+1,a[i]);return p;},k);
  return ((Number)k.getKeys().get("id")).longValue();
 }
 public void audit(String user,String action,String module,Object record,String prev,String next,String reason,String ip){
  try{jdbc.update("insert into mdm.audit_log(username,action,module,record_id,previous_value,new_value,reason,ip) values(?,?,?,?,?,?,?,?)",user,action,module,record==null?null:String.valueOf(record),prev,next,reason,ip);}catch(Exception ignored){}
 }
 private long num(Object o){return ((Number)o).longValue();}
 private void seed(){
  if(one("select id from mdm.app_user where username='admin'")==null){
   jdbc.update("insert into mdm.app_role(name,description) values('SUPER_ADMIN','Full access') on conflict(name) do nothing"); long admin=num(one("select id from mdm.app_role where name='SUPER_ADMIN'").get("id"));
   jdbc.update("insert into mdm.app_role(name,description) values('OPERATOR','Meter operations') on conflict(name) do nothing"); long op=num(one("select id from mdm.app_role where name='OPERATOR'").get("id"));
   jdbc.update("insert into mdm.app_role(name,description) values('VIEWER','Read and export only') on conflict(name) do nothing"); long view=num(one("select id from mdm.app_role where name='VIEWER'").get("id"));
   for(String m:MODULES){
    jdbc.update("insert into mdm.role_permission(role_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,?,?,?,?,?,?) on conflict(role_id,module) do nothing",admin,m,true,true,true,true,true,true);
    boolean ops=!List.of("users","audit").contains(m);
    jdbc.update("insert into mdm.role_permission(role_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,?,?,?,?,?,?) on conflict(role_id,module) do nothing",op,m,ops,ops,ops,false,ops,ops);
    jdbc.update("insert into mdm.role_permission(role_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,?,?,?,?,?,?) on conflict(role_id,module) do nothing",view,m,true,false,false,false,true,true);
   }
   jdbc.update("insert into mdm.app_user(username,password_hash,full_name,role_id) values('admin',?,'System Administrator',?)",Crypto.hashPassword(adminPassword),admin);
   jdbc.update("insert into mdm.app_user(username,password_hash,full_name,role_id) values('operator',?,'Meter Operator',?)",Crypto.hashPassword("operator123"),op);
   jdbc.update("insert into mdm.app_user(username,password_hash,full_name,role_id) values('viewer',?,'Report Viewer',?)",Crypto.hashPassword("viewer123"),view);
  }
  if(one("select id from mdm.hierarchy_node limit 1")==null){
   long disco=insert("insert into mdm.hierarchy_node(level,code,name) values('DISCO','DISCO-01','DISCO')");
   long circle=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'CIRCLE','CIR-01','Lahore Circle')",disco);
   long div=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'DIVISION','DIV-01','City Division')",circle);
   long sub=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'SUBDIVISION','SUB-01','Central Subdivision')",div);
   long grid=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'GRID','GRID-01','Central Grid')",sub);
   long feeder=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'FEEDER','FDR-01','Feeder 01')",grid);
   long feeder2=insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,'FEEDER','FDR-02','Feeder 02')",grid);
   long pmt1=insert("insert into mdm.pmt(code,name,hierarchy_node_id,capacity_kva,installed_kva) values('PMT-001','PMT Alpha',?,200,145)",feeder);
   long pmt2=insert("insert into mdm.pmt(code,name,hierarchy_node_id,capacity_kva,installed_kva) values('PMT-002','PMT Beta',?,100,82)",feeder2);
   String[][] meters={
    {"3699900001","MicroTech R326-C3 — Poly Phase Static (CT+PT)","MicroTech","36","DDS-50","R326-C3","3","false"},
    {"3699900002","MicroTech R421 — Poly Phase Static (CT)","MicroTech","36","DDS-50","R421","3","false"},
    {"3698900003","MicroTech R326 — Poly Phase Smart","MicroTech","36","DDS-60","R326","3","false"},
    {"3698900004","MicroTech R326-V3B — Bi-Directional Net Metering","MicroTech","36","DDS-60","R326-V3B","3","true"},
    {"3697900005","MicroTech R-283 — Single Phase Smart","MicroTech","36","DDS-65","R-283","1","false"},
    {"3698900006","MicroTech T421 — Poly Phase Smart (AMI)","MicroTech","36","DDS-98","T421","3","false"},
    {"3697900007","MicroTech R-283 — Single Phase Smart Prepaid","MicroTech","36","DDS-65","R-283-PREPAID","1","false"},
    {"3699900008","MicroTech APMS — Transformer Monitor","MicroTech","36","DDS-50","APMS","3","false"},
    {"3698900009","MicroTech T411 — Poly Phase Smart","MicroTech","36","DDS-60","T411","3","false"},
    {"3697900010","MicroTech R283 — Single Phase Static","MicroTech","36","DDS-65","R283","1","false"}};
   Random rnd=new Random(42);
   for(int i=0;i<meters.length;i++){
      "REF-100"+(i+1),"Consumer "+(i+1),"Street "+(i+1)+", Lahore","0300123456"+i,i%2==0?feeder:feeder2,i==2?"HT":"LT",5+i*3);
    long meter=insert("insert into mdm.meter(msn,global_device_id,customer_id,pmt_id,hierarchy_node_id,manufacturer,manufacturer_code,meter_type,dds_type,model,phase,bidirectional,sim_number,status,relay_status,live_status,last_communication,installed_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,'ACTIVE','ON','LIVE',now(),current_date)",
      meters[i][0],meters[i][0],null,i%2==0?pmt1:pmt2,i%2==0?feeder:feeder2,meters[i][2],Integer.parseInt(meters[i][3]),meters[i][1],meters[i][4],meters[i][5],Integer.parseInt(meters[i][6]),Boolean.parseBoolean(meters[i][7]),"0300111000"+i);
    double energy=12000+i*1500;
    for(int d=29;d>=0;d--){
     energy+=18+rnd.nextDouble()*30;
     jdbc.update("insert into mdm.reading_snapshot(meter_id,msn,reading_type,reading_at,energy_import_kwh,energy_export_kwh,power_kw,voltage,current_a,pf,frequency,mdi_kw,source) values(?,?,'INSTANTANEOUS',now()-make_interval(days=>?),?,?,?,?,?,?,?,?, 'DEMO_SEED')",
       meter,meters[i][0],d,energy,Boolean.parseBoolean(meters[i][7])?energy*0.18:0,2+rnd.nextDouble()*8,225+rnd.nextDouble()*10,5+rnd.nextDouble()*20,0.88+rnd.nextDouble()*0.11,49.8+rnd.nextDouble()*0.4,6+rnd.nextDouble()*10);
    }
   }
   jdbc.update("insert into mdm.alarm(msn,event_code,category,severity,message) values('3612345678',206,'tamper','CRITICAL','Cover open event'),('3998900001',138,'voltage','HIGH','Over voltage'),('3799000034',207,'system','MEDIUM','Battery low')");
   jdbc.update("insert into mdm.sco_mco(order_no,order_type,status,reason,created_by) values('SCO-1001','SCO','PENDING','New connection','admin'),('MCO-1001','MCO','COMPLETED','Meter replacement','admin')");
  }
  if(one("select id from mdm.udil_profile limit 1")==null){
   jdbc.update("insert into mdm.udil_profile(name,base_url,username,password_enc,auth_code_enc,is_default,active) values('Local UDIL 3.3.1',?,?,?,?,true,true)",
     udilUrl,udilUser,crypto.encrypt(udilPass),crypto.encrypt(udilCode));
  }
 }

 private long grp(String table,String name,String desc){
  jdbc.update("insert into mdm."+table+"(name,description) values(?,?) on conflict(name) do nothing",name,desc);
  return num(one("select id from mdm."+table+" where name=?",name).get("id"));
 }
 private void ensureGroups(){
  try{
   // groups module permission for existing roles
   for(Map<String,Object> r:q("select id,name from mdm.app_role")){
    boolean admin="SUPER_ADMIN".equals(r.get("name"));
    jdbc.update("insert into mdm.role_permission(role_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,'groups',?,?,?,?,?,?) on conflict(role_id,module) do nothing",r.get("id"),admin,admin,admin,admin,admin,admin);
   }
   long cAll=grp("cs_group","ALL_HIERARCHY","C_GROUP: all hierarchy nodes");
   long mAll=grp("meter_group","ALL_METERS","M_GROUP: all meters");
   long rAll=grp("rights_group","ALL_RIGHTS","R_GROUP: all action rights");
   long nAll=grp("nav_group","ALL_MENUS","N_GROUP: all navigation menus");
   long cLim=grp("cs_group","FEEDER_01_ONLY","C_GROUP: Feeder 01 subtree only");
   long mLim=grp("meter_group","FEEDER_01_METERS","M_GROUP: Feeder 01 meters only");
   long rLim=grp("rights_group","READ_EXPORT_RIGHTS","R_GROUP: read/search/export only");
   long nLim=grp("nav_group","LIMITED_MENUS","N_GROUP: limited menus");
   for(Map<String,Object> h:q("select id,code from mdm.hierarchy_node")){
    jdbc.update("insert into mdm.cs_group_details(cs_group_id,hierarchy_node_id) values(?,?) on conflict do nothing",cAll,h.get("id"));
    if("FDR-01".equals(h.get("code")))jdbc.update("insert into mdm.cs_group_details(cs_group_id,hierarchy_node_id) values(?,?) on conflict do nothing",cLim,h.get("id"));
   }
   for(Map<String,Object> m:q("select m.id,h.code from mdm.meter m left join mdm.hierarchy_node h on h.id=m.hierarchy_node_id")){
    jdbc.update("insert into mdm.meter_group_details(meter_group_id,meter_id) values(?,?) on conflict do nothing",mAll,m.get("id"));
    if("FDR-01".equals(m.get("code")))jdbc.update("insert into mdm.meter_group_details(meter_group_id,meter_id) values(?,?) on conflict do nothing",mLim,m.get("id"));
   }
   List<String> limNav=List.of("dashboard","hierarchy","customers","meters","reports","alarms","exports");
   for(String mod:MODULES){
    jdbc.update("insert into mdm.rights_group_details(rights_group_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,true,true,true,true,true,true) on conflict(rights_group_id,module) do nothing",rAll,mod);
    jdbc.update("insert into mdm.rights_group_details(rights_group_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,true,false,false,false,true,true) on conflict(rights_group_id,module) do nothing",rLim,mod);
    jdbc.update("insert into mdm.nav_group_details(nav_group_id,module,visible,can_pdf,can_excel) values(?,?,true,true,true) on conflict(nav_group_id,module) do nothing",nAll,mod);
    jdbc.update("insert into mdm.nav_group_details(nav_group_id,module,visible,can_pdf,can_excel) values(?,?,?,?,?) on conflict(nav_group_id,module) do nothing",nLim,mod,limNav.contains(mod),limNav.contains(mod),limNav.contains(mod));
   }
   jdbc.update("insert into mdm.login_group(name,cs_group_id,meter_group_id,rights_group_id,nav_group_id) values('ALL_ACCESS',?,?,?,?) on conflict(name) do nothing",cAll,mAll,rAll,nAll);
   jdbc.update("insert into mdm.login_group(name,cs_group_id,meter_group_id,rights_group_id,nav_group_id) values('VIEWER_LIMITED',?,?,?,?) on conflict(name) do nothing",cLim,mLim,rLim,nLim);
   long all=num(one("select id from mdm.login_group where name='ALL_ACCESS'").get("id"));
   long lim=num(one("select id from mdm.login_group where name='VIEWER_LIMITED'").get("id"));
   // exact old login: login code + username + password; demo PIN 1234 (change in production)
   jdbc.update("update mdm.app_user set login_code='1001',login_group_id=? where username='admin' and login_code is null",all);
   jdbc.update("update mdm.app_user set login_code='1002',login_group_id=? where username='operator' and login_code is null",all);
   jdbc.update("update mdm.app_user set login_code='1003',login_group_id=? where username='viewer' and login_code is null",lim);
   jdbc.update("update mdm.app_user set pin_hash=? where pin_hash is null",Crypto.hashPassword("1234"));
   jdbc.update("update mdm.app_user set login_group_id=? where login_group_id is null",all);
  }catch(Exception e){System.err.println("ensureGroups: "+e.getMessage());}
 }
 public Map<String,Object> permissions(long roleId){
  Map<String,Object> out=new LinkedHashMap<>();
  for(Map<String,Object> r:q("select * from mdm.role_permission where role_id=? order by module",roleId)){
   Map<String,Object> p=new LinkedHashMap<>();
   p.put("read",r.get("can_read"));p.put("write",r.get("can_write"));p.put("update",r.get("can_update"));p.put("delete",r.get("can_delete"));p.put("search",r.get("can_search"));p.put("export",r.get("can_export"));
   out.put(String.valueOf(r.get("module")),p);
  }
  return out;
 }
 public boolean allowed(long roleId,String module,String action){
  Map<String,Object> r=one("select * from mdm.role_permission where role_id=? and module=?",roleId,module);
  if(r==null)return false;
  Object v=r.get("can_"+action); return Boolean.TRUE.equals(v);
 }
}
