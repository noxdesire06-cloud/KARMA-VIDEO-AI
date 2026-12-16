package org.karma.work;
import java.io.File;
import org.json.JSONObject;

/** Explicit allowlist: model proposals cannot invoke arbitrary code or shell commands. */
public final class MissionExecutor {
 private final File apk;
 public MissionExecutor(File apk){this.apk=apk;}
 public String execute(String project,String stage,long deadline)throws Exception{
   if(!"audit".equals(stage))return null;
   return LocalAudit.inspect(apk,deadline);
 }
 public boolean verify(String project,String stage,String proof)throws Exception{
   if(!"audit".equals(stage))return false;
   return LocalAudit.verify(apk,proof,System.nanoTime()+15000000000L);
 }
 public MissionLoop.Result run(MissionStore store,MissionLoop.Cancellation cancellation)throws Exception{
   String fingerprint=new JSONObject(LocalAudit.inspect(apk,System.nanoTime()+15000000000L)).getString("sha256");
   return MissionLoop.run("self-audit:"+fingerprint,store,this::execute,this::verify,cancellation,12,45000);
 }
}
