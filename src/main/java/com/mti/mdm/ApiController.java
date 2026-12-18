package com.mti.mdm;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;
@RestController
@RequestMapping("/api")
public class ApiController {
 private final Store store; private final Crypto crypto; private final UdilClient udil; private final ObjectMapper json=new ObjectMapper();
 public ApiController(Store store,Crypto crypto,UdilClient udil){this.store=store;this.crypto=crypto;this.udil=udil;}
 record User(long id,String username,long roleId,String role,String fullName,Long loginGroupId,Long cGroup,Long mGroup,Long rGroup,Long nGroup,String loginGroupName){}
 private User auth(HttpServletRequest req){
  String token=null; if(req.getCookies()!=null)for(Cookie c:req.getCookies())if(c.getName().equals("MDM_SESSION"))token=c.getValue();
  if(token==null)token=req.getHeader("X-Session");
  if(token==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Login required");
  Map<String,Object>r=store.one("select u.id,u.username,u.role_id,u.full_name,r.name role,u.login_group_id,lg.cs_group_id,lg.meter_group_id,lg.rights_group_id,lg.nav_group_id,lg.name login_group_name from mdm.user_session s join mdm.app_user u on u.id=s.user_id join mdm.app_role r on r.id=u.role_id left join mdm.login_group lg on lg.id=u.login_group_id where s.token=? and s.expires_at>now() and u.active=true",token);
  if(r==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Session expired");
  return new User(num(r.get("id")),str(r.get("username")),num(r.get("role_id")),str(r.get("role")),str(r.get("full_name")),lng(r.get("login_group_id")),lng(r.get("cs_group_id")),lng(r.get("meter_group_id")),lng(r.get("rights_group_id")),lng(r.get("nav_group_id")),str(r.get("login_group_name")));
 }
 private User require(HttpServletRequest req,String module,String action){
  User u=auth(req);
  if(!store.allowed(u.roleId,module,action))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"No "+action+" permission for "+module);
  if(u.rGroup!=null){Map<String,Object>r=store.one("select can_"+action+" v from mdm.rights_group_details where rights_group_id=? and module=?",u.rGroup,module);
   if(r==null||!Boolean.TRUE.equals(r.get("v")))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"R_GROUP: no "+action+" right for "+module);}
  return u;
 }
 private String tokenOf(HttpServletRequest req){String t=null;if(req.getCookies()!=null)for(Cookie c:req.getCookies())if(c.getName().equals("MDM_SESSION"))t=c.getValue();return t==null?req.getHeader("X-Session"):t;}
 private User requirePin(HttpServletRequest req,String module,String action){
  User u=require(req,module,action);
  Map<String,Object>r=store.one("select pin_until from mdm.user_session where token=? and pin_until>now()",tokenOf(req));
  if(r==null){store.audit(u.username,"PIN_REQUIRED",module,null,null,action,null,req.getRemoteAddr());
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"PIN_REQUIRED: sensitive kaam ke liye PIN popup verify karein");}
  return u;
 }
 private Set<Long> cNodes(User u){
  if(u.cGroup==null)return null;
  Map<String,Object>g=store.one("select name from mdm.cs_group where id=?",u.cGroup);
  if(g!=null&&str(g.get("name")).startsWith("ALL_"))return null;
  Set<Long>out=new HashSet<>();
  for(Map<String,Object>d:store.q("with recursive tree as(select hierarchy_node_id id from mdm.cs_group_details where cs_group_id=? union all select h.id from mdm.hierarchy_node h join tree t on h.parent_id=t.id) select id from tree",u.cGroup))out.add(num(d.get("id")));
  return out;
 }
 private Set<Long> mMeters(User u){
  if(u.mGroup==null)return null;
  Map<String,Object>g=store.one("select name from mdm.meter_group where id=?",u.mGroup);
  if(g!=null&&str(g.get("name")).startsWith("ALL_"))return null;
  Set<Long>out=new HashSet<>();
  for(Map<String,Object>d:store.q("select meter_id from mdm.meter_group_details where meter_group_id=? and meter_id is not null",u.mGroup))out.add(num(d.get("meter_id")));
  // imported M_GROUP scope is feeder-based: meters under mapped feeder/hierarchy nodes
  try{for(Map<String,Object>d:store.q("with recursive tree as(select hierarchy_node_id id from mdm.meter_group_details where meter_group_id=? and hierarchy_node_id is not null union all select h.id from mdm.hierarchy_node h join tree t on h.parent_id=t.id) select m.id from mdm.meter m join tree t on t.id=m.hierarchy_node_id",u.mGroup))out.add(num(d.get("id")));}catch(Exception ignored){}
  return out;
 }
 private Set<String> mMsns(User u){Set<Long>ids=mMeters(u);if(ids==null)return null;Set<String>out=new HashSet<>();
  for(Map<String,Object>m:store.q("select id,msn from mdm.meter"))if(ids.contains(num(m.get("id"))))out.add(str(m.get("msn")));return out;}
 private void scopeMeter(User u,String msn){
  Set<String>allowed=mMsns(u);
  if(allowed!=null&&!allowed.contains(msn))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"M_GROUP: meter "+msn+" aap ke meter group mein nahi");
  Set<Long>nodes=cNodes(u);
  if(nodes!=null){Map<String,Object>m=store.one("select hierarchy_node_id from mdm.meter where msn=?",msn);
   if(m==null||m.get("hierarchy_node_id")==null||!nodes.contains(num(m.get("hierarchy_node_id"))))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"C_GROUP: meter hierarchy aap ke group se bahar hai");}
 }
 static class ResponseStatusException extends RuntimeException{final HttpStatus status;ResponseStatusException(HttpStatus s,String m){super(m);status=s;}}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<?> err(ResponseStatusException e){return ResponseEntity.status(e.status).body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(Exception.class) ResponseEntity<?> err2(Exception e){return ResponseEntity.status(400).body(Map.of("error",e.getMessage()==null?e.toString():e.getMessage()));}

 @PostMapping("/login") public ResponseEntity<?> login(@RequestBody Map<String,Object>b,HttpServletRequest req,HttpServletResponse res){
  Map<String,Object>r=null;
  for(Map<String,Object>cand:store.q("select u.*,r.name role,lg.cs_group_id,lg.meter_group_id,lg.rights_group_id,lg.nav_group_id,lg.name login_group_name from mdm.app_user u join mdm.app_role r on r.id=u.role_id left join mdm.login_group lg on lg.id=u.login_group_id where u.login_code=? and u.username=? and u.active=true",str(b.get("login_code")),str(b.get("username"))))
   if(Crypto.passwordMatches(str(b.get("password")),str(cand.get("password_hash")))){r=cand;break;}
  if(r==null){
   store.audit(str(b.get("username")),"LOGIN_FAILED","dashboard",str(b.get("login_code")),null,"code+username+password mismatch",null,req.getRemoteAddr());
   throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid login code, username or password");}
  String token=UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","");
  store.jdbc.update("insert into mdm.user_session(token,user_id,ip,expires_at) values(?,?,?,now()+interval '12 hours')",token,r.get("id"),req.getRemoteAddr());
  store.jdbc.update("update mdm.app_user set last_login=now() where id=?",r.get("id"));
  Cookie c=new Cookie("MDM_SESSION",token);c.setPath("/");c.setHttpOnly(true);c.setMaxAge(43200);res.addCookie(c);
  store.audit(str(r.get("username")),"LOGIN","dashboard",r.get("id"),null,null,null,req.getRemoteAddr());
  return ResponseEntity.ok(meBody(new User(num(r.get("id")),str(r.get("username")),num(r.get("role_id")),str(r.get("role")),str(r.get("full_name")),lng(r.get("login_group_id")),lng(r.get("cs_group_id")),lng(r.get("meter_group_id")),lng(r.get("rights_group_id")),lng(r.get("nav_group_id")),str(r.get("login_group_name")))));
 }
 @PostMapping("/logout") public Map<String,Object> logout(HttpServletRequest req,HttpServletResponse res){
  User u=auth(req);store.audit(u.username,"LOGOUT","dashboard",u.id,null,null,null,req.getRemoteAddr());store.jdbc.update("delete from mdm.user_session where user_id=?",u.id);
  Cookie c=new Cookie("MDM_SESSION","");c.setPath("/");c.setMaxAge(0);res.addCookie(c);return Map.of("ok",true);
 }
 @GetMapping("/me") public Map<String,Object> me(HttpServletRequest req){return meBody(auth(req));}
 @PostMapping("/pin/verify") public Map<String,Object> pinVerify(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=auth(req);Map<String,Object>r=store.one("select pin_hash from mdm.app_user where id=?",u.id);
  if(r==null||r.get("pin_hash")==null||!Crypto.passwordMatches(str(b.get("pin")),str(r.get("pin_hash")))){
   store.audit(u.username,"PIN_FAILED","dashboard",u.id,null,null,null,req.getRemoteAddr());
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Ghalat PIN");}
  store.jdbc.update("update mdm.user_session set pin_until=now()+interval '5 minutes' where token=?",tokenOf(req));
  store.audit(u.username,"PIN_VERIFIED","dashboard",u.id,null,"valid 5 minutes",null,req.getRemoteAddr());
  return Map.of("ok",true,"message","PIN verified (5 minutes)");
 }
 private Map<String,Object> meBody(User u){Map<String,Object>m=new LinkedHashMap<>();m.put("id",u.id);m.put("username",u.username);m.put("full_name",u.fullName);m.put("role",u.role);
  Map<String,Object>perms=store.permissions(u.roleId);
  if(u.rGroup!=null)for(Map<String,Object>d:store.q("select * from mdm.rights_group_details where rights_group_id=?",u.rGroup)){
   Map<String,Object>p=(Map<String,Object>)perms.get(str(d.get("module")));if(p==null)continue;
   for(String a:List.of("read","write","update","delete","search","export"))p.put(a,Boolean.TRUE.equals(p.get(a))&&Boolean.TRUE.equals(d.get("can_"+a)));}
  m.put("permissions",perms);
  Map<String,Object>nav=new LinkedHashMap<>();
  if(u.nGroup!=null)for(Map<String,Object>d:store.q("select * from mdm.nav_group_details where nav_group_id=?",u.nGroup))nav.put(str(d.get("module")),d.get("visible"));
  m.put("nav",nav);m.put("login_group",u.loginGroupName);
  m.put("c_group",u.cGroup);m.put("m_group",u.mGroup);m.put("r_group",u.rGroup);m.put("n_group",u.nGroup);
  m.put("modules",Store.MODULES);return m;}

 @GetMapping("/dashboard") public Map<String,Object> dashboard(HttpServletRequest req){
  User du=require(req,"dashboard","read");store.audit(du.username,"READ","dashboard",null,null,null,null,req.getRemoteAddr());Map<String,Object>m=new LinkedHashMap<>();Set<String>allowedMsns=mMsns(du);
  m.put("meters",count("select count(*) from mdm.meter"));m.put("customers",count("select count(*) from mdm.customer"));
  m.put("live_meters",count("select count(*) from mdm.meter where live_status='LIVE'"));
  m.put("active_alarms",count("select count(*) from mdm.alarm where status='ACTIVE'"));
  m.put("pending_operations",count("select count(*) from mdm.operation_log where status in ('QUEUED','SENT','PENDING')"));
  m.put("pmts",count("select count(*) from mdm.pmt"));
  m.put("energy_today_kwh",store.one("select coalesce(sum(power_kw),0) v from mdm.reading_snapshot where reading_at>now()-interval '1 day'").get("v"));
  m.put("by_manufacturer",store.q("select manufacturer,count(*) meters from mdm.meter group by manufacturer order by meters desc"));
  m.put("by_type",store.q("select dds_type,count(*) meters from mdm.meter group by dds_type order by meters desc"));
  m.put("recent_alarms",store.q("select * from mdm.alarm order by created_at desc limit 8"));
  m.put("recent_operations",store.q("select * from mdm.operation_log order by created_at desc limit 8"));
  m.put("load_trend",store.q("select date_trunc('day',reading_at)::date as day,round(avg(power_kw),2) avg_kw,round(max(power_kw),2) peak_kw from mdm.reading_snapshot group by 1 order by 1 desc limit 14"));
  m.put("udil_profile",store.one("select id,name,base_url,last_test_status,last_test_at from mdm.udil_profile order by is_default desc limit 1"));
  return m;
 }
 private long count(String sql){return ((Number)store.one(sql.replace("count(*)","count(*) c")).get("c")).longValue();}

 private record Dataset(String module,String sql,String searchCols,String dateCol){}
 private Dataset dataset(String name){
  return switch(name){
   case "hierarchy"->new Dataset("hierarchy","select h.*,p.name parent_name from mdm.hierarchy_node h left join mdm.hierarchy_node p on p.id=h.parent_id","h.code,h.name,h.level","h.created_at");
   case "customers"->new Dataset("customers","select c.*,h.name hierarchy_name from mdm.customer c left join mdm.hierarchy_node h on h.id=c.hierarchy_node_id","c.reference_no,c.name,c.phone,c.status","c.created_at");
   case "meters"->new Dataset("meters","select m.*,c.name customer_name,c.reference_no,p.name pmt_name,h.name hierarchy_name from mdm.meter m left join mdm.customer c on c.id=m.customer_id left join mdm.pmt p on p.id=m.pmt_id left join mdm.hierarchy_node h on h.id=m.hierarchy_node_id","m.msn,m.global_device_id,m.manufacturer,m.meter_type,m.dds_type,m.status,m.live_status","m.created_at");
   case "udil_profiles"->new Dataset("udil_profiles","select id,name,base_url,username,is_default,active,last_test_at,last_test_status,last_test_message,private_key_expires_at,created_at,updated_at from mdm.udil_profile","name,base_url,username,last_test_status","created_at");
   case "operations"->new Dataset("operations","select * from mdm.operation_log","msn,service,status,transaction_id","created_at");
   case "sco_mco"->new Dataset("sco_mco","select s.*,c.name customer_name,c.reference_no from mdm.sco_mco s left join mdm.customer c on c.id=s.customer_id","s.order_no,s.order_type,s.status","s.created_at");
   case "pmt"->new Dataset("pmt","select p.*,h.name hierarchy_name,(select count(*) from mdm.meter m where m.pmt_id=p.id) meters from mdm.pmt p left join mdm.hierarchy_node h on h.id=p.hierarchy_node_id","p.code,p.name,p.status","p.created_at");
   case "alarms"->new Dataset("alarms","select * from mdm.alarm","msn,category,severity,message,status","created_at");
   case "readings"->new Dataset("reports","select * from mdm.reading_snapshot","msn,reading_type,source","reading_at");
   case "users"->new Dataset("users","select u.id,u.login_code,u.username,u.full_name,u.active,u.last_login,u.created_at,r.name role,lg.name login_group from mdm.app_user u join mdm.app_role r on r.id=u.role_id left join mdm.login_group lg on lg.id=u.login_group_id","u.username,u.full_name,r.name","u.created_at");
   case "roles"->new Dataset("users","select * from mdm.app_role","name,description","id");
   case "audit"->new Dataset("audit","select * from mdm.audit_log","username,action,module,record_id","created_at");
   case "logs"->new Dataset("logs","select * from mdm.operation_log","msn,service,status","created_at");
   case "exports"->new Dataset("exports","select * from mdm.export_log","username,dataset,format","created_at");
   default->throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown dataset "+name);
  };
 }
 private List<Map<String,Object>> rows(String name,String q,String from,String to,int limit){return rows(name,q,from,to,limit,null);}
 private List<Map<String,Object>> rows(String name,String q,String from,String to,int limit,User u){
  Dataset d=dataset(name);StringBuilder sql=new StringBuilder("select * from ("+d.sql+") x where 1=1");List<Object>args=new ArrayList<>();
  // search/date applied in Java-safe way via outer text cast for q; date handled by known columns in inner query when possible
  List<Map<String,Object>> all=store.q(sql+" order by 1 desc limit ?",Math.max(limit,1000));
  Set<Long>nodes=u==null?null:cNodes(u);Set<Long>meters=u==null?null:mMeters(u);Set<String>msns=u==null?null:mMsns(u);
  return all.stream().filter(r->{
   if(u!=null){
    if(name.equals("hierarchy")&&nodes!=null&&!nodes.contains(num(r.get("id"))))return false;
    if((name.equals("customers")||name.equals("pmt"))&&nodes!=null&&(r.get("hierarchy_node_id")==null||!nodes.contains(num(r.get("hierarchy_node_id")))))return false;
    if(name.equals("meters")&&((meters!=null&&!meters.contains(num(r.get("id"))))||(nodes!=null&&(r.get("hierarchy_node_id")==null||!nodes.contains(num(r.get("hierarchy_node_id")))))))return false;
    if((name.equals("alarms")||name.equals("readings")||name.equals("operations")||name.equals("logs"))&&msns!=null&&!msns.contains(str(r.get("msn"))))return false;
   }
   if(q!=null&&!q.isBlank()&&!r.values().toString().toLowerCase().contains(q.toLowerCase()))return false;
   Object dc=r.get("created_at");if(dc==null)dc=r.get("reading_at");
   if(dc instanceof java.sql.Timestamp ts){
    if(from!=null&&!from.isBlank()&&ts.toLocalDateTime().toLocalDate().isBefore(LocalDate.parse(from)))return false;
    if(to!=null&&!to.isBlank()&&ts.toLocalDateTime().toLocalDate().isAfter(LocalDate.parse(to)))return false;
   }
   return true;
  }).limit(limit).toList();
 }
 @GetMapping("/data/{name}") public Map<String,Object> data(@PathVariable String name,@RequestParam(required=false)String q,@RequestParam(required=false)String from,@RequestParam(required=false)String to,@RequestParam(defaultValue="200")int limit,HttpServletRequest req){
  Dataset d=dataset(name);User u=require(req,d.module,q==null||q.isBlank()?"read":"search");store.audit(u.username,q==null||q.isBlank()?"READ":"SEARCH",d.module,name,null,"q="+q+" from="+from+" to="+to,null,req.getRemoteAddr());
  List<Map<String,Object>>r=rows(name,q,from,to,Math.min(limit,1000),u);
  return Map.of("rows",r,"count",r.size(),"columns",r.isEmpty()?List.of():new ArrayList<>(r.get(0).keySet()));
 }
 @GetMapping("/export/{name}") public ResponseEntity<byte[]> export(@PathVariable String name,@RequestParam(defaultValue="csv")String format,@RequestParam(required=false)String q,@RequestParam(required=false)String from,@RequestParam(required=false)String to,HttpServletRequest req)throws Exception{
  Dataset d=dataset(name);User u=require(req,d.module,"export");
  if(u.nGroup!=null&&(format.equals("pdf")||format.equals("xlsx")||format.equals("excel"))){
   Map<String,Object>nd=store.one("select can_pdf,can_excel from mdm.nav_group_details where nav_group_id=? and module=?",u.nGroup,d.module);
   if(nd!=null&&!Boolean.TRUE.equals(nd.get(format.equals("pdf")?"can_pdf":"can_excel")))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"N_GROUP: "+format+" export allowed nahi");}
  List<Map<String,Object>>r=rows(name,q,from,to,1000);
  store.jdbc.update("insert into mdm.export_log(username,dataset,format,filters,row_count) values(?,?,?,?,?)",u.username,name,format,"q="+q+" from="+from+" to="+to,r.size());
  store.audit(u.username,"EXPORT",d.module,name,null,format+" rows="+r.size(),null,req.getRemoteAddr());
  byte[] body;String type;String ext;
  switch(format.toLowerCase()){case "xlsx","excel"->{body=Exports.xlsx(r);type="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";ext="xlsx";}
   case "pdf"->{body=Exports.pdf("MDM Advance - "+name,r);type="application/pdf";ext="pdf";}
   default->{body=Exports.csv(r);type="text/csv";ext="csv";}}
  return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=mdm-"+name+"."+ext).contentType(MediaType.parseMediaType(type)).body(body);
 }
 @GetMapping("/search") public Map<String,Object> search(@RequestParam String q,HttpServletRequest req){
  User u=require(req,"dashboard","search");store.audit(u.username,"SEARCH","dashboard",null,null,q,null,req.getRemoteAddr());
  return Map.of("meters",rows("meters",q,null,null,20,u),"customers",rows("customers",q,null,null,20,u),"hierarchy",rows("hierarchy",q,null,null,20,u));
 }
 @GetMapping("/graphs") public Map<String,Object> graphs(HttpServletRequest req){
  require(req,"graphs","read");
  return Map.of(
   "daily_load",store.q("select date_trunc('day',reading_at)::date as day,round(avg(power_kw),2) avg_kw,round(max(power_kw),2) peak_kw,round(sum(energy_import_kwh),2) energy from mdm.reading_snapshot group by 1 order by 1"),
   "feeder_load",store.q("select h.name feeder,round(avg(r.power_kw),2) avg_kw,count(distinct m.id) meters from mdm.reading_snapshot r join mdm.meter m on m.id=r.meter_id join mdm.hierarchy_node h on h.id=m.hierarchy_node_id group by h.name"),
   "pmt_loading",store.q("select p.name,p.capacity_kva,p.installed_kva,round(100*p.installed_kva/nullif(p.capacity_kva,0),1) loading_pct from mdm.pmt p"),
   "alarm_categories",store.q("select category,count(*) total from mdm.alarm group by category"));
 }
 @GetMapping("/reports/summary") public Map<String,Object> reportSummary(HttpServletRequest req){
  require(req,"reports","read");
  return Map.of("billing",store.q("select msn,max(energy_import_kwh) import_kwh,max(energy_export_kwh) export_kwh,max(mdi_kw) mdi_kw,count(*) readings from mdm.reading_snapshot group by msn order by msn"),
   "communication",store.q("select live_status,count(*) meters from mdm.meter group by live_status"),
   "alarms",store.q("select severity,status,count(*) total from mdm.alarm group by severity,status"),
   "operations",store.q("select service,status,count(*) total from mdm.operation_log group by service,status order by service"));
 }

 // CRUD generic for main entities
 @PostMapping("/hierarchy") public Map<String,Object> createHierarchy(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"hierarchy","write");long id=store.insert("insert into mdm.hierarchy_node(parent_id,level,code,name) values(?,?,?,?)",lng(b.get("parent_id")),str(b.get("level")),str(b.get("code")),str(b.get("name")));
  store.audit(u.username,"CREATE","hierarchy",id,null,b.toString(),str(b.get("reason")),req.getRemoteAddr());return Map.of("id",id);
 }
 @PostMapping("/customers") public Map<String,Object> createCustomer(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"customers","write");long id=store.insert("insert into mdm.customer(reference_no,name,address,phone,email,hierarchy_node_id,connection_type,sanctioned_load_kw) values(?,?,?,?,?,?,?,?)",
   str(b.get("reference_no")),str(b.get("name")),str(b.get("address")),str(b.get("phone")),str(b.get("email")),lng(b.get("hierarchy_node_id")),str(b.get("connection_type")),dbl(b.get("sanctioned_load_kw")));
  store.audit(u.username,"CREATE","customers",id,null,b.toString(),null,req.getRemoteAddr());return Map.of("id",id);
 }
 @PostMapping("/pmt") public Map<String,Object> createPmt(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"pmt","write");long id=store.insert("insert into mdm.pmt(code,name,hierarchy_node_id,capacity_kva,installed_kva) values(?,?,?,?,?)",str(b.get("code")),str(b.get("name")),lng(b.get("hierarchy_node_id")),dbl(b.get("capacity_kva")),dbl(b.get("installed_kva")));
  store.audit(u.username,"CREATE","pmt",id,null,b.toString(),null,req.getRemoteAddr());return Map.of("id",id);
 }
 @DeleteMapping("/data/{name}/{id}") public Map<String,Object> delete(@PathVariable String name,@PathVariable long id,HttpServletRequest req){
  Dataset d=dataset(name);User u=requirePin(req,d.module,"delete");
  String table=switch(name){case "hierarchy"->"hierarchy_node";case "customers"->"customer";case "meters"->"meter";case "pmt"->"pmt";case "udil_profiles"->"udil_profile";case "users"->"app_user";default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Delete not supported for "+name);};
  int n=store.jdbc.update("delete from mdm."+table+" where id=?",id);
  store.audit(u.username,"DELETE",d.module,id,null,"deleted="+n,null,req.getRemoteAddr());return Map.of("deleted",n);
 }

 // UDIL profiles
 @PostMapping("/udil-profiles") public Map<String,Object> saveProfile(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"udil_profiles",b.get("id")==null?"write":"update");
  boolean def=Boolean.TRUE.equals(b.get("is_default"));if(def)store.jdbc.update("update mdm.udil_profile set is_default=false");
  long id;
  if(b.get("id")==null){
   id=store.insert("insert into mdm.udil_profile(name,base_url,username,password_enc,auth_code_enc,is_default,active) values(?,?,?,?,?,?,true)",
    str(b.get("name")),str(b.get("base_url")),str(b.get("username")),crypto.encrypt(str(b.get("password"))),crypto.encrypt(str(b.get("auth_code"))),def);
  }else{
   id=lng(b.get("id"));Map<String,Object>old=store.one("select * from mdm.udil_profile where id=?",id);
   String pass=b.get("password")==null||str(b.get("password")).isBlank()?str(old.get("password_enc")):crypto.encrypt(str(b.get("password")));
   String code=b.get("auth_code")==null||str(b.get("auth_code")).isBlank()?str(old.get("auth_code_enc")):crypto.encrypt(str(b.get("auth_code")));
   store.jdbc.update("update mdm.udil_profile set name=?,base_url=?,username=?,password_enc=?,auth_code_enc=?,is_default=?,private_key_enc=null,private_key_expires_at=null,updated_at=now() where id=?",
    str(b.get("name")),str(b.get("base_url")),str(b.get("username")),pass,code,def,id);
  }
  store.audit(u.username,"SAVE","udil_profiles",id,null,str(b.get("name"))+" "+str(b.get("base_url")),null,req.getRemoteAddr());
  return Map.of("id",id,"message","UDIL profile saved; password/auth code encrypted");
 }
 @PostMapping("/udil-profiles/{id}/test") public Map<String,Object> testProfile(@PathVariable long id,HttpServletRequest req)throws Exception{
  User u=requirePin(req,"udil_profiles","update");
  try{Map<String,Object>r=udil.authorize(udil.profile(id));store.audit(u.username,"TEST_CONNECTION","udil_profiles",id,null,"OK",null,req.getRemoteAddr());return r;}
  catch(Exception e){store.jdbc.update("update mdm.udil_profile set last_test_at=now(),last_test_status='FAILED',last_test_message=? where id=?",e.getMessage(),id);throw e;}
 }

 // Meter creation via UDIL (single + bulk CSV text)
 @PostMapping("/meters") public Map<String,Object> createMeter(@RequestBody Map<String,Object>b,HttpServletRequest req)throws Exception{
  User u=requirePin(req,"meters","write");
  Map<String,Object>result=createMeterInternal(b,u,req);
  return result;
 }
 @PostMapping("/meters/bulk") public Map<String,Object> bulkMeters(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"meters","write");String csv=str(b.get("csv"));List<Map<String,Object>>out=new ArrayList<>();
  for(String line:csv.split("\\R")){if(line.isBlank()||line.toLowerCase().startsWith("msn"))continue;String[]p=line.split(",");
   Map<String,Object>m=new HashMap<>();m.put("msn",p[0].trim());if(p.length>1)m.put("customer_reference",p[1].trim());if(p.length>2)m.put("manufacturer",p[2].trim());if(p.length>3)m.put("dds_type",p[3].trim());if(p.length>4)m.put("sim_number",p[4].trim());m.put("udil_profile_id",b.get("udil_profile_id"));
   try{out.add(createMeterInternal(m,u,req));}catch(Exception e){out.add(Map.of("msn",p[0],"error",e.getMessage()));}}
  return Map.of("results",out,"count",out.size());
 }
 private Map<String,Object> createMeterInternal(Map<String,Object>b,User u,HttpServletRequest req)throws Exception{
  String msn=str(b.get("msn")).replaceAll("[^0-9]","");
  if(msn.isBlank())throw new IllegalArgumentException("MSN required");
  Long custId=lng(b.get("customer_id"));
  if(custId==null&&b.get("customer_reference")!=null){Map<String,Object>c=store.one("select id from mdm.customer where reference_no=?",str(b.get("customer_reference")));if(c!=null)custId=num(c.get("id"));}
  Map<String,Object>existing=store.one("select id from mdm.meter where msn=?",msn);
  long meterId;
  if(existing==null){
   meterId=store.insert("insert into mdm.meter(msn,global_device_id,customer_id,pmt_id,hierarchy_node_id,manufacturer,manufacturer_code,meter_type,dds_type,model,phase,bidirectional,sim_number,status,live_status,installed_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,'ACTIVE','UNKNOWN',current_date)",
    msn,msn,custId,lng(b.get("pmt_id")),lng(b.get("hierarchy_node_id")),strOr(b.get("manufacturer"),"MicroTech"),intOr(b.get("manufacturer_code"),36),strOr(b.get("meter_type"),"Smart Meter"),strOr(b.get("dds_type"),"DDS-60"),strOr(b.get("model"),"AMI"),intOr(b.get("phase"),3),Boolean.TRUE.equals(b.get("bidirectional")),strOr(b.get("sim_number"),"03001112223"));
  }else meterId=num(existing.get("id"));
  // UDIL device_creation
  String txn="MDM-DVCR-"+System.currentTimeMillis()+"-"+msn;
  Map<String,String>p=new LinkedHashMap<>();
  p.put("device_identity","[{\"dsn\":\""+msn+"\",\"global_device_id\":\""+msn+"\"}]");
  p.put("device_type","3");p.put("communication_mode","2");p.put("bidirectional_device",Boolean.TRUE.equals(b.get("bidirectional"))?"1":"0");
  p.put("communication_type","1");p.put("initial_communication_time","01:00:00");p.put("communication_interval","15");
  p.put("phase",String.valueOf(intOr(b.get("phase"),3)));p.put("meter_type","3");p.put("mdi_reset_date","1");p.put("mdi_reset_time","00:00:00");
  p.put("sim_number",strOr(b.get("sim_number"),"03001112223"));p.put("sim_id","1");
  Map<String,Object>resp;String status="QUEUED";
  try{resp=udil.call(lng(b.get("udil_profile_id")),"device_creation",p,txn);status="1".equals(str(resp.get("status")))?"COMPLETED":"FAILED";}
  catch(Exception e){resp=Map.of("error",e.getMessage());status="FAILED";}
  store.jdbc.update("insert into mdm.operation_log(meter_id,msn,service,transaction_id,status,status_level,request_json,response_json,created_by) values(?,?,'device_creation',?,?,?,?,?,?)",
   meterId,msn,txn,status,"COMPLETED".equals(status)?5:1,json.writeValueAsString(p),json.writeValueAsString(resp),u.username);
  store.audit(u.username,"CREATE_METER_UDIL","meters",meterId,null,msn+" "+status,null,req.getRemoteAddr());
  return Map.of("id",meterId,"msn",msn,"udil_status",status,"transaction_id",txn,"response",resp);
 }

 // Operations: DCO/RCO, parameterization, load, on-demand etc via UDIL
 @PostMapping("/operations") public Map<String,Object> operation(@RequestBody Map<String,Object>b,HttpServletRequest req)throws Exception{
  String service=str(b.get("service"));
  String module=switch(service){case "aux_relay_operations"->"operations";case "sanctioned_load_control","load_shedding_scheduling"->"load_management";default->"parameterization";};
  User u=requirePin(req,module,"write");
  String msn=str(b.get("msn"));scopeMeter(u,msn);Map<String,Object>meter=store.one("select * from mdm.meter where msn=?",msn);
  if(meter==null)throw new IllegalArgumentException("Meter not found: "+msn);
  Map<String,String>p=new LinkedHashMap<>();
  boolean single=service.startsWith("on_demand");
  p.put("global_device_id",single?"\""+msn+"\"":"[\""+msn+"\"]");
  // copy extra params
  if(b.get("params") instanceof Map<?,?> extra)extra.forEach((k,v)->p.put(String.valueOf(k),String.valueOf(v)));
  // defaults per service
  LocalDateTime now=LocalDateTime.now();String dt=now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
  switch(service){
   case "aux_relay_operations"->p.putIfAbsent("relay_operate",strOr(b.get("relay_operate"),"0"));
   case "sanctioned_load_control"->{p.putIfAbsent("load_limit",strOr(b.get("load_limit"),"5"));if(b.get("load_limit_export")!=null){p.put("load_limit_export",str(b.get("load_limit_export")));p.put("enable_export_limit","1");}}
   case "load_shedding_scheduling"->{p.putIfAbsent("start_datetime",dt);p.putIfAbsent("end_datetime",now.plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));p.putIfAbsent("load_shedding_slabs","[{\"action_time\":\"18:00:00\",\"relay_operate\":\"0\"},{\"action_time\":\"19:00:00\",\"relay_operate\":\"1\"}]");}
   case "meter_data_sampling"->{p.putIfAbsent("activation_datetime",dt);p.putIfAbsent("data_type","INST");p.putIfAbsent("sampling_interval",strOr(b.get("sampling_interval"),"15"));p.putIfAbsent("sampling_initial_time","00:00:00");}
   case "activate_meter_optical_port"->{p.putIfAbsent("optical_port_on_datetime",dt);p.putIfAbsent("optical_port_off_datetime",now.plusHours(2).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));}
   case "update_mdi_reset_date"->{p.putIfAbsent("mdi_reset_date",strOr(b.get("mdi_reset_date"),"1"));p.putIfAbsent("mdi_reset_time","00:00:00");}
   case "update_ip_port"->{p.putIfAbsent("primary_ip_address",strOr(b.get("primary_ip_address"),"127.0.0.1"));p.putIfAbsent("secondary_ip_address","127.0.0.1");p.putIfAbsent("primary_port","4059");p.putIfAbsent("secondary_port","4059");}
   case "update_wake_up_sim_number"->p.putIfAbsent("wakeup_number_1",strOr(b.get("wakeup_number_1"),"03001112223"));
   case "update_meter_status"->p.putIfAbsent("meter_activation_status",strOr(b.get("meter_activation_status"),"1"));
   case "update_major_alarms"->p.putIfAbsent("major_alarms_list","[206,207,184,185,186,187,137,144,151,158]");
   case "on_demand_data_read"->{p.putIfAbsent("type",strOr(b.get("type"),"INST"));p.putIfAbsent("start_datetime",now.minusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));p.putIfAbsent("end_datetime",dt);}
   case "on_demand_parameter_read"->p.putIfAbsent("type",strOr(b.get("type"),"AUXR"));
   case "apms_tripping_events"->{p.putIfAbsent("type","OVFC");p.putIfAbsent("critical_event_threshold_limit","260");p.putIfAbsent("tripping_event_threshold_limit","280");p.putIfAbsent("critical_event_log_time","60");p.putIfAbsent("tripping_event_log_time","30");p.putIfAbsent("enable_tripping","1");}
   case "update_time_of_use"->{p.putIfAbsent("activation_datetime",dt);p.putIfAbsent("day_profile","[{\"name\":\"DAY1\",\"tariff_slabs\":[\"00:00\",\"18:00\",\"22:00\"]}]");p.putIfAbsent("week_profile","[{\"name\":\"WEEK1\",\"weekly_day_profile\":[\"DAY1\",\"DAY1\",\"DAY1\",\"DAY1\",\"DAY1\",\"DAY1\",\"DAY1\"]}]");p.putIfAbsent("season_profile","[{\"week_profile_name\":\"WEEK1\",\"start_date\":\"01-01\"}]");}
   default->{}
  }
  String txn="MDM-"+service.toUpperCase().substring(0,Math.min(4,service.length()))+"-"+System.currentTimeMillis();
  Map<String,Object>resp;String status;
  try{resp=udil.call(lng(b.get("udil_profile_id")),service,p,txn);status="1".equals(str(resp.get("status")))?"QUEUED":"FAILED";}
  catch(Exception e){resp=Map.of("error",e.getMessage());status="FAILED";}
  long opId=store.insert("insert into mdm.operation_log(meter_id,msn,service,transaction_id,status,status_level,request_json,response_json,reason,created_by) values(?,?,?,?,?,?,?,?,?,?)",
   meter.get("id"),msn,service,txn,status,"QUEUED".equals(status)?2:1,json.writeValueAsString(p),json.writeValueAsString(resp),str(b.get("reason")),u.username);
  if(service.equals("aux_relay_operations")&&"QUEUED".equals(status))
   store.jdbc.update("update mdm.meter set relay_status=? where msn=?","1".equals(p.get("relay_operate"))?"ON":"OFF",msn);
  store.audit(u.username,"OPERATION",module,opId,null,service+" "+msn+" "+status,str(b.get("reason")),req.getRemoteAddr());
  return Map.of("id",opId,"transaction_id",txn,"status",status,"response",resp);
 }
 @PostMapping("/operations/{id}/refresh-status") public Map<String,Object> refreshStatus(@PathVariable long id,HttpServletRequest req)throws Exception{
  User u=require(req,"operations","update");
  Map<String,Object>op=store.one("select * from mdm.operation_log where id=?",id);if(op==null)throw new IllegalArgumentException("Operation not found");
  Map<String,Object>resp=udil.status(null,str(op.get("transaction_id")));
  int level=extractLevel(resp);String status=level>=5?"COMPLETED":level>=2?"QUEUED":"PENDING";
  store.jdbc.update("update mdm.operation_log set status=?,status_level=?,response_json=?,updated_at=now() where id=?",status,level,json.writeValueAsString(resp),id);
  return Map.of("id",id,"status",status,"status_level",level,"response",resp);
 }
 private int extractLevel(Object o){
  if(o instanceof Map<?,?>m){for(Map.Entry<?,?>e:m.entrySet()){if(String.valueOf(e.getKey()).contains("status_level"))try{return Integer.parseInt(String.valueOf(e.getValue()));}catch(Exception ignored){}int v=extractLevel(e.getValue());if(v>0)return v;}}
  if(o instanceof List<?>l)for(Object x:l){int v=extractLevel(x);if(v>0)return v;}
  return 0;
 }

 @PostMapping("/sco-mco") public Map<String,Object> scoMco(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"sco_mco","write");
  String type=strOr(b.get("order_type"),"SCO");String no=type+"-"+System.currentTimeMillis()%1000000;
  long id=store.insert("insert into mdm.sco_mco(order_no,order_type,customer_id,old_meter_id,new_meter_id,status,reason,created_by) values(?,?,?,?,?,'PENDING',?,?)",
   no,type,lng(b.get("customer_id")),lng(b.get("old_meter_id")),lng(b.get("new_meter_id")),str(b.get("reason")),u.username);
  store.audit(u.username,"CREATE","sco_mco",id,null,no,null,req.getRemoteAddr());return Map.of("id",id,"order_no",no);
 }
 @PostMapping("/sco-mco/{id}/complete") public Map<String,Object> completeSco(@PathVariable long id,HttpServletRequest req){
  User u=require(req,"sco_mco","update");store.jdbc.update("update mdm.sco_mco set status='COMPLETED',completed_at=now() where id=?",id);
  store.audit(u.username,"COMPLETE","sco_mco",id,"PENDING","COMPLETED",null,req.getRemoteAddr());return Map.of("ok",true);
 }
 @PostMapping("/alarms/{id}/ack") public Map<String,Object> ack(@PathVariable long id,@RequestBody(required=false)Map<String,Object>b,HttpServletRequest req){
  User u=require(req,"alarms","update");boolean mute=b!=null&&Boolean.TRUE.equals(b.get("mute"));
  store.jdbc.update("update mdm.alarm set status=?,muted=?,acknowledged_by=?,acknowledged_at=now() where id=?",mute?"MUTED":"ACKNOWLEDGED",mute,u.username,id);
  store.audit(u.username,mute?"MUTE":"ACK","alarms",id,"ACTIVE",mute?"MUTED":"ACKNOWLEDGED",null,req.getRemoteAddr());return Map.of("ok",true);
 }
 @PostMapping("/users") public Map<String,Object> createUser(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"users","write");Map<String,Object>role=store.one("select id from mdm.app_role where name=?",strOr(b.get("role"),"VIEWER"));
  long id=store.insert("insert into mdm.app_user(login_code,username,password_hash,pin_hash,full_name,role_id,login_group_id) values(?,?,?,?,?,?,?)",strOr(b.get("login_code"),String.valueOf(1000+System.currentTimeMillis()%9000)),str(b.get("username")),Crypto.hashPassword(strOr(b.get("password"),"change123")),Crypto.hashPassword(strOr(b.get("pin"),"1234")),str(b.get("full_name")),role.get("id"),lng(b.get("login_group_id")));
  store.audit(u.username,"CREATE","users",id,null,str(b.get("username")),null,req.getRemoteAddr());return Map.of("id",id);
 }
 @GetMapping("/roles/permissions") public Map<String,Object> rolePerms(HttpServletRequest req){
  require(req,"users","read");Map<String,Object>out=new LinkedHashMap<>();
  for(Map<String,Object>r:store.q("select * from mdm.app_role order by id"))out.put(str(r.get("name")),store.permissions(num(r.get("id"))));
  return out;
 }
 @PostMapping("/roles/permissions") public Map<String,Object> savePerms(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"users","update");Map<String,Object>role=store.one("select id from mdm.app_role where name=?",str(b.get("role")));
  if(role==null)throw new IllegalArgumentException("Role not found");
  if(b.get("permissions") instanceof Map<?,?> perms)perms.forEach((mod,val)->{
   if(val instanceof Map<?,?>p)store.jdbc.update("update mdm.role_permission set can_read=?,can_write=?,can_update=?,can_delete=?,can_search=?,can_export=? where role_id=? and module=?",
    Boolean.TRUE.equals(p.get("read")),Boolean.TRUE.equals(p.get("write")),Boolean.TRUE.equals(p.get("update")),Boolean.TRUE.equals(p.get("delete")),Boolean.TRUE.equals(p.get("search")),Boolean.TRUE.equals(p.get("export")),role.get("id"),String.valueOf(mod));
  });
  store.audit(u.username,"UPDATE_PERMISSIONS","users",role.get("id"),null,str(b.get("role")),null,req.getRemoteAddr());return Map.of("ok",true);
 }

 @PostMapping("/hierarchy/{id}") public Map<String,Object> updateHierarchy(@PathVariable long id,@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"hierarchy","update");Map<String,Object>old=store.one("select * from mdm.hierarchy_node where id=?",id);
  if(old==null)throw new IllegalArgumentException("Hierarchy node not found");
  Set<Long>nodes=cNodes(u);if(nodes!=null&&!nodes.contains(id))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"C_GROUP: node group se bahar hai");
  store.jdbc.update("update mdm.hierarchy_node set parent_id=?,level=?,code=?,name=?,active=? where id=?",
   b.containsKey("parent_id")?lng(b.get("parent_id")):old.get("parent_id"),strOr(b.get("level"),str(old.get("level"))),strOr(b.get("code"),str(old.get("code"))),strOr(b.get("name"),str(old.get("name"))),b.get("active")==null?old.get("active"):b.get("active"),id);
  store.audit(u.username,"UPDATE","hierarchy",id,old.toString(),b.toString(),str(b.get("reason")),req.getRemoteAddr());return Map.of("id",id);
 }
 @GetMapping("/groups") public Map<String,Object> groups(HttpServletRequest req){
  User u=require(req,"groups","read");store.audit(u.username,"READ","groups",null,null,null,null,req.getRemoteAddr());
  Map<String,Object>m=new LinkedHashMap<>();
  m.put("c_groups",store.q("select g.*,count(d.id) details from mdm.cs_group g left join mdm.cs_group_details d on d.cs_group_id=g.id group by g.id order by g.id"));
  m.put("m_groups",store.q("select g.*,count(d.id) details from mdm.meter_group g left join mdm.meter_group_details d on d.meter_group_id=g.id group by g.id order by g.id"));
  m.put("r_groups",store.q("select g.*,count(d.id) details from mdm.rights_group g left join mdm.rights_group_details d on d.rights_group_id=g.id group by g.id order by g.id"));
  m.put("n_groups",store.q("select g.*,count(d.id) details from mdm.nav_group g left join mdm.nav_group_details d on d.nav_group_id=g.id group by g.id order by g.id"));
  m.put("login_groups",store.q("select lg.*,c.name c_group_name,mg.name m_group_name,r.name r_group_name,n.name n_group_name from mdm.login_group lg left join mdm.cs_group c on c.id=lg.cs_group_id left join mdm.meter_group mg on mg.id=lg.meter_group_id left join mdm.rights_group r on r.id=lg.rights_group_id left join mdm.nav_group n on n.id=lg.nav_group_id order by lg.id"));
  m.put("users",store.q("select u.id,u.login_code,u.username,u.full_name,r.name role,lg.name login_group from mdm.app_user u join mdm.app_role r on r.id=u.role_id left join mdm.login_group lg on lg.id=u.login_group_id order by u.id"));
  m.put("hierarchy",store.q("select id,parent_id,level,code,name from mdm.hierarchy_node order by id"));
  m.put("meters",store.q("select id,msn,manufacturer,dds_type from mdm.meter order by msn"));
  m.put("modules",Store.MODULES);
  return m;
 }
 @PostMapping("/groups") public Map<String,Object> saveGroup(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"groups","write");String type=str(b.get("type")).toUpperCase();String name=str(b.get("name"));
  if(name.isBlank())throw new IllegalArgumentException("Group name required");
  long id;
  switch(type){
   case "C"->{id=store.insert("insert into mdm.cs_group(name,description) values(?,?)",name,str(b.get("description")));
    for(Object n:list(b.get("node_ids")))store.jdbc.update("insert into mdm.cs_group_details(cs_group_id,hierarchy_node_id) values(?,?) on conflict do nothing",id,lng(n));}
   case "M"->{id=store.insert("insert into mdm.meter_group(name,description) values(?,?)",name,str(b.get("description")));
    for(Object n:list(b.get("meter_ids")))store.jdbc.update("insert into mdm.meter_group_details(meter_group_id,meter_id) values(?,?) on conflict do nothing",id,lng(n));}
   case "R"->{id=store.insert("insert into mdm.rights_group(name,description) values(?,?)",name,str(b.get("description")));
    Map<?,?>perms=b.get("permissions") instanceof Map<?,?>mm?mm:Map.of();
    for(String mod:Store.MODULES){Map<?,?>p=perms.get(mod) instanceof Map<?,?>mm?mm:Map.of();
     store.jdbc.update("insert into mdm.rights_group_details(rights_group_id,module,can_read,can_write,can_update,can_delete,can_search,can_export) values(?,?,?,?,?,?,?,?)",id,mod,Boolean.TRUE.equals(p.get("read")),Boolean.TRUE.equals(p.get("write")),Boolean.TRUE.equals(p.get("update")),Boolean.TRUE.equals(p.get("delete")),Boolean.TRUE.equals(p.get("search")),Boolean.TRUE.equals(p.get("export")));}}
   case "N"->{id=store.insert("insert into mdm.nav_group(name,description) values(?,?)",name,str(b.get("description")));
    Set<String>vis=new HashSet<>();for(Object n:list(b.get("modules")))vis.add(str(n));
    for(String mod:Store.MODULES)store.jdbc.update("insert into mdm.nav_group_details(nav_group_id,module,visible,can_pdf,can_excel) values(?,?,?,?,?)",id,mod,vis.contains(mod),vis.contains(mod),vis.contains(mod));}
   case "LOGIN"->id=store.insert("insert into mdm.login_group(name,cs_group_id,meter_group_id,rights_group_id,nav_group_id) values(?,?,?,?,?)",name,lng(b.get("cs_group_id")),lng(b.get("meter_group_id")),lng(b.get("rights_group_id")),lng(b.get("nav_group_id")));
   default->throw new IllegalArgumentException("type C/M/R/N/LOGIN hona chahiye");
  }
  store.audit(u.username,"CREATE_GROUP","groups",id,null,type+" "+name,str(b.get("reason")),req.getRemoteAddr());
  return Map.of("id",id,"type",type,"name",name);
 }
 @PostMapping("/groups/assign") public Map<String,Object> assignGroup(@RequestBody Map<String,Object>b,HttpServletRequest req){
  User u=requirePin(req,"groups","update");
  Map<String,Object>old=store.one("select username,login_group_id from mdm.app_user where id=?",lng(b.get("user_id")));
  if(old==null)throw new IllegalArgumentException("User not found");
  store.jdbc.update("update mdm.app_user set login_group_id=? where id=?",lng(b.get("login_group_id")),lng(b.get("user_id")));
  store.audit(u.username,"ASSIGN_LOGIN_GROUP","groups",b.get("user_id"),str(old.get("login_group_id")),str(b.get("login_group_id")),str(b.get("reason")),req.getRemoteAddr());
  return Map.of("ok",true);
 }
 private List<Object> list(Object o){return o instanceof List<?>l?new ArrayList<>(l):List.of();}
 @GetMapping("/shared-db/status") public Map<String,Object> shared(HttpServletRequest req){
  User du=require(req,"dashboard","read");store.audit(du.username,"READ","dashboard",null,null,null,null,req.getRemoteAddr());Map<String,Object>m=new LinkedHashMap<>();Set<String>allowedMsns=mMsns(du);
  for(String t:List.of("mdc.meter_visuals","mdc.instantaneous_data","mdc.billing_data","mdc.load_profile_data","mdc.events","mdc.meter_command")){
   try{m.put(t,store.one("select count(*) c from "+t).get("c"));}catch(Exception e){m.put(t,"not available");}
  }
  return m;
 }
 private static String str(Object o){return o==null?"":String.valueOf(o);}
 private static String strOr(Object o,String d){String s=str(o);return s.isBlank()?d:s;}
 private static long num(Object o){return o==null?0:((Number)o).longValue();}
 private static Long lng(Object o){if(o==null||str(o).isBlank())return null;return Long.parseLong(str(o).split("\\.")[0]);}
 private static int intOr(Object o,int d){try{return Integer.parseInt(str(o));}catch(Exception e){return d;}}
 private static Double dbl(Object o){try{return Double.parseDouble(str(o));}catch(Exception e){return null;}}
}
