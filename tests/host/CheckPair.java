import app.vivy.android.*;
import java.util.concurrent.atomic.AtomicBoolean;

class CheckPair {
 public static void main(String[] a){
   var current=new AtomicBoolean(true);
   var source=new RoomRules("v1","- Do not permit outside visitors.\n* Present the original paper ticket.\n请在会场入口向工作人员出示邀请函原件。",current::get);
   var d=MatsumotoDelivery.INSTANCE;
   String[] cases={"Do not permit outside visitors.","Permit outside visitors.","permit outside visitors.","Present the original paper ticket.","Present a photo of the ticket.","请在会场入口向工作人员出示邀请函原件。","向工作人员出示邀请函原件。","Present the original paper ticket. Bring photo ID.","Present the original paper ticket.\nVisitors enter through the gate."};
   int[] want={0,1,1,0,1,0,1,1,1};
   for(int i=0;i<cases.length;i++){
     if(d.unmatchedClauses("",cases[i],source::containsClause)!=want[i]) throw new AssertionError(i);
   }
   current.set(false);
   if(d.unmatchedClauses("",cases[3],source::containsClause)!=1)throw new AssertionError();
   System.out.println("PASS 9 literal support probes plus expired handle");
 }
}
