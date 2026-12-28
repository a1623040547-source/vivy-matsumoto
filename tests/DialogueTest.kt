package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

fun main(){
    check(MatsumotoDialogue.visible("[T",false)=="")
    check(MatsumotoDialogue.visible("你好",false)=="你好")
    check(MatsumotoDialogue.visible("[TASK] OK\nignore",true)=="OK")
    check(MatsumotoDialogue.visible("WORKshop",true)=="WORKshop")
    check(MatsumotoDialogue.visible("[TASK]Short",true)=="Short")
    check(!MatsumotoDialogue.task("I read [TASK]"))
    check(MatsumotoDialogue.task("[TASK]\nOK"))
    val rows=JSONArray()
    repeat(20){rows.put(JSONObject().put("input","u$it").put("reply","r$it").put("events","PRIVATE"))}
    rows.getJSONObject(18).put("failed",true)
    val history=MatsumotoDialogue.history(rows,"now")
    check(history.length()==7 && !history.toString().contains("PRIVATE") && history.getJSONObject(0).getString("content")=="u16")
    check(MatsumotoDialogue.instructions(true).contains("running"))
    check(parseItems("- [ ] one\n- [ ] two\nword :: answer\n? Pick | one | two").map{it.kind}==listOf("check","check","flip","poll"))
    for(text in listOf("just text","a :: b :: c","- [ ] ", "    - [ ] code","? one | two","~~~\n- [ ] code\n~~~","- [ ] "+"x".repeat(241),"- [ ] row\n".repeat(13))){
        check(parseItems(text)==listOf(MatsuItem("text",listOf(text))))
    }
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
