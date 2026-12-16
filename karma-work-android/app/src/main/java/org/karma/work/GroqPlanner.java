package org.karma.work;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Generates proposals only; never treats model output as verified execution evidence. */
public final class GroqPlanner {
 public String propose(String token,String project,String stage,long deadlineNanos) throws Exception {
   if(token==null||token.trim().isEmpty()||project==null||project.length()>2000||stage==null||stage.length()>80)throw new IllegalArgumentException();
   long remaining=(deadlineNanos-System.nanoTime())/1000000L;
   if(remaining<1000)throw new java.util.concurrent.TimeoutException();
   HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.groq.com/openai/v1/chat/completions").openConnection();
   try{
     c.setInstanceFollowRedirects(false);c.setConnectTimeout((int)Math.min(10000,remaining/2));c.setReadTimeout((int)Math.min(20000,remaining/2));
     c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/json");
     JSONObject body=new JSONObject().put("model","openai/gpt-oss-120b").put("max_completion_tokens",1024)
       .put("messages",new JSONArray().put(new JSONObject().put("role","system").put("content","Propose a bounded next development action and independent acceptance test. Do not claim execution or access to tools. No paid actions, secrets or production changes."))
       .put(new JSONObject().put("role","user").put("content",new JSONObject().put("project",project).put("stage",stage).toString())));
     try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
     int code=c.getResponseCode();if(code!=200)throw new IOException("Provider HTTP "+code);
     try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
       byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(System.nanoTime()-deadlineNanos>=0)throw new java.util.concurrent.TimeoutException();if(out.size()+n>65536)throw new IOException("Response too large");out.write(buf,0,n);}
       JSONObject choice=new JSONObject(out.toString("UTF-8")).getJSONArray("choices").getJSONObject(0);
       if(!"stop".equals(choice.optString("finish_reason")))throw new IOException("Incomplete proposal");
       String proposal=choice.getJSONObject("message").getString("content").trim();if(proposal.isEmpty())throw new IOException("Empty proposal");return proposal;
     }
   }finally{c.disconnect();}
 }
}
