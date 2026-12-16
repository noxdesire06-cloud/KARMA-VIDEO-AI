package org.karma.work;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Real, read-only local audit; no model-generated proof and no arbitrary commands. */
public final class LocalAudit {
 private static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();}
 public static String inspect(File file,long deadline) throws Exception {
   if(!file.isFile())throw new IOException("Not a regular file");
   MessageDigest md=MessageDigest.getInstance("SHA-256");long size=0;
   try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
     if(Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0)throw new java.util.concurrent.TimeoutException();
     size+=n;if(size>100L*1024*1024)throw new IOException("Audit size limit");md.update(buf,0,n);
   }}
   return new JSONObject().put("kind","local-file-sha256").put("bytes",size).put("sha256",hex(md.digest())).toString();
 }
 public static boolean verify(File file,String evidence,long deadline)throws Exception {
   JSONObject a=new JSONObject(evidence),b=new JSONObject(inspect(file,deadline));
   return "local-file-sha256".equals(a.optString("kind"))&&a.getLong("bytes")==b.getLong("bytes")&&MessageDigest.isEqual(a.getString("sha256").getBytes(StandardCharsets.US_ASCII),b.getString("sha256").getBytes(StandardCharsets.US_ASCII));
 }
}
