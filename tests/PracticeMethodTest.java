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
            JSONObject trial=Practice.compare(signal.toString(),"r","local files",1,"matsu_proof","v1");
            JSONObject project=new JSONObject().put("enabled",true).put("pendingCheck",trial);
            Practice.Binding unused=(key,role)->{throw new AssertionError("unnecessary role discovery");};
            if(Practice.topics(project,1,unused).length()!=0)throw new AssertionError();
            Practice.accept(project,Practice.review(trial));
            String snapshot=project.toString();
            for(String active:new String[]{"v1","v2",null}){
                Practice.Binding resolve=(key,role)->"revision".equals(key) && "matsu_proof".equals(role)?active:null;
                JSONObject direct=Practice.current(project,"revision","",2,resolve);
                boolean advertised=Practice.topics(project,2,resolve).length()==1;
                if(advertised!="v1".equals(active) || direct.has("binding"))throw new AssertionError();
                if(advertised ? !"@revision:".equals(direct.getString("query")) :
                        !"method_changed".equals(direct.getString("status")) || direct.length()!=1)throw new AssertionError();
            }
            if(!snapshot.equals(project.toString()))throw new AssertionError();
            if(Practice.topics(project,Practice.LIFE+1,unused).length()!=0)throw new AssertionError();
            project.put("enabled",false);
            if(Practice.topics(project,2,unused).length()!=0)throw new AssertionError();
            System.out.println("PASS bound discovery, changed or missing role, expiry, pause and immutable evidence");
            JSONObject state=new JSONObject().put("pendingCheck",new JSONObject().put("at",1));
            if(!Practice.prune(state,Practice.LIFE+1)||state.has("pendingCheck"))throw new AssertionError();
            System.out.println("PASS "+signal+" on six artifacts; held-out tie and regression rejected");
        }finally{Files.deleteIfExists(file);}
    }
}
