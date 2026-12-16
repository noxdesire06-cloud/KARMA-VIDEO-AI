package org.karma.work;
import org.json.*;
/** Bounded repair loop; expected result is supplied independently by the caller. */
public final class ProgramRepair {
 public interface Generator { String generate(String feedback)throws Exception; }
 public static JSONObject run(Generator generator,long expected,int attempts,long deadline)throws Exception{
   if(attempts<1||attempts>3)throw new IllegalArgumentException("Attempt limit");
   String feedback="Return only a JSON array of set/add/subtract/multiply integer operations.";
   for(int i=1;i<=attempts;i++){
     if(Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0)throw new java.util.concurrent.TimeoutException();
     String source=generator.generate(feedback);
     if(System.nanoTime()-deadline>=0)throw new java.util.concurrent.TimeoutException();
     try{
       long actual=SafeProgram.run(source);
       if(actual==expected)return new JSONObject().put("status","passed").put("attempts",i).put("actual",actual).put("expected",expected).put("program",new JSONArray(source));
       feedback="Independent test failed: actual "+actual+", expected "+expected+". Return corrected JSON array only.";
     }catch(JSONException|IllegalArgumentException|ArithmeticException e){
       feedback="Program rejected: "+e.getClass().getSimpleName()+". Return valid bounded integer operations only.";
     }
   }
   return new JSONObject().put("status","blocked").put("attempts",attempts);
 }
}
