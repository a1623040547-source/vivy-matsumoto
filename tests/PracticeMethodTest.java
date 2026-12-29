package app.vivy.android;

import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONObject;

public final class PracticeMethodTest {
    // Compare a replacement-only test to the revision method on synthetic files.
    // Cases are authored, not model-generated. Each includes a correct control.
    public static void main(String[] args)throws Exception{
        Path file=Files.createTempFile("draft",".txt");
        try{
            StringBuilder signal=new StringBuilder("method|revision");
            for(String[] task:new String[][]{
                {"dispatch","north","west"},{"caption","seated","standing"},{"unit","seconds","ms"}}){
                String keep=task[0],old=task[1],fresh=task[2];
                String ok=keep+" "+fresh;
                String defect=keep.equals("caption")?fresh:ok+" "+old;
                int a=0,b=0;
                for(String candidate:new String[]{ok,defect}){
                    Files.writeString(file,candidate);
                    String artifact=Files.readString(file);
                    boolean expected=candidate.equals(ok);
                    boolean basic=artifact.contains(fresh);
                    boolean revised=basic && artifact.contains(keep) && !artifact.contains(old);
                    if(basic!=expected)a++;
                    if(revised!=expected)b++;
                }
                signal.append("|").append(keep).append(":").append(a).append(",").append(b);
            }
            if(!signal.toString().equals("method|revision|dispatch:1,0|caption:1,0|unit:1,0"))throw new AssertionError();
            for(String suffix:new String[]{"","|test:1,1","|test:0,1"}){
                JSONObject p=Practice.compare(signal+suffix,"r","local files",1,"matsu_proof","v");
                String expected=suffix.isEmpty()?"provisional":suffix.equals("|test:1,1")?"inconclusive":"contradicted";
                if(!expected.equals(Practice.review(p).getString("status")))throw new AssertionError();
            }
            try{ Practice.compare(signal+"|unit:1,0","r","files",1,"matsu_proof","v");throw new AssertionError(); }
            catch(IllegalArgumentException expected){}
            JSONObject state=new JSONObject().put("pendingCheck",new JSONObject().put("at",1));
            if(!Practice.prune(state,Practice.LIFE+1)||state.has("pendingCheck"))throw new AssertionError();
            System.out.println("PASS "+signal+" on six artifacts; held-out tie and regression rejected");
        }finally{Files.deleteIfExists(file);}
    }
}
