package org.karma.work;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.text.InputType;
import android.view.WindowManager;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.json.JSONObject;
public class MainActivity extends Activity {
 private EditText key; private CheckBox free; private Button test; private TextView status;
 @Override public void onCreate(Bundle b) { super.onCreate(b);
 getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
 LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(32,64,32,32);
 TextView title=new TextView(this); title.setText("KARMA WORK — Groq"); title.setTextSize(26); l.addView(title);
 key=new EditText(this); key.setHint("Clé API Groq"); key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD); key.setSaveEnabled(false); key.setImportantForAutofill(2); l.addView(key);
 free=new CheckBox(this); free.setText("Je confirme utiliser le forfait gratuit Groq"); l.addView(free);
 test=new Button(this); test.setText("Tester la connexion"); l.addView(test);
 status=new TextView(this); status.setText("Clé conservée uniquement en mémoire. Audit local et planification disponibles."); l.addView(status); ScrollView scroll=new ScrollView(this);scroll.addView(l);setContentView(scroll);
 test.setOnClickListener(v->start());
 Button audit=new Button(this);audit.setText("Mission locale : audit et vérification");l.addView(audit);
 audit.setOnClickListener(v->runLocalAudit(audit));
 EditText mission=new EditText(this);mission.setHint("Objectif de développement (sans données privées)");l.addView(mission);
 Button plan=new Button(this);plan.setText("Préparer une mission avec Groq");l.addView(plan);
 plan.setOnClickListener(v->{
   String goal=mission.getText().toString().trim();
   String token=key.getText().toString().trim();
   if(goal.isEmpty()||goal.length()>2000||token.isEmpty()||!free.isChecked()){status.setText("Objectif, clé et confirmation gratuite requis.");return;}
   if(!reserveQuota()){status.setText("Quota local atteint ou indisponible.");return;}
   key.setText("");plan.setEnabled(false);test.setEnabled(false);status.setText("Planification en cours…");
   new Thread(()->{
     String result;
     try{result="Proposition non exécutée :\n"+new GroqPlanner().propose(token,goal,"audit",System.nanoTime()+45000000000L);}
     catch(Exception e){result="Planification bloquée : "+e.getClass().getSimpleName();}
     final String message=result;runOnUiThread(()->{if(!isDestroyed()){status.setText(message);plan.setEnabled(true);test.setEnabled(true);}});
   }).start();
 });
 }
 private boolean reserveQuota(){
   String day=java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
   android.content.SharedPreferences p=getSharedPreferences("quota",0);
   int used=day.equals(p.getString("day",""))?p.getInt("used",0):0;
   return used<3&&p.edit().putString("day",day).putInt("used",used+1).commit();
 }
 private void runLocalAudit(Button button){
   button.setEnabled(false);status.setText("Audit local en cours…");
   new Thread(()->{
     String result;
     try(MissionStore store=new MissionStore(this)){
       java.io.File apk=new java.io.File(getApplicationInfo().sourceDir);
       long deadline=System.nanoTime()+30000000000L;
       String proof=LocalAudit.inspect(apk,deadline);
       if(!LocalAudit.verify(apk,proof,deadline))throw new java.io.IOException("Verification failed");
       String project="self-audit:"+new JSONObject(proof).getString("sha256");
       int checkpoint=store.checkpoint(project);
       if(checkpoint==0&&!store.advance(project,0,proof))throw new java.io.IOException("Checkpoint conflict");
       result="Audit réel vérifié et enregistré. Étape 1/12. SHA-256 : "+new JSONObject(proof).getString("sha256");
     }catch(Exception e){result="Audit bloqué : "+e.getClass().getSimpleName();}
     final String message=result;runOnUiThread(()->{if(!isDestroyed()){status.setText(message);button.setEnabled(true);}});
   }).start();
 }
 private void start(){ if(!free.isChecked() || key.getText().toString().trim().isEmpty()){status.setText("Clé et confirmation requises.");return;}
 if(!reserveQuota()){status.setText("Quota local atteint ou indisponible.");return;}
 String token=key.getText().toString().trim(); key.setText(""); test.setEnabled(false); status.setText("Connexion en cours…");
 new Thread(()->{String result; HttpsURLConnection c=null; try {
 c=(HttpsURLConnection)new URL("https://api.groq.com/openai/v1/chat/completions").openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Authorization","Bearer "+token); c.setRequestProperty("Content-Type","application/json");
 byte[] body="{\"model\":\"openai/gpt-oss-120b\",\"max_completion_tokens\":512,\"messages\":[{\"role\":\"user\",\"content\":\"Reply with the single word OK.\"}]}".getBytes(StandardCharsets.UTF_8); try(java.io.OutputStream out=c.getOutputStream()){out.write(body);}
 int code=c.getResponseCode(); if(code==200){try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096]; int n; while((n=in.read(buf))!=-1){if(out.size()+n>65536)throw new java.io.IOException();out.write(buf,0,n);} String answer=new JSONObject(out.toString("UTF-8")).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"); result="OK".equals(answer.trim())?"Connexion Groq validée":"Réponse inattendue";}} else result="Connexion non validée : HTTP "+code;
 }catch(Exception e){result="Connexion impossible : "+e.getClass().getSimpleName();}finally{if(c!=null)c.disconnect();} final String message=result; runOnUiThread(()->{if(!isDestroyed()){status.setText(message);test.setEnabled(true);}});}).start(); }
}