package app.vivy.android;
import org.json.*;
public final class ReplyPartsTest {
    public static void main(String[] args)throws Exception {
        JSONObject row=new JSONObject().put("uid","u").put("job","j");
        JSONArray parts=new JSONArray();
        JSONObject receipt=new JSONObject().put("sourceUid","u").put("job","j").put("parts",parts);
        String active=ReplyParts.slot(row,0);
        parts.put(new JSONObject().put("id","j/comment:1").put("text","Checking"));
        if(!ReplyParts.merge(row,receipt,1))throw new AssertionError();
        row=new JSONObject(row.toString());
        parts.getJSONObject(0).put("text","Rewritten");
        parts.put(new JSONObject().put("id","other/comment:2").put("text","Wrong"));
        parts.put(new JSONObject().put("id","j/comment:2").put("text","Ready"));
        if(!ReplyParts.merge(row,receipt,2)||ReplyParts.merge(row,receipt,3))throw new AssertionError();
        JSONArray got=row.getJSONArray("parts");
        if(got.length()!=2 || !got.getJSONObject(0).getString("text").equals("Checking") ||
           !active.equals(got.getJSONObject(0).getString("id")) || active.equals(ReplyParts.slot(row,2)))throw new AssertionError();
        try{ReplyParts.merge(row,receipt.put("sourceUid","v"),3);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        System.out.println("PASS sealed slots, duplicate replay, restart and wrong job");
    }
}
