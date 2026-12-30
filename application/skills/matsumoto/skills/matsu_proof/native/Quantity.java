package app.vivy.android;

import java.math.BigDecimal;
import org.json.JSONObject;

/** Inclusive upper bound on exact, nonnegative quantities in one unit.
 * Aggregate evidence cannot certify a distribution. No network or model. */
final class Quantity {
    private static BigDecimal decimal(String text) {
        if (!text.matches("[0-9]{1,18}([.][0-9]{1,9})?")) throw new IllegalArgumentException();
        return new BigDecimal(text);
    }
    static JSONObject check(JSONObject args) throws Exception {
        if(args.has("items") || args.has("path") || args.has("previous") || args.has("expected_sum"))throw new IllegalArgumentException();
        return evaluate(args);
    }
    static JSONObject fromFile(JSONObject args,byte[] file)throws Exception {
        if(file.length==0 || file.length>4096 || args.has("items") || args.has("total") || args.has("mean"))
            throw new IllegalArgumentException();
        String csv=new String(file,java.nio.charset.StandardCharsets.US_ASCII);
        if(!csv.matches("[0-9., \\r\\n\\t]+"))throw new IllegalArgumentException();
        JSONObject result=evaluate(new JSONObject(args.toString()).put("items",csv.trim()));
        String prior=args.optString("previous");
        if(!prior.isEmpty() && !prior.matches("[0-9a-f]{64}"))throw new IllegalArgumentException();
        StringBuilder hex=new StringBuilder(64);
        for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(file))
            hex.append(Integer.toHexString(256+(b & 255)),1,3);
        String hash=hex.toString();
        result.put("sha256",hash).put("revisionCheck",prior.isEmpty()?"no_prior":
            prior.equals(hash)?"unchanged":"changed");
        if(args.has("expected_sum")){
            BigDecimal required=decimal(args.getString("expected_sum"));
            BigDecimal delta=new BigDecimal(result.getString("sum")).subtract(required);
            result.put("sumMatches",delta.signum()==0).put("sumDelta",delta.toPlainString());
        }
        return result;
    }
    private static JSONObject evaluate(JSONObject args)throws Exception {
        String kind=null;
        for(String type:new String[]{"items","total","mean"})if(args.has(type)){
            if(kind!=null)throw new IllegalArgumentException();
            kind=type;
        }
        String count=args.getString("count");
        if(!count.matches("[1-9][0-9]{0,5}") || kind==null)throw new IllegalArgumentException();
        int n=Integer.parseInt(count);
        BigDecimal size=BigDecimal.valueOf(n), max=decimal(args.getString("cap"));
        String values=args.getString(kind);
        if(values.length()>4096)throw new IllegalArgumentException();
        BigDecimal sum=BigDecimal.ZERO;
        int over=0;
        if(kind.equals("items")){
            String[] items=values.split(",",-1);
            if(items.length!=n)throw new IllegalArgumentException();
            for(int i=0;i<n;i++){
                BigDecimal item=decimal(items[i].trim());
                sum=sum.add(item);
                if(over==0 && item.compareTo(max)>0)over=i+1;
            }
        }else{
            sum=decimal(values);
            if(kind.equals("mean"))sum=sum.multiply(size);
        }
        String total=sum.compareTo(max)>0?"exceeded":"within";
        String mean=sum.compareTo(max.multiply(size))>0?"exceeded":"within";
        String each=mean;
        if(over>0)each="exceeded";
        else if(!kind.equals("items") && mean.equals("within") && total.equals("exceeded"))
            each="unverified";
        JSONObject out=new JSONObject().put("observed",kind).put("count",n).put("cap",max.toPlainString())
            .put("sum",sum.toPlainString()).put("each",each).put("mean",mean).put("total",total);
        if(over>0)out.put("firstExcess",over);
        if(each.equals("unverified"))out.put("missing","Individual values or a verified maximum. Mean cannot certify each unit.");
        return out.put("source",kind.equals("items")?"project_file":"supplied_aggregate")
            .put("scope","Arithmetic only. Verify units, provenance and required conditions separately.");
    }
}
