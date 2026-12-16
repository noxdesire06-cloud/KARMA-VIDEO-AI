package org.karma.work;
import java.util.*;
public final class MissionLoopTest {
 static final class Store implements MissionLoop.Store {
   int n; public int checkpoint(String p){return n;}
   public boolean advance(String p,int expected,String proof){if(n!=expected)return false;n++;return true;}
 }
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
   Store s=new Store();
   MissionLoop.Executor e=(p,stage,d)->stage;
   MissionLoop.Verifier v=(p,stage,proof)->stage.equals(proof);
   check(MissionLoop.run("demo",s,e,v,()->false,3,10000).status.equals("checkpoint"));
   check(s.n==3);
   check(MissionLoop.run("demo",s,e,v,()->false,12,10000).status.equals("complete"));
   check(s.n==12);
   Store t=new Store();
   check(MissionLoop.run("demo",t,e,(p,stage,proof)->false,()->false,12,10000).status.equals("blocked"));
   check(t.n==0);
   check(MissionLoop.run("demo",t,e,v,()->true,12,10000).status.equals("cancelled"));
   check(t.n==0);
   System.out.println("MissionLoop: checkpoint, resume, rejection, cancellation passed");
 }
}
