package org.karma.work;
import java.io.File;
import java.util.UUID;
import org.json.JSONObject;

/** Saves a model proposal as an explicitly unexecuted artifact and verifies the stored bytes. */
public final class ProposalArtifact {
 public static String save(Workspace workspace,String proposal)throws Exception{
   String name="proposal-"+UUID.randomUUID().toString()+".md";
   String body="# Proposition IA — non exécutée\n\n"+proposal;
   File file=workspace.create(name,body);
   if(!body.equals(workspace.read(name)))throw new java.io.IOException("Readback mismatch");
   long deadline=System.nanoTime()+15000000000L;
   String proof=LocalAudit.inspect(file,deadline);
   if(!LocalAudit.verify(file,proof,deadline))throw new java.io.IOException("Digest mismatch");
   return new JSONObject().put("filename",name).put("status","proposal_saved_not_executed").put("proof",new JSONObject(proof)).toString();
 }
}
