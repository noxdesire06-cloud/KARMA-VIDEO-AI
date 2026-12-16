package org.karma.work;
import org.json.*;
/** Executes only bounded declarative arithmetic; no shell, reflection or network. */
public final class SafeProgram {
 public static long run(String source)throws JSONException{
   if(source==null||source.length()>8192)throw new IllegalArgumentException("Program size");
   JSONArray ops=new JSONArray(source);
   if(ops.length()>64)throw new IllegalArgumentException("Operation limit");
   long value=0;
   for(int i=0;i<ops.length();i++){
     JSONObject op=ops.getJSONObject(i);
     if(op.length()!=2)throw new IllegalArgumentException("Unexpected fields");
     Object operand=op.get("value");
     if(!(operand instanceof Integer||operand instanceof Long))throw new IllegalArgumentException("Integer required");
     long n=((Number)operand).longValue();
     switch(op.getString("op")){
       case "set":value=n;break;
       case "add":value=Math.addExact(value,n);break;
       case "subtract":value=Math.subtractExact(value,n);break;
       case "multiply":value=Math.multiplyExact(value,n);break;
       default:throw new IllegalArgumentException("Unsupported operation");
     }
   }
   return value;
 }
 public static boolean test(String source,long expected)throws JSONException{return run(source)==expected;}
}
