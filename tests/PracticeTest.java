package app.vivy.android;

import org.json.*;
import java.util.*;

public final class PracticeTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static JSONObject learn(JSONObject project,String raw,long now)throws Exception{
        JSONObject p=Practice.prepare(raw,"r"+now,"isolated trace "+now,now);
        project.put("pendingCheck",p);
        check(Practice.lookup(project,p.getString("key"),"",now).getString("status").equals("pending"));
        JSONObject result=Practice.review(new JSONObject(project.toString()).getJSONObject("pendingCheck"));
        Practice.accept(project,result);
        return result;
    }
    static int exceptions(JSONObject s,String topic,String sample,long now)throws Exception{
        return Practice.lookup(s,topic,sample,now).optJSONArray("exceptions")==null?0:
            Practice.lookup(s,topic,sample,now).getJSONArray("exceptions").length();
    }
    public static void main(String[] args)throws Exception{
        JSONObject s=new JSONObject().put("enabled",true);
        JSONObject other=new JSONObject().put("enabled",true);
        // Two neighboring surfaces move together. The join must remain closed.
        String joined="test|join|+120,120|-72,79|-58,47|+21,21";
        check(exceptions(s,"join","90,91;88,88;57,51",1)==0);
        JSONObject r=learn(s,joined,2);
        check(r.getString("role").equals("matsu_proof") && r.getString("rule").equals("equal"));
        // Different unit: an audio splice. Neither clip on its own exposes the defect.
        String splice="48000,48001;96000,96000;144000,143997";
        check(Practice.lookup(s,"join",splice,3).getJSONArray("exceptions").toString().equals("[0,2]"));
        check(exceptions(other,"join",splice,3)==0);
        check(exceptions(s,"unrelated",splice,3)==0);
        check(exceptions(s,"join",splice,2+Practice.LIFE)==0);
        // Explicit choices about latency: must improve, not merely match.
        JSONObject v=learn(s,"choice|elapsed|+2,4|-4,4|-5,2|+6,12",4);
        check(v.getString("role").equals("matsu_lens"));
        check(Practice.lookup(s,"elapsed","10,11;7,7;5,2",5).getJSONArray("exceptions").toString().equals("[1,2]"));
        check(!s.toString().contains("120,120")&&!s.toString().contains("isolated trace"));
        check(learn(s,"test|join|+120,120|-72,79|-58,47|-21,21",6).getString("status").equals("contradicted"));
        check(exceptions(s,"join",splice,7)==0);
        check(learn(s,"test|join|+1,1|-1,2|-2,3|+4,4",8).getString("status").equals("inconclusive"));
        try{learn(s,"test|join|+1,1|-2,3|-4,2|+01,1",9);throw new AssertionError();}catch(IllegalArgumentException expected){}
        s.put("enabled",false);
        check(exceptions(s,"elapsed","7,7",10)==0);
        s.put("enabled",true);
        for(int i=0;i<12;i++)learn(s,joined.replace("join","join_"+(char)('a'+i)),11+i);
        check(s.getJSONArray("checks").length()==8);
        JSONObject p=Practice.prepare(joined,"one","proof",40);
        s.put("pendingCheck",p);
        MatsuModel.clear(s);
        check(!s.has("checks")&&!s.has("pendingCheck"));
        try{Practice.accept(s,Practice.review(p));throw new AssertionError();}catch(JSONException expected){}
        System.out.println("PASS project isolation, held-out joins, choice, ambiguity, conflicting feedback, expiry and erase");
    }
}
