package app.vivy.android

import org.json.JSONObject

fun main(){
    fun turn(id:String,phase:String="queued")=JSONObject().put("uid",id).put("core",phase)
    val background=turn("event").put("event",JSONObject())
    val two=listOf(turn("a","active"),turn("b"),turn("c"))
    check(MatsumotoDialogue.runnable(listOf(background)+two)==listOf("a","b"))
    check(MatsumotoDialogue.runnable(listOf(background))==listOf("event"))
    check(MatsumotoDialogue.runnable(listOf(background.put("core","active"))+two.drop(1))==listOf("event","b"))

    val delivered=JSONObject().put("job",java.util.UUID.randomUUID().toString()).put("scheduleId",7)
        .put("status","Answered").put("text","A scheduled reply")
    val saved=MatsumotoDialogue.scheduled(delivered)
    check(saved.getString("uid")==MatsumotoDialogue.scheduled(delivered).getString("uid"))
    check(!saved.has("input") && !saved.has("event") && saved.getInt("scheduled")==7)
    check(runCatching { MatsumotoDialogue.scheduled(delivered.put("text","")) }.isFailure)
    val earlier=JSONObject().put("input","private file summary")
    check("private file summary" in MatsumotoDialogue.overlap(earlier))
    for(key in listOf("shareId","shared","event","scheduled")){
        check(MatsumotoDialogue.overlap(JSONObject(earlier.toString()).put(key,"present")).isEmpty())
    }
    check(MatsumotoDialogue.overlap(earlier.put("input","\n".repeat(180))).isEmpty())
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
    val history=org.json.JSONArray()
    repeat(3){i->
        history.put(JSONObject().put("uid","req$i").put("input","topic$i"))
        val e=JSONObject().put("job",java.util.UUID.randomUUID().toString()).put("status","Completed").put("sourceUid","req$i")
        history.put(MatsumotoDialogue.notice("room",e).put("reply","private worker report"))
    }
    history.put(JSONObject().put("uid","now").put("input","different topic"))
    val first=history.getJSONObject(1).getJSONObject("event")
    val guide=MatsumotoDialogue.noticeGuide(history,first)
    check("topic0" in guide && "different topic" !in guide)
    check("topic0" !in MatsumotoDialogue.noticeGuide(org.json.JSONArray(),first))
    val refs=MatsumotoDialogue.recentWork(history,"now")
    check("topic0" !in refs && "topic1" in refs && "topic2" in refs && "worker report" !in refs)
    check(MatsumotoDialogue.recentWork(history,"req0").isEmpty())
    history.getJSONObject(4).put("shareId","share")
    check("topic2" !in MatsumotoDialogue.recentWork(history,"now"))
    history.getJSONObject(6).put("core","done")
    history.put(JSONObject().put("uid","next"))
    check(MatsumotoDialogue.recentWork(history,"next").isEmpty())
    check("topic1" in MatsumotoDialogue.recentWork(history,"next",true))
    val short=MatsumotoDialogue.foreground(history,"next","",false)
    repeat(91){history.getJSONObject(1).put("reply","trace ".repeat(320)+it)}
    check(short==MatsumotoDialogue.foreground(history,"next","",false))
    val cold=MatsumotoDialogue.foreground(history,"next","",true)
    check("topic1" in cold && "topic2" !in cold && "trace " !in cold && cold.length<=2200)
    history.getJSONObject(6).put("core","active").put("input","\n".repeat(1600))
    history.getJSONObject(2).put("input","\n".repeat(1600))
    val busy=MatsumotoDialogue.foreground(history,"next","Prefer plain explanations.",true)
    check("task_status" in busy && busy.length<=2200 && "trace " !in busy)
    println("Receipt, profile and transient feedback checks passed")
}
