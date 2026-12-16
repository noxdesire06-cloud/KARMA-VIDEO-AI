package org.karma.work;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Atomic checkpoint and evidence persistence, independent of provider credentials. */
public final class MissionStore extends SQLiteOpenHelper implements MissionLoop.Store {
 public MissionStore(Context context){super(context,"karma_missions.db",null,1);}
 @Override public void onCreate(SQLiteDatabase db){
   db.execSQL("CREATE TABLE progress(project TEXT PRIMARY KEY, stage INTEGER NOT NULL DEFAULT 0)");
   db.execSQL("CREATE TABLE evidence(project TEXT NOT NULL, stage INTEGER NOT NULL, proof TEXT NOT NULL, PRIMARY KEY(project,stage))");
 }
 @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Migration required");}
 @Override public int checkpoint(String project){
   SQLiteDatabase db=getWritableDatabase();
   ContentValues row=new ContentValues();row.put("project",project);row.put("stage",0);
   db.insertWithOnConflict("progress",null,row,SQLiteDatabase.CONFLICT_IGNORE);
   try(Cursor c=db.rawQuery("SELECT stage FROM progress WHERE project=?",new String[]{project})){
     if(!c.moveToFirst())throw new IllegalStateException("Missing checkpoint");
     return c.getInt(0);
   }
 }
 @Override public boolean advance(String project,int expected,String evidence){
   if(expected<0||expected>=12||evidence==null||evidence.trim().isEmpty()||evidence.length()>65536)throw new IllegalArgumentException();
   SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
   try{
     ContentValues progress=new ContentValues();progress.put("stage",expected+1);
     if(db.update("progress",progress,"project=? AND stage=?",new String[]{project,Integer.toString(expected)})!=1)return false;
     ContentValues proof=new ContentValues();proof.put("project",project);proof.put("stage",expected+1);proof.put("proof",evidence);
     db.insertOrThrow("evidence",null,proof);db.setTransactionSuccessful();return true;
   }finally{db.endTransaction();}
 }
}
