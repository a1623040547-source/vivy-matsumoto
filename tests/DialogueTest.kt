package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

fun main(){
    check(MatsumotoDialogue.visible("[做",false)=="")
    check(MatsumotoDialogue.visible("你好",false)=="你好")
    check(MatsumotoDialogue.visible("[做] OK\nignore",true)=="OK")
    check(MatsumotoDialogue.visible("WORKshop",true)=="WORKshop")
    check(MatsumotoDialogue.visible("[做]Short",true)=="Short")
    check(!MatsumotoDialogue.task("I read [做]"))
    check(MatsumotoDialogue.task("[做]\nOK"))
    val rows=JSONArray()
    repeat(20){rows.put(JSONObject().put("input","u$it").put("reply","r$it").put("events","PRIVATE"))}
    rows.getJSONObject(18).put("failed",true)
    val history=MatsumotoDialogue.history(rows,"now")
    check(history.length()==9 && !history.toString().contains("PRIVATE") && history.getJSONObject(0).getString("content")=="u15")
    check(MatsumotoDialogue.instructions(true).contains("running"))
    check(parseItems("- [ ] one\n- [ ] two\nword :: answer\n? Pick | one | two").map{it.kind}==listOf("check","check","flip","poll"))
    for(text in listOf("just text","a :: b :: c","- [ ] ", "    - [ ] code","? one | two","~~~\n- [ ] code\n~~~","- [ ] "+"x".repeat(241),"- [ ] row\n".repeat(13))){
        check(parseItems(text)==listOf(MatsuItem("text",listOf(text))))
    }
    check(!MatsumotoDialogue.task("[聊] [做]") && !MatsumotoDialogue.task("[做]"))
    check(!MatsumotoDialogue.task("[TASK] now"))
    check(MatsumotoDialogue.visible("[问] hello?",true)=="hello?")
    val large="x".repeat(1600)
    check(MatsumotoDialogue.history(rows,large).getJSONObject(8).getString("content")==large)
    check(MatsumotoDialogue.instructions(false,"",large).contains("[做]"))
    check(!MatsumotoDialogue.history(rows,"test",true).getJSONObject(8).getString("content").contains("[做]"))
    check(MatsumotoDialogue.history(rows,"test").getJSONObject(8).getString("content").contains("[做]"))
    val past=JSONArray().put(JSONObject().put("input","before").put("reply","yes").put("mode","[答]"))
    check(MatsumotoDialogue.history(past,"after").getJSONObject(1).getString("content")=="[答] yes")
    check(MatsumotoDialogue.mode(" [答] yes")=="[答]")
    val quoted=MatsumotoDialogue.history(past,"text with \"quotes\"").getJSONObject(2).getString("content")
    check(quoted.endsWith(JSONObject.quote("text with \"quotes\"")+"\n只回复这条。"))
    val model=JSONObject().put("consistent",true).put("hint","B").put("raw","PRIVATE")
    val state=JSONObject().put("model",model)
    check(MatsumotoDialogue.style(state)=="")
    state.put("enabled",true)
    check(MatsumotoDialogue.style(state).startsWith("Offer"))
    check(!MatsumotoDialogue.instructions(false,MatsumotoDialogue.style(state)).contains("PRIVATE"))
    check(MatsumotoDialogue.instructions(false,MatsumotoDialogue.style(state)).length<2000)
    state.put("choice","A")
    check(MatsumotoDialogue.style(state)=="")
    val deck=parseItems("- Format: \"front :: hidden back\" per card.\nword :: answer")
    check(deck.map{it.kind}==listOf("text","flip"))
    check(itemKey(deck[1],1)!=itemKey(deck[1],2))
    check(itemKey(deck[1],1)!=itemKey(MatsuItem("flip", listOf("x","y")),1))
    println("PASS bounded history, stream labels, optional items and fallback")
}
