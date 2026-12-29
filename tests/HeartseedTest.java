package app.vivy.android;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

public final class HeartseedTest {
    interface Attempt { void run() throws Exception; }
    private static int rejected;
    static void reject(Attempt a) throws Exception {
        try { a.run(); }
        catch (Exception expected) { rejected++; return; }
        throw new AssertionError("Invalid input accepted");
    }

    static void check(boolean condition) {
        if (!condition) throw new AssertionError("Unexpected Heartseed result");
    }

    static JSONObject vote(int id,long time) throws Exception {
        return new JSONObject().put("round",id).put("at",time).put("key","B")
                .put("forecast","A").put("raw","PRIVATE");
    }

    public static void main(String[] args) throws Exception {
        long now = 1700000000000L;
        String hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        JSONObject proof = new JSONObject().put("last",hash).put("count",8).put("path","PRIVATE");
        JSONObject lens = new JSONObject().put("last",hash).put("count",5).put("title","PRIVATE");
        JSONArray rows = new JSONArray();
        for (int i=1;i<=48;i++) rows.put(vote(i,now-48+i));
        JSONObject state = new JSONObject().put("votes",rows).put("round",48).put("choice","B")
                .put("feedback","good").put("enabled",true).put("allowed",true)
                .put("owner","PRIVATE").put("schedule",2).put("credentials","PRIVATE")
                .put("trialCounts",new JSONArray().put("PRIVATE"))
                .put("report",new JSONObject().put("goal","PRIVATE").put("allocation","PRIVATE"))
                .put("model",new JSONObject().put("hint","C")).put("forecast","A");
        String before = state.toString();
        byte[] plain = Heartseed.pack(state,proof,lens,"");
        check(!new String(plain,StandardCharsets.ISO_8859_1).contains("PRIVATE"));
        JSONObject envelope = Heartseed.unpack(plain,null);
        check(envelope.getInt("version")==1 && !envelope.getBoolean("encrypted"));
        check("matsu-v1".equals(envelope.getString("method")));
        check(envelope.getJSONObject("proof").length()==2 && envelope.getJSONObject("proof").getInt("count")==8);
        check(envelope.getJSONObject("lens").length()==2 && envelope.getJSONObject("lens").getString("last").equals(hash));
        JSONObject restored = envelope.getJSONObject("state");
        check(restored.length()==4 && restored.getInt("round")==48 && restored.getString("feedback").equals("good"));
        check(restored.getJSONArray("votes").length()==48 && restored.getJSONArray("votes").getJSONObject(0).length()==3);
        check(!restored.has("model") && !restored.has("enabled") && !envelope.toString().contains("PRIVATE"));
        check(Arrays.equals(plain,Heartseed.pack(restored,proof,lens,null)));
        MatsuModel.update(restored,now);
        check(!restored.has("model"));
        restored.put("enabled",true);
        MatsuModel.update(restored,now);
        check(restored.getJSONObject("model").getString("hint").equals("B"));
        MatsuModel.update(restored,now+91L*86400000L);
        check(restored.getJSONArray("votes").length()==0);
        check(before.equals(state.toString()));

        byte[] empty = Heartseed.pack(new JSONObject(),null,new JSONObject(),"");
        JSONObject blank = Heartseed.unpack(empty,"");
        check(blank.getJSONObject("proof").getInt("count")==0 && blank.getJSONObject("lens").getString("last").isEmpty());
        String pass = "合成口令•test🔑";
        byte[] protectedFile = Heartseed.pack(state,proof,lens,pass);
        check(!Heartseed.needsPassphrase(plain) && Heartseed.needsPassphrase(protectedFile));
        reject(()->Heartseed.needsPassphrase(new byte[128]));
        reject(()->Heartseed.needsPassphrase(Arrays.copyOf(protectedFile,20)));
        check(protectedFile.length <= Heartseed.MAX_BYTES);
        check(!Arrays.equals(protectedFile,Heartseed.pack(state,proof,lens,pass)));
        JSONObject decoded = Heartseed.unpack(protectedFile,pass);
        check(decoded.getBoolean("encrypted"));
        check(Arrays.equals(plain,Heartseed.pack(decoded.getJSONObject("state"),
                decoded.getJSONObject("proof"),decoded.getJSONObject("lens"),null)));
        reject(()->Heartseed.unpack(protectedFile,"wrong"));
        reject(()->Heartseed.unpack(protectedFile,null));
        reject(()->Heartseed.unpack(plain,pass));
        protectedFile[protectedFile.length-1]^=1;
        reject(()->Heartseed.unpack(protectedFile,pass));
        reject(()->Heartseed.unpack(Arrays.copyOf(plain,plain.length-1),""));
        reject(()->Heartseed.unpack(Arrays.copyOf(plain,plain.length+1),""));
        reject(()->Heartseed.unpack(new byte[Heartseed.MAX_BYTES+1],""));
        reject(()->Heartseed.unpack(null,""));
        for (int pos:new int[]{0,5,6,7,8,9,20,plain.length-1}) {
            byte[] changed=plain.clone();
            changed[pos]^=1;
            reject(()->Heartseed.unpack(changed,""));
        }
        reject(()->Heartseed.pack(new JSONObject().put("choice","PRIVATE"),null,null,""));
        reject(()->Heartseed.pack(new JSONObject().put("feedback","PRIVATE"),null,null,""));
        reject(()->Heartseed.pack(new JSONObject().put("round","2"),null,null,""));
        reject(()->Heartseed.pack(new JSONObject().put("round",-1),null,null,""));
        reject(()->Heartseed.pack(state,new JSONObject().put("last","PRIVATE").put("count",1),lens,""));
        reject(()->Heartseed.pack(state,proof,new JSONObject().put("count",-2),""));
        JSONObject bad = new JSONObject().put("round",1);
        reject(()->Heartseed.pack(bad.put("votes",new JSONArray().put(vote(2,now))),null,null,""));
        reject(()->Heartseed.pack(bad.put("votes",new JSONArray().put(vote(1,-1))),null,null,""));
        reject(()->Heartseed.pack(bad.put("votes",new JSONArray().put(vote(1,now)).put(vote(1,now))),null,null,""));
        rows.put(vote(49,now));
        reject(()->Heartseed.pack(state.put("round",49),proof,lens,""));
        System.out.println("PASS Heartseed V1: "+plain.length+" plain / "+protectedFile.length+
                " protected bytes; 48 votes, opt-in recompute, expiry, "+rejected+" rejections");
    }
}
