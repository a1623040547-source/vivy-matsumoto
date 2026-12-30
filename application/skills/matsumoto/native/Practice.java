package app.vivy.android;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Small project-local checks, never instructions. A report supplies labelled
 * observations. Their origin remains an assertion until independently checked. */
final class Practice {
    static final long LIFE=90L*86400000;
    private static final String[] RULES={"lt","equal","gt","different","atMost","atLeast"};
    private static final int[] MASKS={1,2,4,5,3,6};
    private static String digest(String text) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();
        for(byte b:bytes) out.append(Integer.toHexString(256+(b&255)).substring(1));
        return out.toString();
    }
    private static int relation(String sample) {
        if(!sample.matches("-?[0-9]{1,9},-?[0-9]{1,9}"))throw new IllegalArgumentException();
        String[] v=sample.split(",");
        return 1 << (Integer.compare(Integer.parseInt(v[0]),Integer.parseInt(v[1]))+1);
    }
    private static String topic(String name) {
        if(!name.matches("[a-z][a-z_]{2,36}"))throw new IllegalArgumentException();
        return name;
    }
    // Keep relation bits and provenance only. Never retain feedback text or coordinates.
    static JSONObject prepare(String signal,String revision,String evidence,long now) throws Exception {
        if(signal.length()>480 || revision.isEmpty() || evidence.trim().isEmpty())throw new IllegalArgumentException();
        String[] fields=signal.split("[|]",-1);
        if(fields.length<6 || fields.length>14 || !fields[0].matches("choice|test"))throw new IllegalArgumentException();
        String key=topic(fields[1]);
        int yes=0,no=0;
        Set<String> seen=new HashSet<>();
        JSONObject event=new JSONObject();
        for(int i=2;i<fields.length;i++){
            String item=fields[i];
            if(!item.matches("[+-].+"))throw new IllegalArgumentException();
            String pair=item.substring(1);
            int bit=relation(pair);
            String[] nums=pair.split(",");
            if(!seen.add(Integer.parseInt(nums[0])+","+Integer.parseInt(nums[1])))throw new IllegalArgumentException();
            boolean accept=item.startsWith("+");
            if(i==fields.length-1)event.put("holdout",bit).put("expected",accept);
            else if(accept)yes|=bit;
            else no|=bit;
        }
        return event.put("key",key).put("role",fields[0].equals("choice")?"matsu_lens":"matsu_proof")
            .put("accept",yes).put("reject",no).put("at",now)
            .put("receipt",digest(new JSONArray().put(revision).put(evidence).put(signal).toString()));
    }
    // Measured error counts for an existing method on paired tasks.
    // Repeated counts are allowed. The caller must supply independent cases.
    static JSONObject compare(String signal,String revision,String evidence,long now,String role,String binding)throws Exception{
        String[] fields=signal.split("[|]",-1);
        if(fields.length<5 || fields.length>14 || !fields[0].equals("method") ||
            revision.isEmpty() || evidence.trim().isEmpty() || binding.isEmpty())throw new IllegalArgumentException();
        Set<String> cases=new HashSet<>();
        int wins=0,losses=0,last=0;
        for(int i=2;i<fields.length;i++){
            if(!fields[i].matches("[a-z0-9_]{1,24}:[0-9]{1,6},[0-9]{1,6}"))throw new IllegalArgumentException();
            String[] row=fields[i].split(":");
            if(!cases.add(row[0]))throw new IllegalArgumentException();
            int bit=relation(row[1]); last=bit;
            if(bit==1)losses++;
            else if(bit==4)wins++;
        }
        return new JSONObject().put("key",topic(fields[1])).put("role",role).put("binding",binding)
            .put("heldOutWin",last==4).put("wins",wins).put("losses",losses).put("at",now)
            .put("receipt",digest(new JSONArray().put(revision).put(evidence).put(binding).put(signal).toString()));
    }
    static JSONObject review(JSONObject pending) throws JSONException {
        if(pending.has("binding")){
            JSONObject out=new JSONObject(pending.toString());
            return out.put("status",pending.getInt("losses")>0?"contradicted":
                pending.getBoolean("heldOutWin") && pending.getInt("wins")>=3?"provisional":"inconclusive");
        }
        int yes=pending.getInt("accept"),no=pending.getInt("reject");
        int chosen=-1,hits=0;
        for(int i=0;i<MASKS.length;i++)
            if(yes!=0 && no!=0 && (MASKS[i]&yes)==yes && (MASKS[i]&no)==0){chosen=i;hits++;}
        JSONObject record=new JSONObject();
        for(String k:new String[]{"key","role","at","receipt"}) record.put(k,pending.get(k));
        if(hits!=1)return record.put("status","inconclusive");
        if(((MASKS[chosen]&pending.getInt("holdout"))!=0)!=pending.getBoolean("expected"))
            return record.put("status","contradicted");
        return record.put("status","provisional").put("rule",RULES[chosen]);
    }
    static boolean prune(JSONObject state,long now)throws JSONException{
        boolean changed=false;
        JSONObject mode=state.optJSONObject("communication");
        if(mode!=null && mode.optInt("revision")==0 && (mode.optLong("at")<=now-LIFE || mode.optLong("at")>now)){
            state.remove("communication");
            changed=true;
        }
        JSONObject p=state.optJSONObject("pendingCheck");
        if(p!=null && (p.optLong("at")<=now-LIFE || p.optLong("at")>now)){
            state.remove("pendingCheck");
            changed=true;
        }
        JSONArray rows=state.optJSONArray("checks");
        for(int i=rows==null?-1:rows.length()-1;i>=0;i--){
            long at=rows.getJSONObject(i).optLong("at");
            if(at<=now-LIFE || at>now){rows.remove(i);changed=true;}
        }
        if(rows!=null && rows.length()==0){state.remove("checks");changed=true;}
        return changed;
    }
    static void accept(JSONObject state,JSONObject record) throws JSONException {
        JSONObject pending=state.getJSONObject("pendingCheck");
        if(!state.optBoolean("enabled") || !pending.getString("receipt").equals(record.getString("receipt")))
            throw new IllegalStateException();
        JSONArray old=state.optJSONArray("checks"), rows=new JSONArray().put(record);
        for(int i=0;old!=null && i<old.length() && rows.length()<8;i++){
            JSONObject prev=old.getJSONObject(i);
            if(!prev.getString("key").equals(record.getString("key")))rows.put(prev);
        }
        state.put("checks",rows).remove("pendingCheck");
    }
    interface Binding {
        String resolve(String key, String role);
    }

    // Index and direct reads must agree even if the role changed since review.
    static JSONObject current(JSONObject state,String key,String samples,long now,Binding active) throws JSONException {
        JSONObject item=lookup(state,key,samples,now);
        if(!item.has("binding"))return item;
        String saved=item.getString("binding");
        item.remove("binding");
        if(!saved.equals(active.resolve(key,item.getString("role"))))
            return new JSONObject().put("status","method_changed");
        if("provisional".equals(item.optString("status")))
            item.put("resource","method").put("query","@"+key+":");
        return item;
    }

    static JSONArray topics(JSONObject state,long now,Binding active) throws JSONException {
        JSONArray index=new JSONArray(),rows=state.optJSONArray("checks");
        if(!state.optBoolean("enabled") || rows==null)return index;
        for(int i=0;i<rows.length();i++){
            String key=rows.getJSONObject(i).getString("key");
            JSONObject item=current(state,key,"",now,active);
            if("provisional".equals(item.optString("status")))index.put(key);
        }
        return index;
    }

    static JSONObject lookup(JSONObject state,String key,String samples,long now) throws JSONException {
        JSONObject out=new JSONObject().put("status","no_match");
        if(!state.optBoolean("enabled"))return out;
        topic(key);
        if(key.equals(state.optJSONObject("pendingCheck")!=null?state.getJSONObject("pendingCheck").optString("key"):""))
            return out.put("status","pending");
        JSONArray rows=state.optJSONArray("checks");
        for(int i=0;rows!=null && i<rows.length();i++){
            JSONObject r=rows.getJSONObject(i);
            long at=r.getLong("at");
            if(!key.equals(r.getString("key")) || now<at || now-at>=LIFE)continue;
            out=new JSONObject(r.toString()).put("basis","reported_examples");
            if(!r.has("rule") || samples.isEmpty())return out;
            int rule=Arrays.asList(RULES).indexOf(r.getString("rule"));
            String[] pairs=samples.split(";",-1);
            if(rule<0 || pairs.length>24)throw new IllegalArgumentException();
            JSONArray issues=new JSONArray();
            for(int j=0;j<pairs.length;j++)if((MASKS[rule]&relation(pairs[j]))==0)issues.put(j);
            return out.put("exceptions",issues);
        }
        return out;
    }
}
