package org.karma.work;
import java.util.ArrayList;
import java.util.List;

/** Bounded mission loop. Host owns persistence, execution and independent verification. */
public final class MissionLoop {
 private static final String[] STAGES={"audit","memory","director","watch","architecture","coding","resources","testing","repair","maintenance","delivery","multiproject"};
 public interface Store {
   int checkpoint(String project) throws Exception;
   boolean advance(String project,int expected,String evidence) throws Exception;
 }
 public interface Executor { String execute(String project,String stage,long deadlineNanos) throws Exception; }
 public interface Verifier { boolean verify(String project,String stage,String evidence) throws Exception; }
 public interface Cancellation { boolean cancelled(); }
 public static final class Result {
   public final String status; public final List<String> completed;
   Result(String status,List<String> completed){this.status=status;this.completed=java.util.Collections.unmodifiableList(new ArrayList<>(completed));}
 }
 public static Result run(String project,Store store,Executor executor,Verifier verifier,Cancellation cancel,int maxSteps,long budgetMillis) throws Exception {
   if(project==null||project.trim().isEmpty()||maxSteps<1||budgetMillis<1||budgetMillis>600000)throw new IllegalArgumentException();
   long deadline=System.nanoTime()+budgetMillis*1000000L;
   List<String> done=new ArrayList<>();
   while(true){
     int n=store.checkpoint(project);
     if(n<0||n>STAGES.length)throw new IllegalStateException("Invalid checkpoint");
     if(n==STAGES.length)return new Result("complete",done);
     if(cancel.cancelled())return new Result("cancelled",done);
     if(done.size()>=maxSteps||System.nanoTime()-deadline>=0)return new Result("checkpoint",done);
     String stage=STAGES[n];
     String evidence=executor.execute(project,stage,deadline);
     if(cancel.cancelled())return new Result("cancelled",done);
     if(System.nanoTime()-deadline>=0)return new Result("checkpoint",done);
     if(evidence==null||evidence.trim().isEmpty()||!verifier.verify(project,stage,evidence))return new Result("blocked",done);
     if(cancel.cancelled()||System.nanoTime()-deadline>=0)return new Result("checkpoint",done);
     if(!store.advance(project,n,evidence))return new Result("conflict",done);
     done.add(stage);
   }
 }
}
