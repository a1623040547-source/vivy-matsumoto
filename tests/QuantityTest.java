package app.vivy.android;

import org.json.JSONObject;

public class QuantityTest {
    static String test(String basis,String observed,String values,String n,String cap)throws Exception {
        JSONObject a=new JSONObject().put("count",n).put("cap",cap);
        return (observed.equals("items")?Quantity.fromFile(a,values.getBytes(java.nio.charset.StandardCharsets.UTF_8)):
            Quantity.check(a.put(observed,values))).getString(basis);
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
