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
    JSONObject clean=MatsuModel.load("{}");
    check(clean.getBoolean("enabled") && !MatsuModel.load("{enabled:false}").getBoolean("enabled"));
    check(!MatsuModel.load("{revision:12}").getBoolean("enabled"));
    check(!MatsuModel.load("{restored:true}").getBoolean("enabled"));
    JSONArray chat=new JSONArray().put(new JSONObject().put("uid","u").put("sent",now)
        .put("input","Always use plain language").put("preferenceProject","p"));
    MatsuModel.preference(clean,chat,"u","p","plain language","plain",now);
    check(MatsuModel.communication(clean,now).equals("plain") && !clean.toString().contains("language"));
    clean.put("enabled",false);
    check(MatsuModel.communication(MatsuModel.load(clean.toString()),now).isEmpty());
    try{MatsuModel.preference(clean,chat,"u","p","plain","brief",now);throw new AssertionError();}catch(IllegalArgumentException ok){}
    clean.put("enabled",true).put("privacyChange",now);
    check(MatsuModel.communication(clean,now).equals("plain"));
    try{MatsuModel.preference(clean,chat,"u","p","plain","brief",now);throw new AssertionError();}catch(IllegalArgumentException ok){}
    chat.put(new JSONObject().put("uid","v").put("sent",now+1).put("input","Prefer brief replies").put("preferenceProject","p"));
    for(String[] bad:new String[][]{{"v","q","brief"},{"v","p","never"},{"u","p","plain"}}){
      try{MatsuModel.preference(clean,chat,bad[0],bad[1],bad[2],"brief",now+2);throw new AssertionError();}catch(IllegalArgumentException ok){}
    }
    MatsuModel.preference(clean,chat,"v","p","brief","brief",now+2);
    check(MatsuModel.communication(clean,now+3).equals("brief") && MatsuModel.communication(clean,now+91*day).equals("brief"));
    chat.getJSONObject(1).put("shareId","other");
    try{MatsuModel.preference(clean,chat,"v","p","brief","plain",now+3);throw new AssertionError();}catch(IllegalArgumentException ok){}
    chat.getJSONObject(1).remove("shareId");
    chat.getJSONObject(1).put("generatedInput",true);
    try{MatsuModel.preference(clean,chat,"v","p","brief","plain",now+3);throw new AssertionError();}catch(IllegalArgumentException ok){}
    clean.put("choice","A").put("feedback","past");
    MatsuModel.clear(clean);check(!clean.has("communication") && !clean.has("choice") && !clean.has("feedback"));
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
    System.out.println("PASS new profile, legacy pause, corrections, project scope, correction, forecast, counterexample, undo, stale revision, duplicate design, disabled, expiry, clear");
  }
}
