package com.mti.mdm;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class MdmUnitTest{
 @Test void cryptoRoundTrip(){Crypto c=new Crypto("test-key");String e=c.encrypt("secret-code");assertNotEquals("secret-code",e);assertEquals("secret-code",c.decrypt(e));}
 @Test void passwordHash(){String h=Crypto.hashPassword("admin123");assertTrue(Crypto.passwordMatches("admin123",h));assertFalse(Crypto.passwordMatches("wrong",h));}
 @Test void exports()throws Exception{List<Map<String,Object>>r=List.of(Map.of("msn","361","status","LIVE"));
  assertTrue(new String(Exports.csv(r)).contains("361"));assertTrue(Exports.xlsx(r).length>500);assertTrue(new String(Exports.pdf("T",r)).startsWith("%PDF"));}
 @Test void modulesComplete(){assertTrue(Store.MODULES.containsAll(List.of("udil_profiles","operations","sco_mco","pmt","users","audit")));}
}
