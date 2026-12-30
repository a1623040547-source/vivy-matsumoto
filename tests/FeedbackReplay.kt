package app.vivy.android

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

// Run in two processes. The durable source is the conversation, never a guessed user trait.
fun main(args:Array<String>){
    val path=File(args[1])
    val dialogue=MatsumotoDialogue
    val model=MatsuModel.load("{}")
    if(args[0]=="write"){
        val rows=JSONArray()
        check(dialogue.style(model).isEmpty())
        check(dialogue.welcome(rows,"intro","What would you like to change?","p",1)!=null)
        for(n in 1..2){
            val row=JSONObject().put("uid","owner$n").put("preferenceProject","p").put("core","done")
                .put("input","Try another version").put("sent",10*n).put("answered",10*n+1)
                .put("reply","Try this.\n@interaction [\"choice\",\"Layout $n\",\"Wide\",\"Tall\"]")
            RoomInteraction.finish(row)
            rows.put(row)
            check(dialogue.answer(rows,"p",row.getJSONObject("interaction").getString("id"),-1,false,10L*n+2))
        }
        path.writeText(rows.toString())
        println("Saved two distinct answers")
    }else{
        val rows=JSONArray(path.readText())
        val uid=rows.getJSONObject(rows.length()-1).getString("uid")
        val hint=dialogue.turnStyle(model,rows,"p",uid,24)
        val guide=dialogue.foreground(rows,uid,hint,true)
        check("open question" in guide && "Layout 2" in guide)
        check(dialogue.turnStyle(model,rows,"other",uid,24).isEmpty())
        check(model.length()==1 && !model.has("revision"))
        rows.put(JSONObject().put("uid","break").put("preferenceProject","p").put("core","queued")
            .put("input","Change of subject").put("sent",25))
        check(dialogue.turnStyle(model,rows,"p","break",25).isEmpty())
        println("Recomputed from bound sources on reopen, isolated project and next turn, hint bytes="+hint.toByteArray().size)
    }
}
