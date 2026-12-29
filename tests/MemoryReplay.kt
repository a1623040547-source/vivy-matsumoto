package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Run write and reopen in separate JVMs. The file emulates a serialized
// key/value store, not Android startup, filesystem allocation or encryption.
fun main(args:Array<String>) {
    val file=File(args[1])
    val day=86400000L
    val today=System.currentTimeMillis()
    val disk=if(args[0]=="write")JSONObject() else JSONObject(file.readText())
    val projects=listOf("p","p:1")
    fun row(p:String,i:Int,body:String)=JSONObject().put("uid","$p-$i").put("sent",today-(300-i)*day)
        .put("input",body).put("preferenceProject",p).put("core","done")
    fun revise(p:String,s:JSONObject,i:Int,mode:String){
        val before=s.optJSONObject("communication")
        val msg=row(p,i,"From now on use $mode")
        MatsuModel.preference(s,JSONArray().put(msg),msg.getString("uid"),p,"use $mode",mode,msg.getLong("sent"))
        StyleHistory.change(p,before,s.optJSONObject("communication")){k,v->disk.put(k,v)}
    }
    val evidenceFile=File(file.parentFile,"notes.json")
    val savedNotes=if(args[0]=="write")JSONObject() else JSONObject(evidenceFile.readText())
    for(p in projects){
        val topic="delivery"
        val value=if(p=="p")"print" else "audio"
        val s=MatsuModel.load(savedNotes.optString(p,"{}"))
        fun pin(i:Int,quote:String,previous:Int){
            val rows=JSONArray().put(row(p,i,"Remember $quote"))
            val expected=s.optJSONObject("evidence")?.let{JSONObject(it.toString())}
            val entry=ProjectEvidence.record(s,rows,p,"$p-$i",JSONObject().put("topic",topic)
                .put("quote",quote).put("previous",previous),today)
            s.put("pendingEvidence",entry)
            ProjectEvidence.changes(p,expected,s,topic){k,v->savedNotes.put(k,v)}
            savedNotes.put(p,s.toString())
        }
        if(args[0]=="write"){
            check(runCatching{pin(0,"transcript",0)}.isFailure)
            s.put("excerpts",true).put("excerptChange",today-301*day)
            pin(0,"transcript",0)
            pin(60,value,1)
            check("transcript" !in s.toString())
            continue
        }
        fun note(n:Int)=ProjectEvidence.read(s,topic,n){savedNotes.optString(ProjectEvidence.key(p,topic,it))}
        check(note(0)!!.getString("quote")==value && note(0)!!.getString("source")=="$p-60")
        s.put("excerpts",false)
        check(note(0)==null && runCatching{pin(299,"private",2)}.isFailure)
        s.put("excerpts",true)
        check(note(1)!!.getString("status")=="superseded" && note(3)==null)
        check(runCatching{pin(299,"stale",1)}.isFailure)
        val selection=row(p,298,"use the red version").put("generatedInput",true).put("choiceSnapshot","red version")
        val other=projects.first{it!=p}
        fun receipt(id:String,status:String)=JSONObject().put("event",JSONObject().put("sourceUid","$id-297")
            .put("job","job-$id").put("status",status))
        val rows=JSONArray().put(row(p,297,"red cover").put("thread","first"))
            .put(receipt(p,"failed")).put(row(other,297,"red private")).put(receipt(other,"done"))
            .put(receipt(p,"done")).put(selection)
        val add=JSONObject().put("topic",topic).put("quote","red").put("previous",2)
        check(runCatching{ProjectEvidence.record(s,rows,p,"$p-298",add,today)}.isFailure)
        rows.put(row(p,299,"red external").put("shareId","shared")).put(row(p,300,"Which?").put("thread","second"))
        fun find()=ProjectEvidence.recent(s,rows,p,"$p-300","red")
        val recent=find()
        check(recent.length()==2 && recent.getJSONObject(0).getString("temporarySelection")=="red version")
        check(recent.getJSONObject(1).getJSONArray("receipts").getJSONObject(0).getString("job")=="job-$p")
        check(listOf("failed","private","external").none{it in recent.toString()})
        check(note(0)!!.getString("quote")==value)
        s.put("enabled",false)
        check(note(0)==null && runCatching{find()}.isFailure)
        val index=s.getJSONObject("evidence")
        MatsuModel.clear(s)
        ProjectEvidence.changes(p,index,s,null){k,v->savedNotes.put(k,v)}
        check(!savedNotes.has(ProjectEvidence.key(p,topic,1)) && !savedNotes.has(ProjectEvidence.key(p,topic,2)))
    }
    if(args[0]=="write")evidenceFile.writeText(savedNotes.toString())
    else println("Saved excerpts ${evidenceFile.length()} bytes; cross-thread receipt, supersession, temporary decision, scope, erasure passed")
    if(args[0]=="write"){
        val turns=JSONArray().put(row("p",0,"pending").put("core","active"))
        for(i in 0 until 300)for(p in projects){
            turns.put(row(p,i+1,"$p item $i").put("choiceSnapshot","$p decision $i"))
            check(MatsumotoDialogue.trimWindow(turns))
            val s=MatsuModel.load(disk.optString(p,"{}"))
            if(i==0)revise(p,s,i,"plain")
            if(i==60)revise(p,s,i,if(p=="p")"brief" else "detailed")
            s.put("round",i+1)
            MatsuModel.vote(s,if(p=="p")"B" else "A",today-(300-i)*day)
            Practice.prune(s,today-(300-i)*day)
            disk.put(p,s.toString())
        }
        check(turns.length()==64 && turns.getJSONObject(0).getString("core")=="active")
        File(file.parentFile,"turns.json").writeText(turns.toString())
        file.writeText(disk.toString())
        println("300 days, ${file.length()} bytes")
        return
    }
    val full=JSONArray()
    repeat(65){full.put(JSONObject().put("core","active"))}
    check(!MatsumotoDialogue.trimWindow(full) && full.length()==65)
    val saved=File(file.parentFile,"turns.json")
    val turns=JSONArray(saved.readText())
    check(turns.getJSONObject(0).getString("input")=="pending")
    check(turns.getJSONObject(63).getString("input")=="p:1 item 299")
    val receipts=JSONArray()
    for(p in projects){
        receipts.put(row(p,1,"topic $p"))
        for(status in listOf("failed","done"))receipts.put(JSONObject().put("event",JSONObject()
            .put("sourceUid","$p-1").put("job","job-$p").put("status",status)))
    }
    receipts.put(row("p",2,"status"))
    val index=MatsumotoDialogue.recentWork(receipts,"p-2",true)
    check("job-p" in index && "job-p:1" !in index && "failed" !in index && "done" in index)
    val follow=row("p",301,"Follow up")
    turns.put(follow)
    val recalled=MatsumotoDialogue.foreground(turns,follow.getString("uid"),"",true)
    check("p item 299" in recalled && "p decision 299" in recalled && "p:1 item" !in recalled && "p:1 decision" !in recalled)
    println("600 turns; hot window ${saved.length()} bytes; project decision retained across restart")
    val history=JSONArray()
    for(p in projects)history.put(row(p,298,if(p=="p")"AMBER" else "COBALT").put("core","interrupted"))
    for(p in projects){
        val s=MatsuModel.load(disk.getString(p))
        val mode=if(p=="p")"brief" else "detailed"
        check(s.getJSONArray("votes").length()==48)
        Practice.prune(s,today)
        check(MatsuModel.communication(s,today)==mode)
        fun lookup(i:Int)=StyleHistory.lookup(p,s,i,today){disk.optString(it)}
        check(lookup(1)!!.getString("source")=="$p-0" && lookup(1)!!.getString("status")=="superseded")
        check(lookup(0)!!.getString("source")=="$p-60" && lookup(3)==null)
        check(runCatching{revise(p,s,1,"plain")}.isFailure)
        revise(p,s,60,mode)
        check(lookup(0)!!.getInt("revision")==2)
        val row=row(p,300,"Continue")
        history.put(row)
        val prompt=MatsumotoDialogue.foreground(history,row.getString("uid"),MatsumotoDialogue.style(s),true)
        check(("AMBER" in prompt)==(p=="p") && ("COBALT" in prompt)==(p!="p") && prompt.length<=2200)
        check("plain explanations" !in prompt && "superseded" !in prompt)
        File(file.parentFile,"$p.prompt").writeText(prompt)
        s.put("enabled",false)
        check(lookup(0)==null && MatsumotoDialogue.style(MatsuModel.load(s.toString())).isEmpty())
        check(runCatching{revise(p,s,299,"plain")}.isFailure)
        s.put("enabled",true)
        check(lookup(0)!!.getString("mode")==mode)
        revise(p,s,299,"forget")
        check(lookup(0)==null && runCatching{revise(p,s,60,mode)}.isFailure)
    }
    check(disk.length()==projects.size)
    val legacy=JSONObject().put("communication",JSONObject().put("at",today-100*day).put("mode","brief"))
    Practice.prune(legacy,today)
    check(!legacy.has("communication"))
    println("Reopened both scopes, supersession, replay, interruption, pause, erasure and legacy expiry passed")
}
