package app.vivy.android

import org.json.JSONObject

fun main(){
    val row=JSONObject().put("uid","u").put("input","What happened?").put("thread","t").put("job","j")
    val receipt=JSONObject().put("sourceUid","u").put("goal",row.getString("input")).put("thread","t").put("job","j")
    for((status,expected) in mapOf("Running" to "active","Completed" to "interrupted","Cancelled" to "cancelled","Failed" to "interrupted")){
        check(MatsumotoDialogue.validate(row,receipt.put("status",status))==expected)
    }
    receipt.put("status","Answered").put("text","A receipt")
    check(MatsumotoDialogue.validate(row,receipt)=="done")
    for(key in listOf("thread","job","sourceUid","goal")){
        check(runCatching { MatsumotoDialogue.validate(row,JSONObject(receipt.toString()).put(key,"other")) }.isFailure)
    }
    val state=JSONObject().put("model",JSONObject().put("hint","B").put("consistent",true))
    check(MatsumotoDialogue.style(state).isEmpty())
    check(MatsumotoDialogue.style(state.put("enabled",true)).isNotBlank())
    check(MatsumotoDialogue.style(state.put("choice","A")).isEmpty())
    val poll="? Pick | Sunrise | Sunset"
    val key=itemKey(parseItems(poll).single(),0)
    val events=JSONObject().put(key,2)
    val prior=JSONObject().put("reply",poll).put("events",events)
    check("Sunset" in MatsumotoDialogue.guidance("",prior))
    events.put(key,0)
    check("Sunset" !in MatsumotoDialogue.guidance("",prior))
    val event=JSONObject().put("job",java.util.UUID.randomUUID().toString()).put("status","Completed")
    val uid=MatsumotoDialogue.notice("room",event).getString("uid")
    check(MatsumotoDialogue.notice("room",event).getString("uid")==uid)
    check(MatsumotoDialogue.notice("elsewhere",event).getString("uid")!=uid)
    check(MatsumotoDialogue.notice("room",event.put("status","Failed")).getString("uid")!=uid)
    check(MatsumotoDialogue.recall(false,true).isEmpty())
    check("session_history" in MatsumotoDialogue.recall(true,true))
    println("Receipt, profile and transient feedback checks passed")
}
