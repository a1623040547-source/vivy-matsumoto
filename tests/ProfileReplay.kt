package app.vivy.android

import java.io.File
import org.json.*

/** Two runs use the same disk image, with different project and thread selections. */
fun main(args:Array<String>){
    val cycle=JSONObject().put("owner","active").put("schedule",42).put("allowed",true).put("cycle","run")
    check(PreferenceIndex.scheduledRefresh(cycle,"active",42))
    check(!PreferenceIndex.scheduledRefresh(cycle,"elsewhere",42))
    check(!PreferenceIndex.scheduledRefresh(cycle,"active",41))
    check(!PreferenceIndex.scheduledRefresh(cycle.put("allowed",false),"active",42))
    val file=File(args[1])
    val disk=if(args[0]=="write")JSONObject() else JSONObject(file.readText())
    val common=disk.optJSONObject("personal")?:JSONObject()
    val local=MatsuModel.load(disk.optString("local","{}"))
    val day=86400000L
    fun row(i:Int,v:String)=JSONObject().put("preferenceProject","draft").put("uid","u$i")
        .put("sent",day*i).put("input","I use $v for everyday distances.")
    fun learn(i:Int,value:String,profile:JSONObject=common,message:JSONObject=row(i,value)){
        val before=profile.optJSONObject("preferences")?.let{JSONObject(it.toString())}
        PreferenceIndex.change(profile,local,JSONArray().put(message),"draft","u$i",
            JSONObject().put("field","units").put("value",value).put("quote",value),day*i)
        PreferenceIndex.archive(if(profile===common)"common" else "draft",before,profile.optJSONObject("preferences")){k,v->disk.put(k,v)}
    }
    fun append(p:String,day:Int){
        WorkReferences.append("main",p,JSONObject().put("job","$p-$day").put("sourceUid","$p-$day-source")
            .put("status","Completed").put("goal","NEVER_COPY_ME"),{disk.optString(it).ifEmpty{null}}){k,v->disk.put(k,v)}
    }
    fun find(p:String,job:String="",before:Int=0,room:String="main")=
        WorkReferences.lookup(room,p,job,before){disk.optString(it).ifEmpty{null}}
    // A durable reply, a lost host acknowledgement, then a full display rotation.
    val completed=JSONObject().put("job","ef39ba49-8a32-453d-b956-e20377435466")
        .put("sourceUid","prior").put("status","Completed").put("slot","one").put("thread","worker")
    val pending=MatsumotoDialogue.pendingReceipt("main","draft",completed)
    if(args[0]=="write"){
        check(MatsumotoDialogue.storeNotice("main",JSONArray(),completed,day){saved->
            saved.getJSONObject(0).put("core","done").put("preferenceProject","draft")
                .put("reply","NEVER_COPY_ME")
            val change=mapOf("archive" to "updated","index" to "new","messages" to "new")
            val memory=mutableMapOf("archive" to "prior")
            var attempts=0
            check(!pending.commit(change,memory::get){values->
                values.forEach{(k,v)->if(v==null)memory.remove(k) else memory[k]=v}
                ++attempts!=1
            })
            check(attempts==2 && memory==mapOf("archive" to "prior"))
            check(pending.commit(emptyMap(),{null}){items->items.forEach{(k,v)->disk.put(k,v)};true})
            repeat(64){saved.put(JSONObject().put("uid","turn-$it").put("core","done"))}
            check(MatsumotoDialogue.trimWindow(saved))
            disk.put("recent",saved)
            true
        })
        learn(1,"imperial")
        learn(12,"metric")
        learn(15,"imperial",local)
        for(i in 1..300)for(p in listOf("draft","draft2")){append(p,i);append(p,i)}
        val rows=JSONArray()
        repeat(65){i->rows.put(row(i,"metric").put("core","done").put("job","turn-$i"))}
        check(MatsumotoDialogue.trimWindow(rows){v->WorkReferences.retire("main",v){k,p->disk.put(k,p)}})
        val origin=row(301,"metric").put("job","turn-301").put("sent",1797955800000L)
        WorkReferences.retire("main",origin){k,p->disk.put(k,p)}
        check(!disk.toString().contains("everyday distances"))
        disk.put("personal",common).put("local",local.toString())
        check("everyday distances" !in disk.toString() && "NEVER_COPY_ME" !in disk.toString())
        file.writeText(disk.toString())
        println("600 assignment references plus typed settings: ${file.length()} bytes")
        return
    }
    val recent=disk.getJSONArray("recent")
    check(recent.length()==64 && (0 until 64).none{recent.getJSONObject(it).has("event")})
    val saved=disk.getString(pending.key)
    val known=checkNotNull(pending.replay(saved))
    check(known && MatsumotoDialogue.storeNotice("main",recent,completed,day*3,0L,known){error("duplicate report")})
    check(pending.replay(null)==false)
    for(field in listOf("thread","sourceUid","slot","revision","taskVersion")){
        val changed=JSONObject(completed.toString()).put(field,if(field=="taskVersion")2 else "different")
        check(MatsumotoDialogue.pendingReceipt("main","draft",changed).replay(saved)==null)
    }
    check(!disk.has(MatsumotoDialogue.pendingReceipt("other","draft",completed).key))
    check(!disk.has(MatsumotoDialogue.pendingReceipt("main","draft2",completed).key))
    val failed=MatsumotoDialogue.pendingReceipt("main","draft",JSONObject(completed.toString()).put("status","Failed"))
    check(pending.replay(failed.identity)==false && failed.replay(saved)==null)
    check(MatsumotoDialogue.storeNotice("main",recent,completed,day*3,0L,checkNotNull(pending.replay(failed.identity))){
        it.length()==65 && it.getJSONObject(64).getString("core")=="queued"
    })
    println("Lost acknowledgement after rotation and restart: no second report, failed-to-completed transition retained")
    val origins=JSONArray().put(row(71,"a")).put(row(72,"b").put("preferenceProject","draft2"))
    val source=checkNotNull(WorkReferences.originProject(origins,"u71"))
    check(source=="draft" && WorkReferences.originProject(origins,"u72")=="draft2")
    check(find(source,"draft-1").getJSONArray("references").length()==1)
    check(find(source,"draft2-1").getJSONArray("references").length()==0)
    check(find(source,"draft-1",room="other").getJSONArray("references").length()==0)
    check(WorkReferences.originProject(origins,"missing")==null)
    check(WorkReferences.originProject(origins.put(row(71,"a")),"u71")==null)
    for(flag in listOf("event","scheduled","opening"))
        check(WorkReferences.originProject(JSONArray().put(row(71,"a").put(flag,true)),"u71")==null)
    check(WorkReferences.originProject(JSONArray().put(row(71,"a").put("preferenceProject","")),"u71")==null)
    println("Origin project after restart, duplicate, wrong project, wrong room and event checks passed")
    val late=JSONObject().put("sourceUid","u0").put("job","late")
    fun resolve(room:String)=WorkReferences.owner(room,late){disk.optString(it).ifEmpty{null}}
    check(resolve("main")=="draft" && resolve("other")==null)
    WorkReferences.append("main",resolve("main")!!,late,{disk.optString(it).ifEmpty{null}}){k,v->disk.put(k,v)}
    check(find("draft2","late").getJSONArray("references").length()==0)
    val job="2c8753c6-2fcd-436f-b490-87028a574ed9"
    val event=JSONObject().put("job",job).put("sourceUid","u301").put("status","Completed")
    fun sent(room:String,p:String,eventRow:JSONObject=event)=
        WorkReferences.sourceSent(room,p,eventRow){disk.optString(it).ifEmpty{null}}
    check(sent("main","draft")==1797955800000L)
    check(sent("other","draft")==0L && sent("main","draft2")==0L && sent("main","draft",late)==0L)
    val old=sent("main","draft")
    val at=java.time.Instant.ofEpochMilli(old).toString()
    val arrival=old+7*day
    var recovered=JSONArray()
    var writes=0
    fun consume(now:Long)=MatsumotoDialogue.storeNotice("main",recovered,event,now,old){
        recovered=JSONArray(it.toString()); writes++; true
    }
    check(consume(arrival) && consume(arrival+day) && writes==1)
    val receipt=recovered.getJSONObject(0)
    check(receipt.getLong("sourceSent")==old && receipt.getLong("sent")==arrival)
    val guide=MatsumotoDialogue.noticeGuide(recovered,event,receipt.getLong("sourceSent"))
    check(at in guide && "task_status" in guide && "everyday" !in guide)
    receipt.put("preferenceProject","draft").put("answered",arrival).put("core","done")
    recovered.put(row(310,"metric"))
    val recalled=MatsumotoDialogue.recentWork(recovered,"u310",true)
    check(at in recalled && java.time.Instant.ofEpochMilli(arrival).toString() in recalled)
    recovered.getJSONObject(1).put("preferenceProject","draft2")
    check(MatsumotoDialogue.recentWork(recovered,"u310",true).isEmpty())
    check("sourceSentAt" !in find("draft","late").toString())
    println("Restarted late receipt: distinct source and report clocks, replay once, no cross-project or undated fallback")
    fun units(p:JSONObject)=PreferenceIndex.effective(p,common).getJSONObject("units").getString("value")
    check(units(local)=="imperial" && units(MatsuModel.load("{}"))=="metric")
    check(JSONObject(disk.getString(PreferenceIndex.key("common","units",1))).getString("source")=="u1")
    check(runCatching{learn(8,"imperial")}.isFailure)
    for(flag in listOf("generatedInput","shared","event","scheduled","shareId"))
        check(runCatching{learn(250,"metric",local,row(250,"metric").put(flag,true))}.isFailure)
    local.put("enabled",false)
    check(PreferenceIndex.effective(local,common).length()==0 && runCatching{learn(301,"imperial")}.isFailure)
    local.put("enabled",true)
    learn(302,"forget",local)
    check(units(local)=="metric")
    val archived=JSONObject(disk.getString(PreferenceIndex.key("common","units",1)))
    val second=checkNotNull(PreferenceIndex.current(common,"units"))
    val beforeReview=JSONObject(common.getJSONObject("preferences").toString())
    PreferenceIndex.correct(common,"units",second,archived,day*303)
    PreferenceIndex.archive("common",beforeReview,common.getJSONObject("preferences")){k,v->disk.put(k,v)}
    val current=checkNotNull(PreferenceIndex.current(common,"units"))
    check(current.getInt("revision")==3 && current.getInt("restoredFrom")==1 && units(local)=="imperial")
    check(JSONObject(disk.getString(PreferenceIndex.key("common","units",2))).getString("value")=="metric")
    check(runCatching{PreferenceIndex.correct(common,"units",second,null,day*304)}.isFailure)
    check(runCatching{learn(302,"metric")}.isFailure)
    val oldStyle=JSONObject().put("mode","brief").put("revision",1)
    val style=JSONObject().put("mode","plain").put("revision",2).put("source","chat")
    local.put("communication",style).put("enabled",false)
    PreferenceIndex.correct(local,"style",style,oldStyle,day*303)
    check(MatsumotoDialogue.style(local).isEmpty())
    local.put("enabled",true)
    check(MatsumotoDialogue.style(local).contains("concise"))
    learn(305,"forget")
    check(!disk.has(PreferenceIndex.key("common","units",2)))
    check(!disk.has(PreferenceIndex.key("common","units",1)))
    var before=0
    val jobs=mutableSetOf<String>()
    do{
        val page=find("draft",before=before)
        val rows=page.getJSONArray("references")
        for(i in 0 until rows.length())check(jobs.add(rows.getJSONObject(i).getString("job")))
        before=page.optInt("before")
    }while(before>0)
    check(jobs.size==301 && jobs.remove("late") && jobs.all{it.startsWith("draft-")})
    check(find("draft","draft-1").getJSONArray("references").length()==1)
    check(find("draft","draft2-1").getJSONArray("references").length()==0)
    check(find("draft","draft-1",room="other").getJSONArray("references").length()==0)
    WorkReferences.append("main","draft",event,{disk.optString(it).ifEmpty{null}},old){k,v->disk.put(k,v)}
    WorkReferences.append("main","draft",event,{disk.optString(it).ifEmpty{null}},arrival){k,v->disk.put(k,v)}
    val dated=find("draft",job).getJSONArray("references").getJSONObject(0)
    check(dated.getString("sourceSentAt")==at && !dated.has("sent") && !dated.has("goal"))
    check(find("draft2",job).getJSONArray("references").length()==0)
    println("300/300 paged, oldest exact hit, cross-room and cross-project rejected, typed precedence, correction, pause, forget passed")
}
