package ai.karma.video;
import android.content.Context;
import java.io.File;
import com.mobilei2v.mnn.KarmaMnnBridge;
import com.mobilei2v.mnn.KarmaSdInference;
final class LocalImageEngine {
 static String readiness(Context c) {
  if (!KarmaMnnBridge.isAvailable()) return "Bibliothèques natives indisponibles";
  File d=new File(c.getFilesDir(),"models/sd15");
  for(String n:new String[]{"tokenizer.mtok","text_encoder.mnn","unet.mnn","vae_decoder.mnn"}) {
   File f=new File(d,n);
   if(!f.isFile()||f.length()==0) return "Modèle manquant : "+n;
   if(n.endsWith(".mnn")&&f.length()<1048576 && new File(d,n+".weight").length()<1024) return "Poids manquants : "+n;
  }
  return "";
 }
 static synchronized File generate(Context c,String prompt) throws Exception {
  String error=readiness(c); if(!error.isEmpty()) throw new IllegalStateException(error);
  if(prompt==null||prompt.trim().isEmpty()||prompt.length()>4000) throw new IllegalArgumentException("Description invalide");
  File d=new File(c.getFilesDir(),"models/sd15"), out=new File(c.getFilesDir(),"generated_sd15");
  if(!out.isDirectory()&&!out.mkdirs()) throw new java.io.IOException("Dossier inaccessible");
  KarmaSdInference.Config cfg=new KarmaSdInference.Config();
  cfg.unetPath=new File(d,"unet.mnn").getAbsolutePath();
  cfg.vaePath=new File(d,"vae_decoder.mnn").getAbsolutePath();
  cfg.outputPng=new File(out,java.util.UUID.randomUUID()+".png").getAbsolutePath();
  cfg.steps=12; cfg.alphasCumprod=new float[1000]; cfg.timesteps=new int[cfg.steps];
  double a=1; for(int i=0;i<1000;i++){double b=Math.sqrt(.00085)+(Math.sqrt(.012)-Math.sqrt(.00085))*i/999.;a*=1-b*b;cfg.alphasCumprod[i]=(float)a;}
  for(int i=0;i<cfg.steps;i++)cfg.timesteps[i]=(cfg.steps-i-1)*(1000/cfg.steps);
  return KarmaSdInference.generatePrompt(cfg,new File(d,"tokenizer.mtok").getAbsolutePath(),new File(d,"text_encoder.mnn").getAbsolutePath(),"blurry, distorted",prompt);
 }
}
