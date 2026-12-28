package app.vivy.android;

import org.json.JSONObject;

public class SplitTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        int seen=0, accepted=0;
        for (int a=0;a<=4;a++) for (int b=0;b<=4;b++) for(int c=0;c<=4;c++) {
            int[] best=new int[13];
            java.util.Arrays.fill(best,Integer.MAX_VALUE);
            for(int x=0;x<=a;x++) for(int y=0;y<=b;y++) for(int z=0;z<=c;z++)
                best[x+y+z]=Math.min(best[x+y+z],x*x+y*y+z*z);
            for(int x=0;x<=a;x++) for(int y=0;y<=b;y++) for(int z=0;z<=c;z++) {
                int n=x+y+z;
                if(n==0)continue;
                String split=n+"|A:"+a+":"+x+"|B:"+b+":"+y+"|C:"+c+":"+z;
                seen++;
                try {
                    check(MatsuModel.allocation(split).getInt("cost")==best[n]);
                    accepted++;
                } catch(MatsuModel.ReportError e) {
                    check(x*x+y*y+z*z>best[n]);
                }
            }
        }
        check(MatsuModel.allocation("11|甲:1:1|乙:3:3|丙:9:4|丁:9:3").getInt("cost")==35);
        check(MatsuModel.allocation("999|A:999:167|B:999:167|C:999:167|D:999:166|E:999:166|F:999:166").getInt("cost")==166335);
        JSONObject state=new JSONObject().put("trialCounts",123);
        for(String bad:new String[]{"","1|a:1:1","1| :1:1|z:0:0","1|a:1:1| A:2:0",
            "1|a:1:1|b:1:1","1|a:1:0|b:0:1","1|a:1:1|b:1:1e2","10|a:2:2|b:3:3|c:4:4",
            "1000|a:999:500|b:999:500","7|a:7:3|b:7:3|c:2:1","1|a:2:1|b:3:0|"}){
            try { MatsuModel.publish(state,MatsuModelTest.report(0).put("split",bad));throw new AssertionError(bad); }
            catch(MatsuModel.ReportError e){check(state.length()==1 && state.has("trialCounts"));}
        }
        MatsuModel.publish(state,MatsuModelTest.report(0).put("split","7|x:7:2|y:7:3|z:2:2"));
        check(!state.has("trialCounts") && state.getJSONObject("report").getJSONObject("allocation").getInt("cost")==17);
        for(String counts:new String[]{"[-1,6,2]","[3,1,3]","[2,2,2]","[3,4]","[2.5,3,2]"}) {
            try {MatsuModel.trial(state,new org.json.JSONArray(counts));throw new AssertionError();}
            catch(IllegalArgumentException expected){check(!state.has("trialCounts"));}
        }
        MatsuModel.trial(state,new org.json.JSONArray("[4,2,1]"));
        check(new JSONObject(state.toString()).getJSONArray("trialCounts").getInt(0)==4);
        state.put("enabled",true);
        MatsuModel.vote(state,"A",100L);
        state.put("enabled",false);
        MatsuModel.vote(state,"",110L);
        check(!state.has("model") && state.getJSONArray("votes").length()==0);
        state.put("revision",1).put("trialCounts",123);
        MatsuModel.publish(state,MatsuModelTest.report(1));
        check(!state.has("trialCounts") && !state.getJSONObject("report").has("allocation"));
        System.out.println("PASS "+seen+" feasible candidates, "+accepted+" minima, invalid inputs and replacement");
    }
}
