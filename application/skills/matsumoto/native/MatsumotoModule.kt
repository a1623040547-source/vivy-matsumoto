package app.vivy.android

import androidx.compose.runtime.Composable
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal class MatsuStore(private val host:Main, private val boundProject:(()->String)?=null) {
    private val prefs=SkillUserSpace(host,"matsumoto").data
    private fun scope():String {
        boundProject?.let { return "project."+it() }
        val target=host.skills.target()
        require(!target.optBoolean("unavailable"))
        return "project."+target.getString("id")
    }
    private val key=scope()
    fun read(cleanup:Boolean=false):JSONObject {
        require(scope()==key)
        val state=MatsuModel.load(prefs.getString(key,"{}") ?: "{}")
        if(Practice.prune(state,System.currentTimeMillis()) && cleanup)prefs.edit().putString(key,state.toString()).apply()
        return state
    }
    private fun summaryKey(member:String)="review.$member.${key.removePrefix("project.")}"
    // A durable override is also the recovery marker. Never touch the old
    // member data before publishing the whole project. Cleanup can restart.
    private fun retireLegacy(){
        val project=key.removePrefix("project.")
        for(member in listOf("matsu_proof","matsu_lens")){
            if(prefs.getString(summaryKey(member),null)==null)continue
            val legacy=SkillUserSpace(host,member).data
            if(legacy.getString(project,null)!=null)legacy.edit().remove(project).commit()
        }
    }
    init { retireLegacy() }
    fun summary(member:String):String {
        require(scope()==key)
        return prefs.getString(summaryKey(member),null)
            ?: SkillUserSpace(host,member).data.getString(key.removePrefix("project."),null) ?: "{}"
    }
    // Match the pending receipt on fresh state. A derived check must never
    // invalidate a report revision or overwrite another in-flight edit.
    fun finishReview(record:JSONObject) {
        require(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())
        val state=read()
        Practice.accept(state,record)
        prefs.edit().putString(key,state.toString()).apply()
    }
    // All calls from Compose or SkillGuide run on the Android main thread.
    fun edit(revision:Int, evidenceTopic:String?=null, reviews:JSONObject?=null, change:(JSONObject)->Unit):JSONObject {
        require(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())
        val s=read()
        check(s.optInt("revision")==revision)
        val previous=s.optJSONObject("preferences")?.let{JSONObject(it.toString())}
        val before=s.optJSONObject("communication")
        val oldIndex=s.optJSONObject("evidence")?.let{JSONObject(it.toString())}
        change(s)
        s.put("revision",revision+1)
        val writes=linkedMapOf<String,String?>()
        PreferenceIndex.archive(key,previous,s.optJSONObject("preferences")) { k,v -> writes[k]=v }
        StyleHistory.change(key,before,s.optJSONObject("communication")) { k,v -> writes[k]=v }
        ProjectEvidence.changes(key,oldIndex,s,evidenceTopic){ k,v -> writes[k]=v }
        if(reviews!=null){
            writes[summaryKey("matsu_proof")]=reviews.getJSONObject("proof").toString()
            writes[summaryKey("matsu_lens")]=reviews.getJSONObject("lens").toString()
        }
        val clearTaste=s.remove("clearTaste")==true
        writes[key]=s.toString()
        if(clearTaste) synchronized(prefs){
            val prior=JSONObject(prefs.getString(tasteKey,"{}")!!)
            writes[tasteKey]=JSONObject().put("at",System.currentTimeMillis())
                .put("paused",prior.optBoolean("paused")).toString()
            commitBatch(writes)
        } else commitBatch(writes)
        if(reviews!=null)retireLegacy()
        return s
    }
    private fun commitBatch(writes:Map<String,String?>){
        fun commit(batch:Map<String,String?>):Boolean {
            val editor=prefs.edit()
            for((k,v) in batch)if(v==null)editor.remove(k) else editor.putString(k,v)
            return editor.commit()
        }
        // Android publishes the entire map in memory even when disk I/O fails.
        val beforeWrite=writes.keys.associateWith{prefs.getString(it,null)}
        if(!commit(writes)){
            check(commit(beforeWrite)){"Project storage unavailable"}
            error("Project update rolled back")
        }
    }
    fun evidence(s:JSONObject,revision:Int):JSONObject? {
        require(scope()==key)
        return StyleHistory.lookup(key,s,revision,System.currentTimeMillis()){prefs.getString(it,null)}
    }
    fun note(state:JSONObject,topic:String,n:Int=0,ownerReview:Boolean=false):JSONObject? {
        require(scope()==key)
        return ProjectEvidence.read(state,topic,n,ownerReview){prefs.getString(ProjectEvidence.key(key,topic,it),null)}
    }
    private val tasteKey get()="taste."+key.removePrefix("project.")
    fun hasTaste():Boolean=JSONObject(prefs.getString(tasteKey,"{}")!!).optJSONObject("items")?.length()?.let{it>0}==true
    fun personal():JSONObject=JSONObject(prefs.getString(PreferenceIndex.PERSONAL,"{}")!!)
    fun editPersonal(change:(JSONObject)->Unit):JSONObject{
        require(scope()==key && android.os.Looper.myLooper()==android.os.Looper.getMainLooper())
        val profile=personal()
        val previous=profile.optJSONObject("preferences")?.let{JSONObject(it.toString())}
        change(profile)
        val writes=linkedMapOf<String,String?>()
        PreferenceIndex.archive(PreferenceIndex.PERSONAL,previous,profile.optJSONObject("preferences")){k,v->writes[k]=v}
        writes[PreferenceIndex.PERSONAL]=profile.toString()
        commitBatch(writes)
        return profile
    }
    // Local review is available even while model access to preferences is paused.
    fun previous(field:String,shared:Boolean,head:JSONObject):JSONObject?{
        require(scope()==key && (!shared || field!="style"))
        val n=head.optInt("revision")-1
        if(n<1)return null
        val address=if(field=="style")StyleHistory.key(key,n)
            else PreferenceIndex.key(if(shared)PreferenceIndex.PERSONAL else key,field,n)
        val saved=prefs.getString(address,null)?:return null
        return runCatching{JSONObject(saved).takeIf{it.optInt("revision")==n &&
            PreferenceIndex.value(it,field)!=PreferenceIndex.value(head,field)}}.getOrNull()
    }
    fun preference(field:String,audience:String,n:Int):JSONObject?{
        val local=read()
        if(!local.optBoolean("enabled"))return null
        val shared=audience=="personal"
        require(field in PreferenceIndex.fields && (shared || audience=="project"))
        val head=(if(shared)personal() else local).optJSONObject("preferences")?.optJSONObject(field)?:return null
        val latest=head.getInt("revision")
        require(n in 0..latest)
        if(n==0 || n==latest)return JSONObject(head.toString()).put("status","current")
        val k=PreferenceIndex.key(if(shared)PreferenceIndex.PERSONAL else key,field,n)
        return JSONObject(prefs.getString(k,null)?:return null).put("status","superseded")
    }
    fun collect():JSONObject {
        val s=read(cleanup=true)
        if(!s.optBoolean("enabled")) {
            val count=s.optJSONArray("votes")?.length()
            MatsuModel.prune(s,System.currentTimeMillis())
            return if(s.optJSONArray("votes")?.length()==count)s else edit(s.optInt("revision")){MatsuModel.prune(it,System.currentTimeMillis())}
        }
        val before=s.optJSONObject("model")?.toString()
        MatsuModel.update(s,System.currentTimeMillis())
        return if(s.optJSONObject("model")?.toString()==before) s
            else edit(s.optInt("revision")){ MatsuModel.update(it,System.currentTimeMillis()) }
    }
}

internal class MatsumotoModule : SkillModule, SkillPages {
    override val id="matsumoto"
    override val actions=setOf("inspect","report","refresh","recurring","practice","preference","recall","record","learn","work_refs")
    override val routes=setOf("overview","seed")
    @Composable override fun Page(host:Main, route:String, zh:Boolean, open:(String)->Unit) {
        if(route=="seed") SeedPage(host,zh) else {
            TextButton(onClick={host.skills.composeInChat()}){Text(MatsuText.chat(zh))}
            MatsuData(host,zh)
        }
    }
    // The report is durable before the local review starts. A later refresh
    // can resume after process death. A stale review cannot revive deleted data.
    private fun review(host:Main,store:MatsuStore,state:JSONObject) {
        if(!state.optBoolean("enabled"))return
        val pending=state.optJSONObject("pendingCheck")?:return
        host.io.execute {
            val record=runCatching{Practice.review(pending)}.getOrNull()?:return@execute
            host.runOnUiThread {
                if(!host.isDestroyed)runCatching {
                    store.finishReview(record)
                }
            }
        }
    }
    private fun method(active:List<InstalledSkill>,key:String):InstalledSkill {
        require(key.matches(Regex("[a-z][a-z_]{2,36}")))
        val roles=active.single{it.id==id}.members
        return active.single{it.id in roles && it.resources["method"]?.contains("@$key:")==true}
    }
    override fun execute(guide:SkillGuide, request:JSONObject) {
        if(!guide.current()) return
        val host=guide.host
        val result=runCatching {
            val op=request.getString("action")
            val activeSkills by lazy { host.skills.library.forTurn() }
            val binding=Practice.Binding { key, role ->
                runCatching { method(activeSkills,key) }.getOrNull()?.takeIf { it.id==role }?.binding
            }
            // Foreground evidence belongs to the sending room, not the worker mount.
            val prefs by lazy { SkillUserSpace(host,id).data }
            val rows by lazy { org.json.JSONArray(prefs.getString("conversation.device","[]")!!) }
            val room by lazy { checkNotNull(prefs.getString("core.room.conversation.device",null)) }
            fun currentOrigin()=checkNotNull(guide.roomMessageId(room))
            val origin by lazy { currentOrigin() }
            fun bound():String {
                check(currentOrigin()==origin)
                return checkNotNull(WorkReferences.originProject(rows,origin))
            }
            if(op=="work_refs"){
                return@runCatching WorkReferences.lookup(room,bound(),request.optString("job"),request.optInt("before")){
                    prefs.getString(it,null)
                }
            }
            val roomAction=guide.roomMessageId()!=null
            // Room callers cannot fall back to another role's project profile.
            val store=if(roomAction || op in setOf("learn","record","recall","preference"))
                MatsuStore(host,::bound) else MatsuStore(host)
            if(host.agentScope!=null && !roomAction && op!="practice"){
                check(host.agentScope=="$id/$room" && op=="refresh")
                val schedules=guide.schedule(JSONObject().put("action","list")).getJSONArray("schedules")
                val schedule=(0 until schedules.length()).asSequence().map(schedules::getJSONObject)
                    .singleOrNull { it.optString("job")==guide.taskKey } ?: error("inactive schedule")
                check(PreferenceIndex.scheduledRefresh(store.read(),host.thread,schedule.getInt("id")))
            }
            if(op=="recall" || op=="record" || op=="learn"){
                val project=bound()
                val target=host.skills.target().takeIf { it.optString("id")==project } ?: JSONObject()
                val state=store.read()
                if(!state.optBoolean("enabled"))return@runCatching JSONObject().put("status","paused")
                val audience=request.optString("audience","project")
                if(op=="learn"){
                    require(audience=="project" || audience=="personal")
                    var result=JSONObject()
                    val write:(JSONObject)->Unit={profile->
                        result=PreferenceIndex.change(profile,state,rows,project,origin,request,System.currentTimeMillis())
                        if(audience=="project" && !result.has("removed") && !result.has("seq")){
                            result.put("seq",guide.messageSeq).put("workspaceRevision",target.optString("revision"))
                        }
                    }
                    if(audience=="personal")store.editPersonal(write)
                    else store.edit(state.optInt("revision"),change=write)
                    return@runCatching result
                }
                if(request.has("field"))return@runCatching JSONObject().put("preference",
                    store.preference(request.getString("field"),audience,request.optInt("version"))?:JSONObject.NULL)
                val topic=request.optString("topic")
                if(op=="record"){
                    if(!state.optBoolean("excerpts"))return@runCatching JSONObject()
                        .put("status","project_notes_disabled").put("saved",false)
                    val updated=store.edit(state.optInt("revision"),topic){profile->
                        val entry=ProjectEvidence.record(profile,rows,project,origin,request,System.currentTimeMillis())
                        entry.put("job",guide.taskKey).put("seq",guide.messageSeq).put("workspaceRevision",target.optString("revision"))
                        profile.put("pendingEvidence",entry)
                    }
                    return@runCatching updated.getJSONObject("evidence").getJSONObject(topic)
                }
                val query=request.optString("query")
                val recent=ProjectEvidence.recent(state,rows,project,origin,query)
                val out=JSONObject().put("observations",recent).put("preferences",PreferenceIndex.effective(state,store.personal()))
                if(topic.isNotBlank()){
                    val n=if(request.has("version"))request.getInt("version") else 0
                    val note=store.note(state,topic,n)
                    return@runCatching out.put("record",note?:JSONObject.NULL)
                }
                val matches=org.json.JSONArray()
                val index=if(state.optBoolean("excerpts"))state.optJSONObject("evidence") else null
                index?.keys()?.asSequence()?.filter{
                    it.contains(query,true) || store.note(state,it)?.getString("quote")?.contains(query,true)==true
                }?.take(5)?.forEach{matches.put(it)}
                return@runCatching out.put("topics",matches)
            }
            if(op=="practice"){
                val key=request.getString("topic")
                return@runCatching Practice.current(store.read(),key,request.optString("pairs"),System.currentTimeMillis(),binding)
            }
            var assessment:String?=null
            val s=when(op) {
                "preference" -> {
                    val project=bound()
                    store.edit(store.read().optInt("revision")){
                        MatsuModel.preference(it,rows,origin,project,
                            request.getString("quote"),request.getString("mode"),System.currentTimeMillis())
                        val current=it.optJSONObject("communication")
                        if(current!=null && !current.has("seq")){
                            current.put("seq",guide.messageSeq)
                            host.skills.target().takeIf { it.optString("id")==project }?.let { target ->
                                current.put("workspaceRevision",target.optString("revision"))
                            }
                        }
                    }
                }
                "inspect" -> store.read()
                "refresh" -> store.collect()
                "report" -> store.edit(request.getInt("revision")) {
                    MatsuModel.publish(it,request)
                    val target=host.skills.target()
                    if(roomAction)check(target.optString("id")==bound())
                    val revision=target.optString("revision")
                    it.put("sourceRevision",revision)
                    if(request.has("contrast")){
                        assessment=when{
                            !it.optBoolean("enabled")->"disabled"
                            it.has("pendingCheck")->"busy"
                            else->runCatching{
                                val signal=request.getString("contrast")
                                val evidence=request.getString("evidence")
                                val now=System.currentTimeMillis()
                                val pending=if(signal.startsWith("method|")){
                                    val role=method(activeSkills,signal.substringAfter('|').substringBefore('|'))
                                    Practice.compare(signal,revision,evidence,now,role.id,role.binding)
                                }else Practice.prepare(signal,revision,evidence,now)
                                it.put("pendingCheck",pending)
                                "queued"
                            }.getOrDefault("invalid")
                        }
                    }
                }
                "recurring" -> {
                    val state=store.read()
                    require(state.optBoolean("allowed") && state.optString("owner")==host.thread)
                    val prompt="Matsumoto · "+state.getString("cycle")+" · Call matsumoto.refresh first. Stop immediately if recurring is false or cycle differs. Respect current goal and permissions only. If work remains, verify project evidence and advance one reversible step using workflow. Stop when done. Never publish externally."
                    fun matches(list:JSONObject):Int {
                        val rows=list.getJSONArray("schedules")
                        for(i in 0 until rows.length()) {
                            val row=rows.getJSONObject(i)
                            if(row.optString("body")==prompt) return row.getInt("id")
                        }
                        return -1
                    }
                    var found=matches(guide.schedule(JSONObject().put("action","list")))
                    if(found<0) found=matches(guide.schedule(JSONObject().put("action","create")
                        .put("prompt",prompt).put("everyMinutes",60).put("atMs",System.currentTimeMillis()+3600000L)))
                    require(found>=0)
                    store.edit(state.optInt("revision")){it.put("schedule",found)}
                }
                else -> error("unknown action")
            }
            if((op=="report" || op=="refresh") && s.has("pendingCheck"))runCatching{review(host,store,s)}
            val active=s.optBoolean("allowed") && s.optString("owner")==host.thread
            JSONObject().put("revision",s.optInt("revision")).put("round",s.optInt("round"))
                .put("report",s.optJSONObject("report")).put("feedback",s.optString("feedback"))
                .put("choice",s.optString("choice")).put("sourceRevision",s.optString("sourceRevision"))
                .put("learning",assessment).put("recurring",active).apply {
                    if(s.optBoolean("enabled")){
                        s.optJSONObject("pendingCheck")?.let{put("queuedCheck",it.getString("receipt"))}
                        if(op=="inspect" && s.has("checks")){
                            val index=Practice.topics(s,System.currentTimeMillis(),binding)
                            if(index.length()>0)put("topics",index)
                        }
                    }
                    if(op=="inspect")put("styleEvidence",store.evidence(s,if(request.has("style_revision"))request.getInt("style_revision") else 0))
                    if(active) put("cycle",s.optString("cycle")).put("schedule",s.optInt("schedule",-1))
                    if(op=="preference" || op=="inspect")put("communication",MatsuModel.communication(s,System.currentTimeMillis()))
                    if(s.optBoolean("enabled")) put("estimate",s.optJSONObject("model"))
                }
        }
        if(!guide.current())return
        result.onSuccess { guide.finish(JSONObject().put("ok",true).put("data",it)) }
            .onFailure { guide.fail(when(it) {
                is MatsuModel.ReportError -> it.message ?: "invalid_report"
                is IllegalStateException -> "stale"
                else -> "unavailable"
            }) }
    }
}
