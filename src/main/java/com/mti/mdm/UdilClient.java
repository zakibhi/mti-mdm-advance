package com.mti.mdm;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
@Component
public class UdilClient {
 private final Store store; private final Crypto crypto; private final ObjectMapper json=new ObjectMapper();
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).proxy(HttpClient.Builder.NO_PROXY).build();
 public UdilClient(Store store,Crypto crypto){this.store=store;this.crypto=crypto;}
 public Map<String,Object> profile(Long id){
  Map<String,Object> p=id==null?store.one("select * from mdm.udil_profile where active=true order by is_default desc,id limit 1")
    :store.one("select * from mdm.udil_profile where id=?",id);
  if(p==null)throw new IllegalStateException("No active UDIL profile. Add UDIL profile first.");
  return p;
 }
 public Map<String,Object> authorize(Map<String,Object> p)throws Exception{
  String url=base(p)+"/authorization_service";
  HttpRequest req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
   .header("username",str(p.get("username"))).header("password",crypto.decrypt(str(p.get("password_enc"))))
   .header("code",crypto.decrypt(str(p.get("auth_code_enc"))))
   .header("Content-Type","application/x-www-form-urlencoded")
   .POST(HttpRequest.BodyPublishers.ofString("")).build();
  HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString());
  Map<String,Object> body=parse(res.body());
  if(res.statusCode()>=300||body.get("privatekey")==null)throw new IllegalStateException("UDIL authorization failed HTTP "+res.statusCode()+": "+body.getOrDefault("message",res.body()));
  Instant exp=Instant.now().plus(Duration.ofMinutes(30));
  store.jdbc.update("update mdm.udil_profile set private_key_enc=?,private_key_expires_at=?,last_test_at=now(),last_test_status='OK',last_test_message='Authorization successful',updated_at=now() where id=?",
    crypto.encrypt(str(body.get("privatekey"))),Timestamp.from(exp),p.get("id"));
  p.put("private_key_enc",crypto.encrypt(str(body.get("privatekey"))));p.put("private_key_expires_at",Timestamp.from(exp));
  return Map.of("status","OK","message","Authorization successful; private key stored encrypted","private_key_expires_at",exp.toString());
 }
 public String privateKey(Map<String,Object> p)throws Exception{
  Object exp=p.get("private_key_expires_at");
  boolean valid=p.get("private_key_enc")!=null&&exp!=null&&((Timestamp)exp).toInstant().isAfter(Instant.now().plusSeconds(30));
  if(!valid){authorize(p);p=profile(((Number)p.get("id")).longValue());}
  return crypto.decrypt(str(p.get("private_key_enc")));
 }
 public Map<String,Object> call(Long profileId,String service,Map<String,String> params,String transactionId)throws Exception{
  Map<String,Object> p=profile(profileId);
  Map<String,String> form=new LinkedHashMap<>(params);
  form.putIfAbsent("request_datetime",LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
  String body=form.entrySet().stream().map(e->enc(e.getKey())+"="+enc(e.getValue()==null?"":e.getValue())).reduce((a,b)->a+"&"+b).orElse("");
  HttpRequest req=HttpRequest.newBuilder(URI.create(base(p)+"/"+service)).timeout(Duration.ofSeconds(30))
   .header("Content-Type","application/x-www-form-urlencoded").header("privatekey",privateKey(p)).header("transactionid",transactionId)
   .POST(HttpRequest.BodyPublishers.ofString(body)).build();
  HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString());
  Map<String,Object> out=parse(res.body());out.put("_http_status",res.statusCode());out.put("_transaction_id",transactionId);out.put("_service",service);
  return out;
 }
 public Map<String,Object> status(Long profileId,String transactionId)throws Exception{
  return call(profileId,"transaction_status",Map.of(),transactionId);
 }
 private String base(Map<String,Object> p){String u=str(p.get("base_url")).trim();while(u.endsWith("/"))u=u.substring(0,u.length()-1);return u;}
 private Map<String,Object> parse(String s){try{return json.readValue(s,new TypeReference<LinkedHashMap<String,Object>>(){});}catch(Exception e){Map<String,Object>m=new LinkedHashMap<>();m.put("raw",s);return m;}}
 private static String enc(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
 private static String str(Object o){return o==null?"":String.valueOf(o);}
}
