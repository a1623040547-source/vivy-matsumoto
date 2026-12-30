package app.vivy.android;

import org.json.*;
import java.util.*;

/** Single project, one vote per published comparison. No note or title enters the model. */
public final class MatsuModel {
    private static final long DAY = 86400000L;
    private MatsuModel() {}

    static JSONObject load(String serialized) throws JSONException {
        JSONObject state=new JSONObject(serialized);
        if(!state.has("enabled"))state.put("enabled",state.length()==0);
        return state;
    }

    // The host binds a first-party message, project and room. Retain only
    // a communication mode and evidence ID. No quoted user content is copied.
    static void preference(JSONObject state,JSONArray messages,String source,String project,
                           String quote,String mode,long now) throws JSONException {
        if(!state.optBoolean("enabled") || source.isEmpty() || project.isEmpty() ||
            !mode.matches("brief|plain|detailed|forget") || quote.trim().isEmpty() || quote.length()>160)
            throw new IllegalArgumentException();
        for(int i=messages.length()-1;i>=0;i--){
            JSONObject row=messages.getJSONObject(i);
            if(row.has("event") || row.has("scheduled"))continue;
            String owner=row.optString("preferenceProject");
            if(!owner.isEmpty() && !owner.equals(project))continue;
            if(row.optBoolean("generatedInput") || row.optLong("sent")<=state.optLong("privacyChange") || !source.equals(row.optString("uid")) || row.has("shared") || row.has("shareId") ||
               !project.equals(row.optString("preferenceProject")) || !row.getString("input").contains(quote))
                throw new IllegalArgumentException();
            long sent=row.getLong("sent");
            JSONObject current=state.optJSONObject("communication");
            int revision=current==null?0:current.optInt("revision");
            if(sent>now)throw new IllegalArgumentException();
            if(revision>0){
                if(source.equals(current.optString("source")) && mode.equals(current.optString("mode")))return;
                if(sent<=current.getLong("sent") || source.equals(current.optString("source")))
                    throw new IllegalArgumentException();
            }
            if(mode.equals("forget")){
                state.remove("communication");
                state.put("privacyChange",now);
            }else state.put("communication",new JSONObject().put("mode",mode).put("source",source)
                    .put("sent",sent).put("at",now).put("revision",Math.addExact(revision,1)));
            return;
        }
        throw new IllegalArgumentException();
    }

    static String communication(JSONObject state,long now){
        JSONObject value=state.optJSONObject("communication");
        if(!state.optBoolean("enabled") || value==null || value.optLong("at")>now ||
            (value.optInt("revision")==0 && now-value.optLong("at")>=90*DAY))return "";
        return value.optString("mode");
    }

    static void vote(JSONObject state, String choice, long now) throws JSONException {
        if (!choice.matches("[ABC]|")) throw new IllegalArgumentException();
        state.put("choice", choice);
        boolean enabled=state.optBoolean("enabled");
        if (!enabled && !state.has("votes")) return;
        JSONArray old = state.optJSONArray("votes"), rows = new JSONArray();
        int round = Math.max(1,state.optInt("round"));
        state.put("round",round);
        if (old != null) for (int i=0;i<old.length();i++) {
            JSONObject v=old.getJSONObject(i);
            if(v.getInt("round")!=round) rows.put(v);
        }
        if(enabled && !choice.isEmpty()) rows.put(new JSONObject().put("round",round).put("at",now)
                .put("key",choice).put("forecast",state.optString("forecast")));
        while(rows.length()>48) rows.remove(0);
        state.put("votes",rows);
        if(enabled) update(state,now);
        else {
            state.remove("model");
            state.remove("forecast");
        }
    }

    static void prune(JSONObject state,long now) throws JSONException {
        JSONArray rows=state.optJSONArray("votes");
        if(rows==null)return;
        for(int i=rows.length()-1;i>=0;i--){
            long t=rows.getJSONObject(i).getLong("at");
            if(t>now+DAY || now-t>=90*DAY) rows.remove(i);
        }
    }

    static void update(JSONObject state,long now) throws JSONException {
        if(!state.optBoolean("enabled")) return;
        JSONArray rows=state.optJSONArray("votes");
        if(rows==null) rows=new JSONArray();
        double[] weight={1,1,1};
        int trials=0,hits=0;
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject v=rows.getJSONObject(i);
            long age=Math.max(0,now-v.getLong("at"));
            if(age>=90*DAY){ rows.remove(i); continue; }
            String key=v.getString("key"), forecast=v.optString("forecast");
            if(!forecast.isEmpty()){trials++; if(key.equals(forecast)) hits++;}
            weight[key.charAt(0)-'A']+=Math.pow(.5,age/(14.0*DAY));
        }
        double sum=weight[0]+weight[1]+weight[2];
        int first=0;
        for(int i=1;i<3;i++) if(weight[i]>weight[first]) first=i;
        double second=Math.max(weight[(first+1)%3],weight[(first+2)%3]);
        String hint=weight[first]-second>=sum*.1?"ABC".substring(first,first+1):"";
        boolean consistent=rows.length()>=4 && weight[first]/sum>.6 &&
                rows.getJSONObject(rows.length()-1).getString("key").equals(hint);
        state.put("votes",rows).put("model",new JSONObject().put("count",rows.length())
                .put("hint",hint).put("consistent",consistent).put("hits",hits).put("trials",trials));
    }

    static void clear(JSONObject state) {
        for(String field:new String[]{"preferences","preferenceRemovals","evidence","votes","model","forecast","pendingCheck","checks","communication","choice","feedback"}) state.remove(field);
    }

    static final class ReportError extends IllegalArgumentException {
        ReportError(String code) { super(code); }
    }

    // Independent upper bounds only. A feasible improving transfer exists iff
    // a donor exceeds an unsaturated recipient by at least two units.
    static JSONObject allocation(String value) throws JSONException {
        String[] parts=value.split("[|]",-1);
        if(value.length()>240 || parts.length<3 || parts.length>7 || !parts[0].matches("[1-9][0-9]{0,2}"))
            throw new ReportError("invalid_split_format");
        int total=Integer.parseInt(parts[0]), sum=0, cost=0, high=0, low=1000;
        JSONArray rows=new JSONArray();
        Set<String> names=new HashSet<>();
        for(int i=1;i<parts.length;i++) {
            String[] row=parts[i].split(":",-1);
            if(row.length!=3 || !row[0].matches("[\\p{L}\\p{N} _-]{1,20}") ||
                row[0].trim().isEmpty() || !names.add(row[0].trim().toLowerCase(Locale.ROOT)) ||
                !row[1].matches("0|[1-9][0-9]{0,2}") || !row[2].matches("0|[1-9][0-9]{0,2}"))
                throw new ReportError("invalid_split_row");
            int cap=Integer.parseInt(row[1]), n=Integer.parseInt(row[2]);
            if(n>cap) throw new ReportError("split_over_cap");
            sum+=n;
            cost+=n*n;
            high=Math.max(high,n);
            if(n<cap) low=Math.min(low,n);
            rows.put(new JSONObject().put("name",row[0].trim()).put("cap",cap).put("n",n));
        }
        if(sum!=total) throw new ReportError("split_wrong_total");
        if(high-low>1) throw new ReportError("split_move_one_high_to_low");
        return new JSONObject().put("total",total).put("cost",cost).put("rows",rows);
    }

    static void trial(JSONObject state,JSONArray counts) throws JSONException {
        JSONObject plan=state.getJSONObject("report").getJSONObject("allocation");
        JSONArray rows=plan.getJSONArray("rows");
        if(counts.length()!=rows.length()) throw new IllegalArgumentException();
        int sum=0;
        for(int i=0;i<rows.length();i++) {
            int n=counts.getInt(i);
            if(!(counts.get(i) instanceof Integer) || n<0 || n>rows.getJSONObject(i).getInt("cap"))
                throw new IllegalArgumentException();
            sum+=n;
        }
        if(sum!=plan.getInt("total")) throw new IllegalArgumentException();
        state.put("trialCounts",new JSONArray(counts.toString()));
    }

    static void publish(JSONObject state,JSONObject request) throws JSONException {
        if (request.getInt("revision")!=state.optInt("revision")) throw new IllegalStateException();
        JSONObject report=new JSONObject();
        Set<String> options=new HashSet<>();
        for(String field:new String[]{"goal","result","evidence","next","a","b","c"}) {
            if (field.length()==1 && !request.has("a") && !request.has("b") && !request.has("c")) continue;
            Object raw=request.opt(field);
            if(!(raw instanceof String)) throw new ReportError("invalid_"+field);
            String value=((String)raw).trim();
            if(value.isEmpty() || value.length()>(field.equals("evidence")?480:160))
                throw new ReportError("invalid_"+field+"_max_"+(field.equals("evidence")?480:160));
            if(field.length()==1 && !options.add(value)) throw new ReportError("duplicate_options");
            report.put(field,value);
        }
        if(request.has("split")) {
            if(!(request.opt("split") instanceof String)) throw new ReportError("invalid_split_format");
            report.put("allocation",allocation(request.getString("split")));
        }
        state.remove("trialCounts");
        state.put("report",report).put("round",state.optInt("round")+1)
            .put("feedback","").put("choice","").remove("forecast");
        if(state.optBoolean("enabled") && state.has("model"))
            state.put("forecast",state.getJSONObject("model").optString("hint"));
    }
}
