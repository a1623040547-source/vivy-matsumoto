package app.vivy.android;

import org.json.JSONObject;

public class QuantityTest {
    static String test(String basis,String observed,String values,String n,String cap)throws Exception {
        JSONObject a=new JSONObject().put("count",n).put("cap",cap);
        return (observed.equals("items")?Quantity.fromFile(a,values.getBytes(java.nio.charset.StandardCharsets.UTF_8)):
            Quantity.check(a.put(observed,values))).getString(basis);
    }
    static void reviewRevision() throws Exception {
        java.nio.file.Path file=java.nio.file.Files.createTempFile("allocation", ".csv");
        try {
            JSONObject rule=new JSONObject().put("count","3").put("cap","20").put("expected_sum","51");
            java.nio.file.Files.writeString(file,"23,15,13");
            JSONObject before=Quantity.fromFile(rule,java.nio.file.Files.readAllBytes(file));
            if(before.getInt("firstExcess")!=1 || !before.getString("sum").equals("51"))throw new AssertionError();
            // A naive repair drops units. A change and a passing cap are insufficient.
            // The controlled writer consumes the reviewer’s finding, not a replacement row.
            String[] row=java.nio.file.Files.readString(file).split(",");
            row[before.getInt("firstExcess")-1]=rule.getString("cap");
            java.nio.file.Files.writeString(file,String.join(",",row));
            rule.put("previous",before.getString("sha256"));
            JSONObject partial=Quantity.fromFile(rule,java.nio.file.Files.readAllBytes(file));
            if(!partial.getString("each").equals("within") || !partial.getString("sumDelta").equals("-3")
                || partial.getBoolean("sumMatches") || !partial.getString("revisionCheck").equals("changed"))
                throw new AssertionError();
            int missing=-partial.getInt("sumDelta");
            for(int i=0;i<row.length && missing>0;i++){
                int amount=Integer.parseInt(row[i]);
                int add=Math.min(missing,rule.getInt("cap")-amount);
                row[i]=Integer.toString(amount+add);
                missing-=add;
            }
            java.nio.file.Files.writeString(file,String.join(",",row));
            rule.put("previous",partial.getString("sha256"));
            JSONObject after=Quantity.fromFile(rule,java.nio.file.Files.readAllBytes(file));
            if(!after.getBoolean("sumMatches") || !after.getString("each").equals("within")
                || !after.getString("revisionCheck").equals("changed"))throw new AssertionError();
            if(!java.nio.file.Files.readString(file).equals("20,18,13"))throw new AssertionError();
            rule.put("previous",after.getString("sha256"));
            if(!Quantity.fromFile(rule,java.nio.file.Files.readAllBytes(file)).getString("revisionCheck").equals("unchanged"))
                throw new AssertionError();
            for(String field:new String[]{"previous","expected_sum"}){
                try{ Quantity.check(new JSONObject().put("count","3").put("cap","20").put("total","51")
                    .put(field,rule.getString(field))); throw new AssertionError(); }
                catch(IllegalArgumentException expected){}
            }
            System.out.println("PASS reopened revisions: excess, lost units, corrected allocation, duplicate read");
        } finally { java.nio.file.Files.deleteIfExists(file); }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==1){
            System.out.println(Quantity.check(new JSONObject(args[0])));
            return;
        }
        if(!test("each","mean","17","3","20").equals("unverified") ||
           !test("each","items","23,15,13","3","20").equals("exceeded") ||
           !test("mean","items","23,15,13","3","20").equals("within") ||
           !test("total","items","0.1,0.2","2","0.3").equals("within"))throw new AssertionError();
        for(String v:new String[]{"2","1,2,3","-1,2","1,NaN","1e3,2"}){
            try{test("each","items",v,"2","10");throw new AssertionError();}
            catch(IllegalArgumentException expected){}
        }
        for(String key:new String[]{"items","path","mean"}){
            try{Quantity.check(new JSONObject().put("count","3").put("cap","20").put("total","51")
                .put(key,"17,17,17"));throw new AssertionError();}
            catch(IllegalArgumentException expected){}
        }
        reviewRevision();
        int checks=0;
        for(int total=0;total<=48;total++)for(int cap=0;cap<=24;cap++){
            boolean pass=false,fail=false;
            for(int a=0;a<=total;a++)for(int b=0;b<=total-a;b++){
                if(Math.max(Math.max(a,b),total-a-b)<=cap)pass=true;
                else fail=true;
            }
            String result=test("each","total",""+total,"3",""+cap);
            if(!result.equals(!pass?"exceeded":fail?"unverified":"within"))throw new AssertionError();
            checks++;
        }
        System.out.println(checks+" aggregate cases checked against all three-part distributions");
    }
}
