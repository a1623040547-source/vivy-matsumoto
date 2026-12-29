package app.vivy.android;

import org.json.*;

/** Immutable published segments, independent of the mutable stream for the next slot. */
final class ReplyParts {
    static String slot(JSONObject row,int index)throws JSONException{
        return row.getString("uid")+"/out/"+index;
    }
    static boolean merge(JSONObject row,JSONObject receipt,long now)throws JSONException{
        if(!row.getString("uid").equals(receipt.getString("sourceUid")) ||
           !row.getString("job").equals(receipt.getString("job")))throw new IllegalArgumentException();
        JSONArray incoming=receipt.optJSONArray("parts");
        if(incoming==null)return false;
        JSONArray saved=row.optJSONArray("parts");
        if(saved==null)saved=new JSONArray();
        int initial=saved.length();
        for(int i=0;i<incoming.length();i++){
            JSONObject part=incoming.getJSONObject(i);
            String id=part.getString("id"),text=part.getString("text");
            if(!id.startsWith(row.getString("job")+"/comment:") || text.trim().isEmpty())continue;
            boolean seen=false;
            for(int j=0;j<saved.length();j++)if(saved.getJSONObject(j).getString("item").equals(id)){
                seen=true;break;
            }
            if(!seen)saved.put(new JSONObject().put("item",id).put("text",text)
                .put("id",slot(row,saved.length())).put("at",now));
        }
        if(initial==saved.length())return false;
        row.put("parts",saved);
        return true;
    }
}
