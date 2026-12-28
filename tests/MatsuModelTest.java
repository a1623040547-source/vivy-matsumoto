package app.vivy.android;
import org.json.*;

public class MatsuModelTest {
  static void check(boolean value){if(!value)throw new AssertionError();}
  static JSONObject report(int rev)throws Exception {
    return new JSONObject().put("goal","short trip").put("revision",rev).put("result","checklist")
      .put("next","test restart").put("evidence","check 9 items").put("a","light").put("b","group").put("c","todo");
  }
  public static void main(String[] args)throws Exception{
    long day=86400000L, now=1700000000000L;
    JSONObject plain=report(0), target=new JSONObject();
    plain.remove("b");
    try{MatsuModel.publish(target,plain);throw new AssertionError();}catch(MatsuModel.ReportError ok){}
    check(target.length()==0);
    plain.remove("a");plain.remove("c");
    MatsuModel.publish(target,plain);
    check(!target.getJSONObject("report").has("a"));
    JSONObject s=new JSONObject();
    try {
      MatsuModel.publish(s,report(0).put("result",new String(new char[161]).replace('\0','x')));
      throw new AssertionError();
    } catch (MatsuModel.ReportError e) { check("invalid_result_max_160".equals(e.getMessage())); }
    check(s.length()==0);
    MatsuModel.vote(s,"A",now);
    check(!s.has("votes"));
    s.put("enabled",true);
    for(int i=0;i<5;i++){
      MatsuModel.publish(s,report(i));
      MatsuModel.vote(s,"A",now);
      MatsuModel.vote(s,"B",now);
      s.put("revision",i+1);
      s=new JSONObject(s.toString());
    }
    JSONObject m=s.getJSONObject("model");
    check(m.getBoolean("consistent") && m.getInt("count")==5 && m.getInt("hits")==4);
    MatsuModel.vote(s,"C",now);
    check(!s.getJSONObject("model").getBoolean("consistent"));
    MatsuModel.vote(s,"",now);
    check(s.getJSONArray("votes").length()==4);
    try{MatsuModel.publish(s,report(4));throw new AssertionError();}catch(IllegalStateException ok){}
    try{MatsuModel.publish(s,report(5).put("a","group"));throw new AssertionError();}catch(IllegalArgumentException ok){}
    s.put("enabled",false);
    MatsuModel.vote(s,"A",now);
    check(s.getJSONArray("votes").length()==4);
    MatsuModel.prune(s,now+91*day);
    check(s.getJSONArray("votes").length()==0);
    MatsuModel.clear(s);
    check(!s.has("model") && !s.has("votes") && s.has("report"));
    System.out.println("PASS opt-in, correction, forecast, counterexample, undo, stale revision, duplicate design, disabled, expiry, clear");
  }
}
