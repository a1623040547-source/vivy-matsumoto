package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

fun main(){
    // Frozen independent cases. No method body may be opened for a rejected lookup.
    val resources=listOf("matsu_lens","matsu_proof").associateWith {
        java.io.File("application/skills/$it/method.json").readText()
    }
    for(dataset in listOf("holdout","conflicts","field","unseen","fresh","blind","mixed")){
        val cases=JSONArray(java.io.File("methods/$dataset.json").readText())
        var hits=0
        for(i in 0 until cases.length()){
            val case=cases.getJSONArray(i)
            for(language in 1 until case.length()){
                val query=case.getString(language)
                val key=case.getString(0)
                var reads=0
                val body=MatsuIndex.read(query,20700L){ role -> reads++;resources.getValue(role) }
                check(reads<=1)
                if(key=="none")check(reads==0)
                if(body.isBlank())continue
                val match=resources.values.flatMap { raw ->
                    val docs=JSONObject(raw).getJSONArray("entries")
                    (0 until docs.length()).map{docs.getJSONObject(it)}
                }.single{it.getString("text")==body}
                check(match.getString("title").startsWith("@$key:"))
                hits++
            }
        }
        check(hits>=mapOf("holdout" to 6,"conflicts" to 6,"field" to 6,"unseen" to 4,"fresh" to 6,"blind" to 17,"mixed" to 0).getValue(dataset))
    }
    val data=java.io.File("application/skills/matsu_proof/method.json").readText()
    val question="请参考已安装的方法，怎样核对并发名额上限？"
    var opened=0
    val turn=MatsuIndex.lookup(question,20000L){opened++; data}
    check(turn.body.isNotBlank() && "@capacity:" in turn.projectHint() && opened==1)
    val later=MatsuIndex.lookup(question,20000L){opened++; data.replace("Recompute","stale")}
    check(later.body.isBlank() && later.projectHint().isEmpty() && opened==2)
    val result=MatsuIndex.read(question,20000L){ check(it=="matsu_proof");data }
    check(result.startsWith("Recompute") && !result.contains("@") && !result.contains("evidence/"))
    check(MatsuIndex.read(question,20000L){ data.replace("Recompute","Injected") }.isEmpty())
    check(MatsuIndex.read(question,20000L){ null }.isEmpty())
    for(q in listOf("你好？","今天每周的例会终于开完了","怎样核对每周预览？")){
        check(MatsuIndex.read(q,20000L){error("unexpected lookup")}.isEmpty())
    }
    check(MatsumotoDialogue.instructions(false,"","文".repeat(1550),result).length<=2000)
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
    check(MatsumotoDialogue.display("[做] 已完成",false).isEmpty())
    check(MatsumotoDialogue.display("[做] 已完成",true).isEmpty())
    check(MatsumotoDialogue.display("[聊] 好的。还要什么？",true)=="好的。")
    check(MatsumotoDialogue.display("[问] Where?",true)=="Where?")
    val jobs=JSONArray()
    for(i in 1..6)jobs.put(JSONObject().put("input","topic-$i").put("reply","")
        .put("work",JSONObject().put("job","job$i").put("reply","AUTHOR-"+"a".repeat(320))))
    val brief=MatsumotoDialogue.history(jobs,"continue")
    check(brief.length()==3 && "topic-6" in brief.toString() && "topic-5" !in brief.toString() && "AUTHOR" !in brief.toString())
    println("Bounded context: "+brief.toString().length+" chars for six projects tasks")
    fun asset(role:String)=java.io.File("application/skills/$role/method.json").readText()
    check(MatsuIndex.hint("请核对并发名额上限",20000L){null}.isBlank())
    check(MatsumotoDialogue.noteAssignment("草稿").endsWith("草稿"))
    check(MatsuIndex.hint("同时借书",20000L,::asset).isBlank())
    check("@capacity:" in MatsuIndex.hint("请核对并发名额上限",20000L,::asset))
    check(MatsuIndex.hint("work on a landscape",20000L,::asset).isBlank())
    check(MatsuIndex.hint("every week check a preview",20000L,::asset).isBlank())
    check(MatsuIndex.hint("preview",23000L,::asset).isBlank())
    check(MatsumotoDialogue.needsCheck("[稿] Standard procedure"))
    check(!MatsumotoDialogue.task("[稿] Standard procedure"))
    check(MatsumotoDialogue.display("[稿] wait",false).isBlank())
    check(MatsumotoDialogue.display("[稿] complete",true)=="complete")
    check(!MatsumotoDialogue.needsCheck("[答] Simple rewrite"))
    val large="x".repeat(1600)
    check(MatsumotoDialogue.assignment(large).length<=4000)
    check(MatsumotoDialogue.assignment("new project").startsWith("new project"))
    check(MatsumotoDialogue.history(rows,large).getJSONObject(8).getString("content")==large)
    check(MatsumotoDialogue.instructions(false,"",large).contains("[做]"))
    check(!MatsumotoDialogue.history(rows,"test",true).getJSONObject(8).getString("content").contains("[做]"))
    check(MatsumotoDialogue.history(rows,"test").getJSONObject(8).getString("content").contains("[做]"))
    val past=JSONArray().put(JSONObject().put("input","before").put("reply","yes").put("mode","[答]"))
    check(MatsumotoDialogue.history(past,"after").getJSONObject(1).getString("content")=="[答] yes")
    check(MatsumotoDialogue.mode(" [答] yes")=="[答]")
    val quoted=MatsumotoDialogue.history(past,"text with \"quotes\"").getJSONObject(2).getString("content")
    check(quoted.endsWith(JSONObject.quote("text with \"quotes\"")))
    check(MatsumotoDialogue.inlineChecks("List apples and pears","- [ ] apples\n- [ ] pears"))
    for(bad in listOf("- [ ] plums","- [ ] apples\n- [ ] apples","label :: answer","text\n- [ ] apples"))
        check(!MatsumotoDialogue.inlineChecks("apples and pears",bad))
    check(MatsumotoDialogue.needsCheck("[答]\n- [ ] generated"))
    check(!MatsumotoDialogue.needsCheck("[聊] no work"))
    check(MatsumotoDialogue.echo("Good evening.","[候] Good evening.",true))
    check(MatsumotoDialogue.echo("你好？","[候]你好！",true))
    check(!MatsumotoDialogue.echo("你好？","[候]很高兴见到你。",true))
    val table="|Item|Place|\n|---|---|\n|tea|in the left drawer|"
    check(noteBlocks(table).single().rows.last()==listOf("tea","in the left drawer"))
    check(noteBlocks("Intro\n"+table+"\nEnd").size==3)
    val malformed=table+"\n|a|b|c|"
    check(noteBlocks(malformed).single().text==malformed)
    check(MatsumotoDialogue.display("[候] Good evening.",true)=="Good evening.")
    check(MatsumotoDialogue.display("[候",false).isBlank())
    check(MatsumotoDialogue.history(JSONArray().put(JSONObject().put("input","Evening").put("reply","Evening").put("mode","[候]")),"go").getJSONObject(1).getString("content").startsWith("[候]"))
    check(MatsumotoDialogue.echo("some statement","[聊] some",false))
    check(!MatsumotoDialogue.echo("some statement","[聊] some contrast",false))
    check(MatsumotoDialogue.echo("some statement","[聊] some statement",true))
    check(!MatsumotoDialogue.echo("some statement","[答] some statement",true))
    check(!MatsumotoDialogue.echo("hello","hello",true))
    check(MatsumotoDialogue.oneTurn("new").length()==1)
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
