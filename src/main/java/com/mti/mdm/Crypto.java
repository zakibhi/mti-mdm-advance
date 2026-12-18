package com.mti.mdm;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
@Component
public class Crypto {
 private final SecretKeySpec key; private final SecureRandom random=new SecureRandom();
 public Crypto(@Value("${mdm.encryption-key}") String secret){
  try{byte[] h=MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));key=new SecretKeySpec(h,"AES");}
  catch(Exception e){throw new IllegalStateException(e);}
 }
 public String encrypt(String plain){
  if(plain==null||plain.isEmpty())return null;
  try{byte[] iv=new byte[12];random.nextBytes(iv);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));byte[] out=c.doFinal(plain.getBytes(StandardCharsets.UTF_8));byte[] all=new byte[iv.length+out.length];System.arraycopy(iv,0,all,0,iv.length);System.arraycopy(out,0,all,iv.length,out.length);return Base64.getEncoder().encodeToString(all);}
  catch(Exception e){throw new IllegalStateException("encryption failed",e);}
 }
 public String decrypt(String enc){
  if(enc==null||enc.isBlank())return null;
  try{byte[] all=Base64.getDecoder().decode(enc);byte[] iv=new byte[12];System.arraycopy(all,0,iv,0,12);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));return new String(c.doFinal(all,12,all.length-12),StandardCharsets.UTF_8);}
  catch(Exception e){throw new IllegalStateException("decryption failed",e);}
 }
 public static String hashPassword(String password){
  try{byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);MessageDigest d=MessageDigest.getInstance("SHA-256");d.update(salt);byte[] h=d.digest(password.getBytes(StandardCharsets.UTF_8));return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(h);}
  catch(Exception e){throw new IllegalStateException(e);}
 }
 public static boolean passwordMatches(String password,String stored){
  try{
   if(stored!=null&&stored.startsWith("md5:")){ // imported legacy hash, upgrade on next change
    byte[] h=MessageDigest.getInstance("MD5").digest(password.getBytes(StandardCharsets.UTF_8));
    StringBuilder sb=new StringBuilder();for(byte b:h)sb.append(String.format("%02x",b));
    return MessageDigest.isEqual(sb.toString().getBytes(StandardCharsets.UTF_8),stored.substring(4).toLowerCase().getBytes(StandardCharsets.UTF_8));}
   String[] p=stored.split(":");byte[] salt=Base64.getDecoder().decode(p[0]);MessageDigest d=MessageDigest.getInstance("SHA-256");d.update(salt);byte[] h=d.digest(password.getBytes(StandardCharsets.UTF_8));return MessageDigest.isEqual(h,Base64.getDecoder().decode(p[1]));}
  catch(Exception e){return false;}
 }
}
