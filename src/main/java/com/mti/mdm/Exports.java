package com.mti.mdm;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
public final class Exports {
 private Exports(){}
 public static byte[] csv(List<Map<String,Object>> rows){
  if(rows.isEmpty())return "No data\n".getBytes(StandardCharsets.UTF_8);
  StringBuilder b=new StringBuilder();
  List<String> cols=new ArrayList<>(rows.get(0).keySet());
  b.append(String.join(",",cols.stream().map(Exports::q).toList())).append("\n");
  for(Map<String,Object>r:rows)b.append(String.join(",",cols.stream().map(c->q(str(r.get(c)))).toList())).append("\n");
  return b.toString().getBytes(StandardCharsets.UTF_8);
 }
 public static byte[] xlsx(List<Map<String,Object>> rows)throws Exception{
  List<String> cols=rows.isEmpty()?List.of("No data"):new ArrayList<>(rows.get(0).keySet());
  StringBuilder sheet=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
  sheet.append(rowXml(1,cols));
  for(int i=0;i<rows.size();i++){int ri=i;sheet.append(rowXml(i+2,cols.stream().map(c->str(rows.get(ri).get(c))).toList()));}
  sheet.append("</sheetData></worksheet>");
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  try(ZipOutputStream z=new ZipOutputStream(out)){
   put(z,"[Content_Types].xml","<?xml version=\"1.0\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
   put(z,"_rels/.rels","<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
   put(z,"xl/workbook.xml","<?xml version=\"1.0\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"MDM Export\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
   put(z,"xl/_rels/workbook.xml.rels","<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
   put(z,"xl/worksheets/sheet1.xml",sheet.toString());
  }
  return out.toByteArray();
 }
 public static byte[] pdf(String title,List<Map<String,Object>> rows){
  List<String> lines=new ArrayList<>();lines.add(title);lines.add("");
  if(!rows.isEmpty()){lines.add(String.join(" | ",rows.get(0).keySet()));for(Map<String,Object>r:rows)lines.add(String.join(" | ",r.values().stream().map(Exports::str).toList()));}
  else lines.add("No data");
  StringBuilder content=new StringBuilder("BT /F1 8 Tf 36 800 Td 11 TL ");
  for(String line:lines){String s=line.length()>150?line.substring(0,150):line;content.append("(").append(s.replace("\\","\\\\").replace("(","\\(").replace(")","\\)")).append(") Tj T* ");}
  content.append("ET");
  String stream=content.toString();
  String pdf="%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 842 595]/Resources<</Font<</F1 4 0 R>>>>/Contents 5 0 R>>endobj\n4 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj\n5 0 obj<</Length "+stream.getBytes(StandardCharsets.UTF_8).length+">>stream\n"+stream+"\nendstream endobj\ntrailer<</Root 1 0 R>>\n%%EOF";
  return pdf.getBytes(StandardCharsets.UTF_8);
 }
 private static String rowXml(int n,List<String> vals){StringBuilder b=new StringBuilder("<row r=\""+n+"\">");for(int i=0;i<vals.size();i++)b.append("<c r=\"").append(col(i)).append(n).append("\" t=\"inlineStr\"><is><t>").append(xml(vals.get(i))).append("</t></is></c>");return b.append("</row>").toString();}
 private static String col(int i){String s="";i++;while(i>0){int r=(i-1)%26;s=(char)('A'+r)+s;i=(i-1)/26;}return s;}
 private static void put(ZipOutputStream z,String n,String v)throws Exception{z.putNextEntry(new ZipEntry(n));z.write(v.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
 private static String q(String s){return "\""+s.replace("\"","\"\"")+"\"";}
 private static String xml(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
 private static String str(Object o){return o==null?"":String.valueOf(o);}
}
