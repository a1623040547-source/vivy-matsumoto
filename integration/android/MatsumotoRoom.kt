package app.vivy.android
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates

import androidx.compose.foundation.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import androidx.compose.ui.platform.LocalView
import android.os.SystemClock
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal object MatsumotoRoom:SideRoom {
    override val entryMember get()="matsu_lens"
    override val acceptsShares get()=true
    override val supportsComparisons get()=true
    private const val id="matsumoto"
    @OptIn(ExperimentalFoundationApi::class)
    @Composable override fun Content(host:Main,port:RoomPort,zh:Boolean) {
        val ink=MatsuTone.ink
        val focus=LocalFocusManager.current
        val icon=remember(host){host.skills.artwork("matsumoto","icon")}
        val target=remember(port){host.skills.target()}
        val project=target.optString("id")
        val store=remember(host,port) { MatsuStore(host) }
        val prefs=remember { SkillUserSpace(host,id).data }

        val key=remember(prefs){RoomHandoff.deviceKey(prefs,"room."+project+"."+port.thread)}
        var messages by remember(key) { mutableStateOf(JSONArray(prefs.getString(key,"[]")!!)) }

        val draftKey = "$key.draft"
        var input by remember(draftKey) { mutableStateOf(prefs.getString(draftKey,"").orEmpty()) }

        fun edit(value:String) {
            input = value
            val editor = prefs.edit()
            if (input.isBlank()) editor.remove(draftKey) else editor.putString(draftKey,input)
            editor.apply()
        }
        var note by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf(false) }
        val view=LocalView.current
        var actions by remember { mutableStateOf("") }

        val roomKey="core.room.$key"
        var room by remember(key){mutableStateOf(prefs.getString(roomKey,null)?:UUID.randomUUID().toString().also{
            check(prefs.edit().putString(roomKey,it).commit())
        })}
        val citeKey="$draftKey.citation"
        var reference by remember(room){mutableStateOf(prefs.getString(citeKey,null)?.let{JSONObject(it)})}
        fun saveReference(selected:JSONObject?):Boolean {
            if(!port.current())return false
            if(!prefs.edit().putString(citeKey,selected?.toString()).commit()){note=MatsuText.local_error(zh);return false}
            reference=selected
            return true
        }
        fun cite(item:RoomDocument?):Boolean {
            if(!port.current())return false
            val selected=item?.let{
                JSONObject().put("preferenceProject",project).put("owner",it.owner).put("origin",it.uid).put("job",it.job)
                    .put("thread",it.thread).put("seq",it.seq).put("delegated",it.delegated)
                    .put("position",it.ref.position).put("stored",it.ref.stored).put("kind",it.ref.kind)
                    .apply { if(it.previewResult.isNotEmpty())put("previewResult",it.previewResult) }
            }
            return saveReference(selected)
        }
        // SessionLog hashes identifiers and queues metadata only. Never log labels or prompts.
        fun trace(row:JSONObject,stage:String,span:String=row.getString("uid"),count:Int=0,
                  job:String=row.optString("job"),status:String="ok"){
            val elapsed=(System.currentTimeMillis()-row.optLong("sent",System.currentTimeMillis())).coerceAtLeast(0)
            SessionLog(project,room,job.ifBlank{row.getString("uid")}).skill(id)
                .event("feedback",status,span,"room_"+stage,0,count,0,elapsed)
        }
        val metKey="$key.met"
        val shareKey="shares.$room"
        var shares by remember(room){mutableStateOf(JSONArray(prefs.getString(shareKey,"[]")!!))}
        var discarding by remember(room){mutableStateOf(false)}
        val share=shares.optJSONObject(0)
        // The host owns bytes, grants and the draft revision. Freeze only its id and display metadata.
        var picked by remember(port,room){mutableStateOf<JSONObject?>(null)}
        var loadFailed by remember(port,room){mutableStateOf(false)}
        var loading by remember(port,room){mutableStateOf(true)}
        var reload by remember(port,room){mutableIntStateOf(0)}
        LaunchedEffect(port,room,reload){
            try {
                port.attachmentDraft(room).collect { value->
                    picked=value
                    loading=false
                }
            }catch(c:CancellationException){throw c}
            catch(_:Exception){loadFailed=true;loading=false}
        }
        val blocked=share==null && (loading || loadFailed)
        val picking=port.pickingAttachments(room)
        val outgoing=remember(messages,picked,share){
            if(share!=null)null else ShareDrafts.unsent(messages,picked)
        }
        val transferring=picked!=null && outgoing==null && share==null
        fun saveShares(list:JSONArray):Boolean {
            if(!prefs.edit().putString(shareKey,list.toString()).commit()){
                note=MatsuText.share_save_error(zh)
                return false
            }
            shares=list
            return true
        }
        LaunchedEffect(room,port){
            port.sharedItems(room).collect { item->
                try {
                    val id=item.getString("id")
                    val sent=(0 until messages.length()).any{messages.getJSONObject(it).optString("shareId")==id}
                    if(sent || ShareDrafts.find(shares,id)!=null || saveShares(ShareDrafts.append(shares,item))){
                        if(!port.ackShare(room,id))note=MatsuText.share_check(zh)
                    }
                }catch(c:CancellationException){throw c}
                catch(_:Exception){note=MatsuText.share_open_error(zh)}
            }
        }
        val openedAt=remember(room){System.currentTimeMillis()}
        val anchor="reading.$room"
        val archive=remember(room){mutableStateListOf<JSONObject>()}
        val streams=remember(room){mutableStateMapOf<String,String>()}
        val liveJobs=remember(port,room){mutableStateMapOf<String,String>()}
        val waitingJobs=remember(port,room){mutableStateMapOf<String,String>()}
        var follow by remember(room){mutableStateOf(!prefs.contains("$anchor.uid"))}
        fun pending(row:JSONObject)=row.optString("core") in setOf("queued","active","retry")
        val cleanupKey="cleared.$key"
        val retiredKey="retired.$room"
        val shownIds=remember(messages){(0 until messages.length()).map{messages.getJSONObject(it).getString("uid")}.toSet()}
        var hasEarlier by remember(room){mutableStateOf<Boolean?>(null)}
        var historyFailed by remember(room){mutableStateOf(false)}
        var retryHistory by remember(room){mutableIntStateOf(0)}
        LaunchedEffect(port,room,shownIds,retryHistory){
            val batch=prefs.getString(retiredKey,"[]")!!
            try{
                // The room change and purge intent share one commit. Retry after
                // process death and acknowledge only the rooms actually cleared.
                val oldRooms=prefs.getStringSet(cleanupKey,emptySet()).orEmpty().toSet()
                if(oldRooms.isNotEmpty()){
                    for(old in oldRooms){ check(old!=room);port.clearDisplayHistory(old) }
                    val remaining=prefs.getStringSet(cleanupKey,emptySet()).orEmpty()-oldRooms
                    prefs.edit().putStringSet(cleanupKey,remaining).apply()
                }
                val available=port.prepareHistory(room,shownIds,batch)
                if(batch!="[]" && prefs.getString(retiredKey,null)==batch)prefs.edit().remove(retiredKey).apply()
                hasEarlier=available
                historyFailed=false
            }catch(c:CancellationException){throw c}
            catch(_:Exception){historyFailed=true}
        }
        fun persist(list:JSONArray,clearDraft:Boolean=false,sentShare:String?=null,pending:MatsumotoDialogue.PendingReceipt?=null):Boolean{
            val event=list.optJSONObject(list.length()-1)?.optJSONObject("event")
            val owner=event?.let{ev->MatsumotoDialogue.noticeOwner(list,ev){
                WorkReferences.owner(room,ev){prefs.getString(it,null)}
            }}
            val e=prefs.edit()
            val batch=if(pending!=null)linkedMapOf<String,String>() else null
            fun stage(k:String,v:String){
                if(batch==null)e.putString(k,v) else batch[k]=v
            }
            // Save the display outbox in the same commit as the trimmed window.
            val retired=lazy{JSONArray(prefs.getString(retiredKey,"[]")!!)}
            val evicted=mutableListOf<JSONObject>()
            val trimmed=MatsumotoDialogue.trimWindow(list){row->
                MatsumotoDialogue.retirement(row)?.let{retired.value.put(it);evicted.add(it)}
                WorkReferences.retire(room,row){k,v->stage(k,v)}
            }
            if(retired.isInitialized())stage(retiredKey,retired.value.toString())
            if(!trimmed){note=MatsuText.queue_full(zh);return false}
            if(event!=null){
                val bound=owner
                if(!bound.isNullOrBlank()){
                    val receipt=list.getJSONObject(list.length()-1).put("preferenceProject",bound)
                    WorkReferences.append(room,bound,event,{prefs.getString(it,null)},receipt.optLong("sourceSent")){
                        k,v->stage(k,v)
                    }
                }
            }
            stage(key,list.toString())
            // Receipts are not introductions and never consume a draft.
            if(pending==null)e.putBoolean(metKey,true) else check(!clearDraft && sentShare==null)
            val remaining=sentShare?.let{ShareDrafts.remove(shares,it)}
            if(remaining!=null)e.putString(shareKey,remaining.toString()).remove(anchor).remove("$anchor.uid")
            if(clearDraft)e.remove(draftKey).remove(citeKey).remove(anchor).remove("$anchor.uid")
            val committed=if(pending==null)e.commit() else pending.commit(checkNotNull(batch),
                {k->prefs.getString(k,null)}) { changes ->
                val editor=prefs.edit()
                changes.forEach{(k,v)->editor.putString(k,v)}
                editor.commit()
            }
            if(!committed){
                note=MatsuText.local_error(zh)
                return false
            }
            if(list.length()>0){
                val last=list.getJSONObject(list.length()-1)
                if(last.optString("core")=="queued" && last.optString("uid")!=messages.optJSONObject(messages.length()-1)?.optString("uid")){
                    trace(last,when{last.has("event")->"event";last.has("responseType")->last.getString("responseType");else->"text"},status="start")
                    if(last.has("responseType")){
                        val question=last.getString("responseTo")
                        trace(last,"question",question)
                        last.optJSONArray("options")?.let{ids->
                            for(i in 0 until ids.length())trace(last,"option",ids.getString(i))
                        }
                    }
                }
            }
            if(remaining!=null)shares=remaining
            // Close the live/archive seam even when a background reply retires
            // a visible turn while a page is being read.
            if(archive.isNotEmpty())archive.addAll(evicted)
            messages=list
            if(clearDraft){input="";reference=null}
            return true
        }
        fun update(uid:String,change:(JSONObject)->Unit):Boolean {
            if(!port.current())return false
            val list=MatsumotoDialogue.editWindow(messages,uid)
            val row=(0 until list.length()).map{list.getJSONObject(it)}.singleOrNull{it.optString("uid")==uid}?:return false
            if(row.has("supersededBy"))return false
            change(row)
            RoomInteraction.finish(row)
            MatsumotoDialogue.omitDeclinedMenu(list,row)
            return persist(list)
        }
        var missing by remember(port,room){mutableStateOf(false)}
        LaunchedEffect(port,room){
            while(port.current() && !port.conversation.visible())delay(200)
            if(port.current())missing=!port.conversation.connected()
        }
        fun connect(rejected:String?=null){
            val origin=room
            focus.clearFocus()
            // Connection owns authorization. Never promote the current draft to a sent turn.
            val opened=port.showConnection(forceEdit=rejected!=null){
                if(port.current() && room==origin && prefs.getString(roomKey,null)==origin && port.conversation.connected()){
                    missing=false
                    note=""
                    if(rejected!=null)update(rejected){it.remove("connectionIssue")}
                }
            }
            if(!opened)note=MatsuText.connection_unavailable(zh)
        }
        val draftQuestion=remember(messages,project,share,reference){if(share==null && reference==null)MatsumotoDialogue.latestInput(messages,project) else null}
        val selection=remember(draftQuestion,zh){MatsumotoDialogue.pendingLabels(draftQuestion,zh)}
        val feedback=if(share==null)MatsumotoDialogue.previewFeedback(reference,project) else ""
        fun send(){
            if(blocked || discarding || port.pickingAttachments(room))return
            val files=if(share!=null)null else ShareDrafts.unsent(messages,picked)
            if(files?.optString("id")!=outgoing?.optString("id"))return
            val body=if(share==null)input.trim().ifBlank{selection.ifBlank{when{
                files!=null->MatsuText.inspect_files(zh)
                feedback.isNotEmpty()->MatsuText.preview_feedback(zh)
                else->""
            }}} else share.getString("text").trim().ifBlank{
                if(share.getJSONArray("files").length()>0)MatsuText.files(zh) else ""
            }
            if(body.isBlank() || !port.current())return
            if(!port.conversation.connected()){missing=true;connect();return}
            missing=false
            val row=JSONObject().put("uid",UUID.randomUUID().toString()).put("core","queued").put("input",body)
            row.put("sent",System.currentTimeMillis()).put("preferenceProject",project)
            if(share==null){
                if(reference!=null){
                    if(!MatsumotoDialogue.citationMatches(reference,project)){note=MatsuText.other_project_file(zh);return}
                    row.put("citation",reference)
                    if(input.isBlank() && files==null && feedback.isNotEmpty())row.put("feedbackOnly",true)
                }
                else MatsumotoDialogue.freezeChoices(messages,row)
                if(input.isBlank())row.put("generatedInput",true)
            }
            val payload=share ?: files?.let{ShareDrafts.append(JSONArray(),it).getJSONObject(0)}
            if(payload!=null && (if(share!=null)share.optString("text").isBlank() else input.isBlank() && selection.isBlank()))
                row.put("attachmentOnly",true)
            if(payload!=null)row.put("shareId",payload.getString("id")).put("shared",JSONObject(payload.toString()).also{it.remove("text")})
            if(!persist(MatsumotoDialogue.editWindow(messages).put(row),share==null,share?.getString("id")))return
            actions="";note="";follow=true
        }
        fun waiting()=(0 until messages.length()).map{messages.getJSONObject(it)}.filter(::pending)
        fun next()=waiting().firstOrNull()
        val hasPending=waiting().any{!MatsumotoDialogue.deferred(it,project)}
        // Independent from the composer and from receipt delivery. No synthetic user turn.
        val greetings=remember(host,project){RoomGreetings(host,project)}
        val arrival=remember(port,room){messages}
        // Reconcile a committed opening if the process died between local persistence and Core confirmation.
        LaunchedEffect(port,room){
            val last=arrival.optJSONObject(arrival.length()-1)
            if(last?.has("opening")==true)
                port.confirmSavedOpening(room,last.optString("follows"),last.getString("uid"))
        }
        val quiet=messages===arrival && !hasPending && input.isEmpty() && !blocked && !picking && picked==null &&
            share==null && !missing && !confirm
        LaunchedEffect(port,room,quiet){
            if(!quiet)return@LaunchedEffect
            val since=greetings.since()
            val plan=MatsumotoDialogue.opening(arrival,project,prefs.getBoolean(metKey,false),since,
                System.currentTimeMillis())?:return@LaunchedEffect
            val topic=plan.topic
            val origin=room
            fun idle()=origin==room && greetings.since()==since && port.current() && view.isShown && port.conversation.visible() &&
                port.conversation.connected() && messages===arrival && input.isEmpty() && !confirm &&
                picked==null && shares.length()==0 && !port.pickingAttachments(room) &&
                (topic!=null || !prefs.getBoolean(metKey,false))
            delay(650)
            if(!idle())return@LaunchedEffect
            try{
                val style=MatsumotoDialogue.style(store.read())
                val instructions=plan.instructions(Locale.getDefault().toLanguageTag(),style)
                port.opening(origin,instructions,topic?.id.orEmpty(),idle=::idle){uid,text->
                    if(!idle())return@opening false
                    val entry=MatsumotoDialogue.welcome(messages,uid,text,project,System.currentTimeMillis(),topic)
                        ?:return@opening false
                    persist(MatsumotoDialogue.editWindow(messages).put(entry))
                }
            }catch(c:CancellationException){throw c}
            catch(_:Exception){ /* A failed opener never takes ownership of the user's draft. */ }
        }
        LaunchedEffect(port,room){
            while(port.current()){
                if(view.isShown && port.conversation.visible())try{
                    val batch=port.scheduledReplies(room)
                    for(i in 0 until batch.length()){
                        val row=MatsumotoDialogue.scheduled(batch.getJSONObject(i)).put("sent",System.currentTimeMillis())
                        val stored=(0 until messages.length()).any{messages.getJSONObject(it).optString("uid")==row.getString("uid")}
                        if(!stored && !persist(MatsumotoDialogue.editWindow(messages).put(row)))break
                        if(!port.ackScheduledReply(room,row.getString("job")))break
                    }
                }catch(c:CancellationException){throw c}
                catch(_:Exception){ /* Keep unread until the local commit and acknowledgement both succeed. */ }
                delay(3500)
            }
        }
        LaunchedEffect(port,room,project){
            port.orderEvents(room).collect { event->
                val owner=MatsumotoDialogue.noticeOwner(messages,event){
                    WorkReferences.owner(room,event){prefs.getString(it,null)}
                }
                if(owner!=project)return@collect
                val job=event.getString("job")
                val status=event.getString("status")
                val retired=WorkReferences.sourceSent(room,owner,event){prefs.getString(it,null)}
                val pending=MatsumotoDialogue.pendingReceipt(room,owner,event)
                val known=pending.replay(prefs.getString(pending.key,null))?:return@collect
                val stored=MatsumotoDialogue.storeNotice(room,messages,event,System.currentTimeMillis(),retired,known){
                    persist(it,pending=pending)
                }
                if(stored)try{
                    if(port.acknowledgeOrder(room,job,status) && prefs.getString(pending.key,null)==pending.identity)
                        prefs.edit().remove(pending.key).apply()
                }
                    catch(c:CancellationException){throw c}
                    catch(_:Exception){ /* The host replays unacknowledged receipts. */ }
            }
        }
        LaunchedEffect(port,room){
            val snapshot=messages
            for(i in 0 until snapshot.length()){
                val m=snapshot.getJSONObject(i)
                if(m.optString("core")!="interrupted" || !m.has("job"))continue
                val id=m.getString("uid")
                val r=try{port.agentTurn(room,id)}catch(c:CancellationException){throw c}catch(_:Exception){null}?:continue
                val state=runCatching{MatsumotoDialogue.validate(m,r)}.getOrNull()
                if(state=="done" || state=="cancelled")update(id){row->
                    if(row.optString("core")=="interrupted"){
                        MatsumotoDialogue.acceptOutput(row,r,System.currentTimeMillis())
                        row.put("core",state)
                        MatsumotoDialogue.attachComparisons(row,r.optJSONArray("comparisons"))
                    }
                }
            }
        }
        var fresh by remember(port,room){mutableStateOf(true)}
        val slow=remember(port,room){mutableStateMapOf<String,Boolean>()}
        for(uid in MatsumotoDialogue.runnable(waiting().filterNot{MatsumotoDialogue.deferred(it,project)}))key(uid){
            LaunchedEffect(port,room,uid){
                try{delay(12000);slow[uid]=true;awaitCancellation()}finally{slow.remove(uid)}
            }
            DisposableEffect(port,room,uid){onDispose{liveJobs.remove(uid);waitingJobs.remove(uid)}}
            LaunchedEffect(port,room,uid){
                var refused=0
                var prepared=false
                var faults=0
                var resumingUntil=0L
                var hasSpoken=false
                while(port.current()){
                    val row=waiting().firstOrNull{it.getString("uid")==uid}?:break
                    if(!view.isShown || !port.conversation.visible()){delay(600);continue}
                    if(!port.conversation.connected()){liveJobs.remove(uid);waitingJobs.remove(uid);missing=true;delay(600);continue}
                    missing=false
                    val goal=row.getString("input")
                    val oldStream=streams[uid]
                    val admitted=row.optString("core")!="active"
                    try{
                        val previous=row.optString("job")
                        if(row.optString("core")!="active" && row.has("preferenceProject") && !MatsumotoDialogue.canContinue(row,project)){
                            update(uid){it.put("core","interrupted")}
                            break
                        }
                        val phase=row.getString("core")
                        val event=row.optJSONObject("event")
                        val bound=if(previous.isBlank() && (row.has("shareId") || row.has("citation")))port.agentTurn(room,uid) else null
                        val reply=if(bound!=null)bound else if(phase=="active")port.agentTurn(room,uid)
                            else {
                                val guidance=if(event!=null)MatsumotoDialogue.noticeGuide(messages,event,row.optLong("sourceSent")) else {
                                    val hint=runCatching{MatsumotoDialogue.turnStyle(store.read(),messages,project,uid,System.currentTimeMillis())}.getOrDefault("")
                                    MatsumotoDialogue.foreground(messages,uid,hint,fresh)
                                }
                                if(!prepared){
                                    val answer=row.optString("choiceSnapshot")
                                    trace(row,"context",count=guidance.length,status=if(row.has("responseType") &&
                                        (answer.isBlank() || !guidance.contains(answer)))"error" else "ok")
                                    prepared=true
                                }
                                // Only static role instructions belong in the system message.
                                val base=if(event==null)MatsumotoDialogue.guidance("",null).trim() else ""
                                val persona=base
                                // Resolve only the explicitly selected version. An admitted retry uses its original turn.
                                val selected=if(previous.isBlank())row.optJSONObject("citation") else null
                                if(!MatsumotoDialogue.citationMatches(selected,project)){
                                    update(uid){it.put("core","interrupted").put("connectionIssue","citation")}
                                    break
                                }
                                val document=selected?.takeUnless{it.has("sectionQuote")}?.let{
                                    RoomDocument(it.getString("owner"),it.getString("origin"),it.getString("job"),
                                        it.getString("thread"),it.getInt("seq"),Attachments.Ref(it.getInt("position"),
                                        it.getString("stored"),it.getString("kind")),it.getBoolean("delegated"),it.optString("previewResult"))
                                }
                                val token=if(document==null)"" else try{ port.citation(room,document) }
                                catch(c:CancellationException){throw c}
                                catch(_:Exception){
                                    if(port.current() && port.attachedHere())update(uid){it.put("core","interrupted").put("connectionIssue","citation")}
                                    break
                                }
                                val context=MatsumotoDialogue.submissionContext(row,guidance.removePrefix(base).trim(),token)
                                port.sendAgent(room,uid,goal,context,if(phase=="retry")previous else "",
                                    event=event,shareId=if(previous.isBlank())row.optString("shareId") else "",persona=persona,delivery=document,
                                    profileSent=if(event==null && previous.isBlank() && selected==null &&
                                        !row.has("scheduled") && !row.has("responseType") && !row.optBoolean("generatedInput") &&
                                        row.optString("preferenceProject")==project && runCatching { store.read().optBoolean("enabled") }.getOrDefault(false))
                                        row.optLong("sent") else 0L)
                            }
                        // The event collector may have replaced this queued result during admission.
                        if(row.has("event") && waiting().none{it.optString("uid")==uid})break
                        if(reply==null && phase!="active"){
                            if(++refused>=40){update(uid){it.put("core","interrupted")};break}
                            delay(450);continue
                        }
                        val receipt=checkNotNull(reply)
                        val state=MatsumotoDialogue.validate(row,receipt)
                        if(phase!="active")trace(row,"routed",job=receipt.getString("job"))
                        // resumeTurn starts asynchronously. The first read can still be the old
                        // failed run. Poll the same identity without submitting the prompt again.
                        if(phase=="retry" && receipt.optString("connectionIssue")!="original_connection")resumingUntil=android.os.SystemClock.elapsedRealtime()+8000L
                        if(state=="interrupted" && android.os.SystemClock.elapsedRealtime()<resumingUntil){
                            if(phase=="retry")check(update(uid){it.put("core","active")})
                            delay(400)
                            continue
                        }
                        if(state=="active")resumingUntil=0L
                        if(!row.has("event"))fresh=false
                        if(state=="active"){
                            val current=receipt.optString("stream")
                            val visible=RoomInteraction.visible(current.takeUnless{it==receipt.optString("comment")}.orEmpty())
                            streams[uid]=MatsumotoDialogue.receiptText(row,visible,receipt)
                            if(!streams[uid].isNullOrBlank() || (receipt.optJSONArray("parts")?.length()?:0)>0)hasSpoken=true
                        }else streams.remove(uid)
                        if(state=="active" && receipt.optBoolean("foregroundActive"))liveJobs[uid]=receipt.getString("job")
                        else liveJobs.remove(uid)
                        if(state=="active" && !hasSpoken && receipt.optBoolean("foregroundActive"))
                            waitingJobs[uid]=receipt.getString("job")
                        else waitingJobs.remove(uid)
                        val appended=(receipt.optJSONArray("parts")?.length()?:0)>(row.optJSONArray("parts")?.length()?:0)
                        if(previous.isBlank() || phase!="active" || state!="active" || appended){
                            check(update(uid){
                                it.put("thread",receipt.getString("thread")).put("job",receipt.getString("job")).put("core",state)
                                val now=System.currentTimeMillis()
                                MatsumotoDialogue.acceptOutput(it,receipt,now)
                                if(appended)it.put("answered",now)
                                it.remove("connectionIssue")
                                if(state=="interrupted")receipt.optString("connectionIssue").takeIf{cause->
                                    cause in setOf("auth","network","timeout","model_unavailable","original_connection","core_timeout")
                                }?.let{cause->it.put("connectionIssue",cause)}
                                if(state!="active")it.put("answered",System.currentTimeMillis())
                                if(state=="done")MatsumotoDialogue.attachComparisons(it,receipt.optJSONArray("comparisons"))
                            })
                        }
                        if(state!="active")break
                        faults=0
                    }catch(c:CancellationException){throw c}
                    catch(e:Exception){
                        if(!port.current())break
                        liveJobs.remove(uid)
                        waitingJobs.remove(uid)
                        if(++faults>=3){update(uid){it.put("core","interrupted")};break}
                    }
                    delay(MatsumotoDialogue.refreshDelay(faults>0,admitted,oldStream!=streams[uid]))
                }
            }
        }
        val scope=rememberCoroutineScope()
        var returning by remember(room){mutableStateOf(false)}
        fun returnFiles(uid:String,id:String){
            if(returning)return
            returning=true
            val origin=room
            scope.launch {
                try {
                    val receipt=port.agentTurn(origin,uid)
                    if(!port.attachedHere() || origin!=room || picked?.optString("id").orEmpty()!=id)return@launch
                    val copy=MatsumotoDialogue.editWindow(messages,uid)
                    val index=(0 until copy.length()).singleOrNull{copy.getJSONObject(it).optString("uid")==uid}?:return@launch
                    val failed=copy.getJSONObject(index)
                    if(failed.optString("core")!="interrupted" || failed.has("job") || failed.optString("shareId")!=id)return@launch
                    if(receipt!=null){
                        MatsumotoDialogue.validate(failed,receipt)
                        failed.put("core","active").put("job",receipt.getString("job")).put("thread",receipt.getString("thread"))
                        persist(copy)
                    }else{
                        // A later draft belongs to the user. Never overwrite it, or pair its text with the old files.
                        if(input.isNotBlank() || reference!=null || share!=null){note=MatsuText.keep_draft(zh);return@launch}
                        val text=if(failed.optBoolean("generatedInput"))"" else failed.optString("input")
                        MatsumotoDialogue.detachDraft(copy,index)
                        val restore=failed.optJSONObject("citation")?.takeUnless{failed.optString("connectionIssue")=="citation"}
                        if(prefs.edit().putString(key,copy.toString()).putString(draftKey,text)
                                .putString(citeKey,restore?.toString()).commit()){
                            messages=copy;input=text;reference=restore
                        }else note=MatsuText.local_error(zh)
                    }
                }catch(c:CancellationException){throw c}
                catch(_:Exception){note=MatsuText.share_check(zh)}
                finally{returning=false}
            }
        }
        var checking by remember{mutableStateOf(false)}
        fun details(){
            focus.clearFocus()
            host.pages.open(MatsuText.privacy(zh)){page->
                MatsuData(host,zh,if(messages.length()>0 && !hasPending && !blocked && shares.length()==0 && !picking && picked==null){ { page.dismiss();confirm=true } }else null)
            }
        }
        var comparison by androidx.compose.runtime.saveable.rememberSaveable(room){mutableStateOf("")}
        var estimates by remember(port,room,project){mutableStateOf<Map<String,Pair<RoomTiming,WorkEstimate.Range>>>(emptyMap())}
        LaunchedEffect(port,room,project){
            port.orderTimes(room).collect { rows->
                estimates=rows.filter{it.status=="Running"}.groupBy{it.sourceUid}
                    .mapNotNull { (uid,jobs)->
                        val job=jobs.singleOrNull()?:return@mapNotNull null
                        val range=WorkEstimate.estimate(job,rows)?:return@mapNotNull null
                        uid to (job to range)
                    }.toMap()
            }
        }
        val timeline=remember(messages,project){MatsumotoDialogue.timeline(messages,project)}
        if(comparison.isNotEmpty()){
            val entry=timeline.singleOrNull{it.comparison!=null && it.id==comparison}
            val pair=entry?.comparison
            if(entry!=null && pair!=null){
                val owner=entry.message.getString("uid")
                val pairId=pair.getString("id")
                val revision=pair.getString("revision")
                val origin=room
                fun close(){comparison=""}
                var loaded by remember(entry.id){mutableStateOf(false)}
                var source by remember(entry.id){mutableStateOf<JSONObject?>(null)}
                LaunchedEffect(entry.id){
                    try{
                        val saved=port.readComparisons(origin,owner)
                        source=(0 until saved.length()).asSequence().map(saved::getJSONObject)
                            .filter{it.optString("sourceUid")==owner}.mapNotNull{it.optJSONObject("source")}
                            .singleOrNull{it.optString("id")==pairId && it.optString("revision")==revision}
                    }catch(c:CancellationException){throw c}
                    catch(_:Exception){source=null}
                    loaded=true
                }
                val bound=source
                when{
                    !loaded->LinearProgressIndicator(Modifier.fillMaxWidth())
                    bound==null->LaunchedEffect(entry.id){note=MatsuText.invalid_activity(zh);close()}
                    pair.has("answeredBy")->port.ComparisonDetail(origin,pairId,revision,null,::close,
                        MatsuText.previous_answer(zh,pair.getString("answer")))
                    else->port.ComparisonDetail(origin,pairId,revision,{receipt->
                        if(room==origin && port.current() && comparison==entry.id){
                            val list=MatsumotoDialogue.editWindow(messages,owner)
                            if(!MatsumotoDialogue.acceptComparison(list,project,owner,entry.id,bound,
                                    receipt,zh,System.currentTimeMillis()))note=MatsuText.invalid_activity(zh)
                            else if(persist(list))follow=true
                            close()
                        }
                    },::close)
                }
                return
            }else LaunchedEffect(comparison){comparison=""}
        }
        RoomFrame {
            val firstConnection=messages.length()==0 && missing && share==null && outgoing==null && input.isBlank() && !picking
            if(confirm) AlertDialog(onDismissRequest={if(!checking)confirm=false},containerColor=Color.White,
                title={Text(MatsuText.clear_question(zh))},
                text={Text(MatsuText.clear_summary(zh))},

                confirmButton={TextButton(enabled=!checking,onClick={
                    checking=true
                    scope.launch {
                        try {
                            if(next()!=null || !port.canClearRoom(room) || next()!=null || blocked || shares.length()>0 || picked!=null || port.pickingAttachments(room)){
                                note=MatsuText.active_work(zh)
                            }else{
                                val fresh=UUID.randomUUID().toString()
                                val cleared=prefs.getStringSet(cleanupKey,emptySet()).orEmpty()+room
                                val remove=prefs.edit().putStringSet(cleanupKey,cleared)
                                prefs.all.keys.filter{it.startsWith("refs.$room.")}.forEach{remove.remove(it)}
                                if(remove.remove(retiredKey).remove("earlier.$room").putBoolean(metKey,true).putString(roomKey,fresh).putString(key,"[]").remove(anchor).remove("$anchor.uid").remove(citeKey).commit()){
                                    messages=JSONArray();room=fresh;actions="";note=""
                                }else note=MatsuText.clear_error(zh)
                            }
                        }catch(c:CancellationException){throw c}
                        catch(_:Exception){note=MatsuText.busy_error(zh)}
                        finally{confirm=false;checking=false}
                    }
                }){Text(MatsuText.clear(zh),color=MatsuTone.error)}},
                dismissButton={TextButton(enabled=!checking,onClick={confirm=false}){Text(MatsuText.cancel(zh),color=ink)}})
            val latestSend=timeline.lastOrNull{it.input}?.message?.optString("uid")
            val currentQuestion=MatsumotoDialogue.latestInput(messages,project)?.optString("uid")
            RoomHistory(port,room,prefs,anchor,shownIds,archive,timeline,hasEarlier,
                historyFailed,retryHistory,{retryHistory++},zh,icon,follow,{follow=it},empty={
                if(messages.length()==0){
                    Column(Modifier.fillMaxWidth().padding(top=48.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        SkillIcon(icon,"M",Modifier.size(64.dp))
                        if(firstConnection){
                            Text(MatsuText.introduction(zh),Modifier.padding(top=16.dp,bottom=20.dp).widthIn(max=230.dp),
                                textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=ink,fontSize=18.sp,
                                fontWeight=FontWeight.Medium,lineHeight=25.sp)
                            Button(onClick={connect()},modifier=Modifier.heightIn(min=48.dp),
                                colors=ButtonDefaults.buttonColors(containerColor=ink,contentColor=MatsuTone.paper)){
                                Text(MatsuText.connect_model(zh),fontSize=15.sp)
                            }
                        }
                        TextButton(onClick=::details){Text(MatsuText.privacy(zh),color=MatsuTone.muted,fontSize=14.sp)}
                    }
                }
                }){index->
                    val entry=timeline[index]
                    val adjacent=with(MatsumotoDialogue){entry.answeredImmediatelyBy(timeline.getOrNull(index+1))}
                    val m=entry.message
                    val pair=entry.comparison
                    if(pair!=null){
                        val chosen=pair.has("answeredBy")
                        val title=MatsuText.compare_alternatives(zh)
                        val shape=RoundedCornerShape(16.dp)
                        Row(Modifier.padding(start=46.dp,end=12.dp).fillMaxWidth().clip(shape)
                            .border(1.dp,MatsuTone.line,shape).clickable{
                                focus.clearFocus()
                                comparison=entry.id
                            }.padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                Text(pair.getString("prompt"),color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(if(adjacent)MatsuText.answered(zh) else if(chosen)MatsuText.previous_answer(zh,pair.getString("answer")) else title,
                                    color=MatsuTone.muted,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                            Glyph("layers",MatsuTone.muted,Modifier.size(20.dp))
                        }
                    }else if(entry.input){
                    val id=m.getString("uid")
                    val job=m.optString("job")
                    val silent=liveJobs[id]==job && m.optString("core")=="active" && streams[id].isNullOrBlank() &&
                        (id!=latestSend || waitingJobs[id]!=job || (m.optJSONArray("parts")?.length()?:0)>0)
                    port.SentTurn(room,id,job,silent,MatsuText.stop_reply(zh)){
                    m.optJSONObject("citation")?.let{
                        val result=it.optString("previewResult")
                        if(result.isNotEmpty())UserLine(result)
                        Text(it.getString("kind").substringAfter(" · "),Modifier.align(Alignment.End).padding(end=12.dp),
                            color=MatsuTone.muted,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    val shared=m.optJSONObject("shared")
                    if(shared!=null && (shared.optJSONArray("files")?.length()?:0)>0){
                        Column(Modifier.align(Alignment.End).padding(start=36.dp).widthIn(max=310.dp)
                            .background(MatsuTone.soft,userShape).padding(horizontal=10.dp,vertical=4.dp),
                            horizontalAlignment=Alignment.End){
                            val count=shared.getJSONArray("files").length()
                            if(count>1)Text(MatsuText.file_count(zh,count.toString()),Modifier.padding(top=6.dp,end=4.dp),
                                fontSize=13.sp,color=MatsuTone.muted)
                            if(m.optString("job").isNotBlank())
                                port.SentAttachments(room,m.getString("uid"),zh){ ShareStrip(shared,zh) }
                            else ShareStrip(shared,zh)
                            if(!m.optBoolean("attachmentOnly"))UserText(m.getString("input"))
                        }
                    }else if(!m.optBoolean("feedbackOnly"))UserLine(m.getString("input"))
                    }
                    estimates[m.optString("uid")]?.let{(job,range)->
                        if(m.optString("preferenceProject")==project)WaitHint(job,range,zh)
                    }
                    }else{
                    val uid=m.optString("uid")
                    val live=pending(m)
                    val answer=m.optString("reply").ifBlank{m.optJSONObject("work")?.optString("reply").orEmpty()}
                    val shown=if(live)streams[uid].orEmpty() else answer
                    val card=entry.card
                    val interactive=card!=null
                    var seen by remember(entry.id){mutableStateOf(false)}
                    var placed by remember(entry.id){mutableStateOf<LayoutCoordinates?>(null)}
                    val track=!seen && (shown.isNotBlank() || card!=null) && m.optLong("sent")>=openedAt
                    val observed=if(!track)Modifier else Modifier.onGloballyPositioned{position->
                        placed=position.takeUnless{it.boundsInWindow().isEmpty}
                    }
                    if(track && placed!=null)LaunchedEffect(entry.id,placed){
                        fun visible()=view.isShown && view.hasWindowFocus() && port.conversation.visible() &&
                            placed?.let{it.isAttached && !it.boundsInWindow().isEmpty}==true
                        while(isActive && !seen){
                            if(!visible()){delay(240);continue}
                            if(android.os.Build.VERSION.SDK_INT>=29 && view.isHardwareAccelerated){
                                val committed=CompletableDeferred<Unit>()
                                val observer=view.viewTreeObserver
                                val callback=Runnable{committed.complete(Unit)}
                                observer.registerFrameCommitCallback(callback)
                                view.postInvalidateOnAnimation()
                                try{committed.await()}finally{
                                    if(observer.isAlive)observer.unregisterFrameCommitCallback(callback)
                                }
                            }else{
                                withFrameNanos { }
                                withFrameNanos { }
                            }
                            if(visible()){
                                trace(m,if(card==null)"visible" else "question",entry.id)
                                seen=true
                            }
                        }
                    }
                    fun copyOriginal(){
                        actions=""
                        copyRoomText(host,card?.getJSONArray("fields")?.let{fields->(0 until fields.length()).joinToString("\n"){fields.getString(it)}}?:answer,zh).also{ok->if(ok && android.os.Build.VERSION.SDK_INT<33)
                            android.widget.Toast.makeText(host,MatsuText.copied(zh),android.widget.Toast.LENGTH_SHORT).show()}
                    }
                    if(m.optBoolean("interactionError"))Text(MatsuText.invalid_activity(zh),color=MatsuTone.muted,fontSize=14.sp)
                    val context=if(m.has("event") && m.optString("core")=="interrupted")
                        MatsumotoDialogue.original(messages,m.getJSONObject("event"),project)
                        else if(m.has("event") || m.has("scheduled") || m.has("opening") ||
                        timeline.getOrNull(index-1)?.id==uid)"" else if(m.optBoolean("attachmentOnly"))
                        m.optJSONObject("shared")?.optJSONArray("files")?.optJSONObject(0)?.optString("name").orEmpty()
                        else m.optString("input")
                    if(card!=null){
                      Row(observed.fillMaxWidth(),verticalAlignment=Alignment.Top){
                        IconButton(onClick=::details,modifier=Modifier.size(42.dp).semantics{contentDescription=MatsuText.privacy(zh)}){
                            SkillIcon(icon,"M",Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.weight(1f).padding(end=12.dp)){
                            val state=if(card.optString("type")=="multiple" && uid!=currentQuestion && !card.has("answeredBy"))
                                null else card.optJSONObject("events")
                            fun respond(field:String,value:Int,close:()->Unit){
                                if(field=="submit"){
                                    if(port.current() && port.conversation.connected()){
                                        val list=MatsumotoDialogue.editWindow(messages,uid)
                                        if(MatsumotoDialogue.answer(list,project,entry.id,value,zh,System.currentTimeMillis()) && persist(list)){
                                            follow=true
                                            close()
                                            actions=""
                                        }
                                    }else if(port.current()){close();missing=true;connect()}
                                }else if(card.getString("type")!="multiple" || uid==MatsumotoDialogue.latestInput(messages,project)?.optString("uid"))
                                    update(uid){row->
                                        row.optJSONObject("interaction")?.takeIf{it.getString("id")==entry.id}
                                            ?.getJSONObject("events")?.put(field,value)
                                    }
                            }
                            if(RoomInteraction.secondary(card)){
                                val labels=card.getJSONArray("fields")
                                val type=card.getString("type")
                                val items=RoomInteraction.items(card)
                                val heading=if(type=="checklist")MatsuText.checklist(zh) else labels.getString(0)
                                val caption=when{
                                    type=="detail"->MatsuText.read_more(zh)
                                    type=="checklist"->items.indices.count{state?.optInt(itemKey(items[it],it))==1}.toString()+" / "+items.size
                                    adjacent->MatsuText.answered(zh)
                                    card.has("answeredBy")->MatsuText.previous_answer(zh,
                                        (0 until messages.length()).asSequence().map(messages::getJSONObject)
                                            .firstOrNull{it.optString("uid")==card.optString("answeredBy")}?.optString("input").orEmpty())
                                    uid!=currentQuestion->MatsuText.past_question(zh)
                                    else->MatsuText.option_count(zh,labels.length()-1)
                                }
                                val shape=RoundedCornerShape(16.dp)
                                Row(Modifier.fillMaxWidth().clip(shape).border(1.dp,MatsuTone.line,shape)
                                    .combinedClickable(onLongClick={actions=entry.id},onClick={
                                        host.pages.open(if(type=="detail")heading else "Matsumoto"){page->
                                            val owner=(0 until messages.length()).asSequence().map(messages::getJSONObject)
                                                .firstOrNull{it.optJSONObject("interaction")?.optString("id")==entry.id}
                                            val saved=owner?.optJSONObject("interaction")
                                            if(saved==null)Text(MatsuText.past_question(zh),color=MatsuTone.muted)
                                            else if(type=="detail"){
                                                val text=labels.getString(1)
                                                val outline=remember(entry.id){ReadingOutline.parse(text)}
                                                if(outline==null)port.AssistantReply(text)
                                                else {
                                                    val style=remember(entry.id){
                                                        runCatching{MatsuModel.communication(store.read(),System.currentTimeMillis())}.getOrNull().orEmpty()
                                                    }
                                                    val available=share==null && reference==null && !owner.has("supersededBy") &&
                                                        project.isNotBlank() && owner.optString("preferenceProject")==project
                                                    ReportSections(port,outline,style,saved.getJSONObject("events"),available,zh,
                                                        {i,open->respond("open.$i",if(open)1 else 0){}},
                                                        {i->
                                                            val quote=MatsumotoDialogue.quote(owner,project,i,zh)
                                                            if(reference==null && share==null && quote!=null && saveReference(quote))page.dismiss()
                                                        })
                                                }
                                            }
                                            else {
                                                val current=uid==MatsumotoDialogue.latestInput(messages,project)?.optString("uid")
                                                val values=if(type=="multiple" && !current && !saved.has("answeredBy"))null else saved.optJSONObject("events")
                                                MatsumotoArtifact(items,values,zh,current,{copyOriginal()}){field,value->
                                                    respond(field,value){page.dismiss()}
                                                }
                                            }
                                        }
                                    }).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                        Text(heading,color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                        Text(caption,color=MatsuTone.muted,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    }
                                    Glyph("layers",MatsuTone.muted,Modifier.size(20.dp))
                                }
                            }else MatsumotoArtifact(RoomInteraction.items(card),state,zh,uid==currentQuestion,{actions=entry.id},adjacent){field,value->
                                respond(field,value){}
                            }
                            DropdownMenu(expanded=actions==entry.id,onDismissRequest={actions=""}){
                                DropdownMenuItem(text={Text(MatsuText.copy(zh))},onClick={copyOriginal()})
                            }
                        }
                      }
                    }
                    val typing=live && uid==latestSend && !interactive && m.optString("core")=="active" &&
                        waitingJobs[uid]==m.optString("job") && (m.optJSONArray("parts")?.length()?:0)==0
                    if(typing || shown.isNotBlank() && !interactive){
                        Row(observed.fillMaxWidth().padding(end=12.dp),verticalAlignment=Alignment.Top){
                            IconButton(onClick=::details,modifier=Modifier.size(42.dp).semantics{contentDescription=MatsuText.privacy(zh)}){
                                SkillIcon(icon,"M",Modifier.size(34.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            val shape=replyShape
                            val canStop=live && m.has("job")
                            fun stop(){
                                actions=""
                                if(!port.stopAgent(room,uid,m.getString("job")))note=MatsuText.busy_error(zh)
                            }
                            Box(Modifier.weight(1f,fill=false)){
                                val bubble=Modifier.border(1.dp,MatsuTone.line,shape)
                                val controls=if(canStop)bubble.combinedClickable(
                                    onLongClick={actions=entry.id},onClick={actions=entry.id}
                                ) else bubble
                                RoomReplyActions(answer.takeIf{!live && m.optString("core")=="done"},zh,controls){
                                    Box(Modifier.padding(messageInset)){
                                        if(live)port.PacedReply(shown,entry.id,true){TypingDots()}
                                        else SelectionContainer { port.AssistantReply(shown) }
                                    }
                                }
                                DropdownMenu(expanded=actions==entry.id,onDismissRequest={actions=""}){
                                    if(canStop)DropdownMenuItem(text={Text(MatsuText.stop_reply(zh))},onClick={stop()})
                                }
                            }
                            if(canStop && slow[uid]==true && shown.isEmpty()){
                                TextButton(onClick={stop()}){Text(MatsuText.stop_reply(zh))}
                            }
                        }
                    }
                    if(!interactive || answer.isBlank()){
                        if(m.optString("core")=="cancelled")ReplyStatus(context,MatsuText.stopped(zh))
                        if(m.optString("core")=="interrupted" && MatsumotoDialogue.canContinue(m,project)){
                            val attachment=m.has("shareId") && !m.has("job")
                            val editable=!blocked && share==null && !returning &&
                                (!attachment || picked?.optString("id")==m.optString("shareId"))
                            ReplyRecovery(m,context,room,port,zh,editable,
                                onEdit={returnFiles(uid,m.optString("shareId"))},
                                onConnect={connect(uid)},
                                onReceipt={receipt,state->
                                    update(uid){row->
                                        if(row.optString("core")=="interrupted" && row.opt("job")==m.opt("job") &&
                                            row.opt("thread")==m.opt("thread") && !row.has("event") &&
                                            MatsumotoDialogue.canContinue(row,project)){
                                            if(state=="retry"){if(MatsuRecovery.canResume(row,receipt))row.put("core","retry")}
                                            else {
                                                row.put("thread",receipt.getString("thread")).put("job",receipt.getString("job")).put("core",state)
                                                MatsumotoDialogue.acceptOutput(row,receipt,System.currentTimeMillis())
                                                MatsumotoDialogue.attachComparisons(row,receipt.optJSONArray("comparisons"))
                                            }
                                        }
                                    }
                                })
                        }
                    }
                    }
                    entry.delivery?.let { delivery ->
                        key(delivery) { port.DeliveredDocuments(room,delivery.origin,zh){item->
                            if(share!=null || item.uid!=delivery.origin)false
                            else if((0 until messages.length()).none{ i->
                                val source=messages.getJSONObject(i)
                                source.optString("uid")==item.uid && source.optString("preferenceProject")==project
                            }){note=MatsuText.other_project_file(zh);false}
                            else cite(item)
                        } }
                    }
                }
            if(missing && !firstConnection)Row(Modifier.fillMaxWidth().padding(start=10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Text(MatsuText.connect_hint(zh),Modifier.weight(1f),color=MatsuTone.muted,fontSize=14.sp,lineHeight=20.sp)
                Button(onClick={connect()},colors=ButtonDefaults.buttonColors(containerColor=ink,contentColor=MatsuTone.paper)){
                    Text(MatsuText.connect(zh))
                }
            }
            if(note.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically){
                Text(note,Modifier.weight(1f),color=MatsuTone.muted,fontSize=14.sp,lineHeight=20.sp)
                MatsuAction("close",MatsuText.dismiss(zh)){note=""}
            }
            if(share!=null)ShareStrip(share,zh){
                if(!discarding){
                    discarding=true
                    scope.launch {
                        try {
                            val id=share.getString("id")
                            if(port.discardShare(room,id))saveShares(ShareDrafts.remove(shares,id))
                            else note=MatsuText.remove_error(zh)
                        }catch(c:CancellationException){throw c}
                        catch(_:Exception){note=MatsuText.remove_error(zh)}
                        finally{discarding=false}
                    }
                }
            }
            if(loadFailed && share==null)Row(verticalAlignment=Alignment.CenterVertically){
                Text(MatsuText.share_open_error(zh),Modifier.weight(1f),color=MatsuTone.muted)
                TextButton(onClick={loading=true;loadFailed=false;reload++}){Text(MatsuText.retry(zh),color=ink)}
            }
            if(!blocked && share==null && !transferring)port.AttachmentStrip(room,outgoing,zh,enabled=!picking)
            if(share==null)reference?.let { item->
                Row(Modifier.fillMaxWidth().padding(start=16.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph("layers",MatsuTone.muted,Modifier.size(16.dp))
                    Column(Modifier.weight(1f).padding(start=8.dp,top=6.dp,bottom=6.dp)){
                        if(feedback.isNotEmpty())Text(feedback,color=ink,fontSize=15.sp,lineHeight=20.sp)
                        Text(item.getString("kind").substringAfter(" · "),
                            color=if(feedback.isEmpty())ink else MatsuTone.muted,
                            fontSize=if(feedback.isEmpty())15.sp else 13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    MatsuAction("close",MatsuText.remove_reference(zh)){cite(null)}
                }
            }
            if(selection.isNotEmpty() && draftQuestion!=null){
                Row(Modifier.fillMaxWidth().padding(start=16.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph("check",ink,Modifier.size(16.dp))
                    Text(selection,Modifier.weight(1f).padding(start=8.dp),color=ink,fontSize=15.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    MatsuAction("close",MatsuText.clear_selection(zh)){
                        update(draftQuestion.getString("uid")){r->
                            val card=r.optJSONObject("interaction")
                            (card?.let(RoomInteraction::items)?:parseItems(r.optString("reply"))).forEachIndexed{i,item->
                                if(item.kind=="poll")(card?:r).optJSONObject("events")?.put(itemKey(item,i),0)
                            }
                        }
                    }
                }
            }
            key(share?.getString("id")){
                val draft=share?.getString("text")?:input
                val update:(String)->Unit={
                    if(it.length<=1600){
                        if(share==null)edit(it) else {
                            val list=JSONArray(shares.toString())
                            list.getJSONObject(0).put("text",it)
                            saveShares(list)
                        }
                    }else note=MatsuText.message_limit(zh)
                }
                MatsumotoComposer(draft,zh,update,{send()},feedback=feedback.isNotEmpty(),hasFiles=outgoing!=null || selection.isNotEmpty() || (share?.getJSONArray("files")?.length()?:0)>0,enabled=!blocked && !discarding && !missing && !picking,
                    voice={
                        VoiceDraftButton(host,port to room,draft,1600,MatsuTone.ink,
                            !blocked && !discarding && !picking && !transferring,
                            { port.current() && shares.optJSONObject(0)?.optString("id")==share?.optString("id") },update)
                    },
                    attach=if(share==null){{port.AttachmentButton(room,zh,enabled=!blocked && !picking && !transferring)}}else null)
            }
        }
    }
}

// Keep the timeline and composer in separate Compose restart scopes. Inlining both
// into Content produced invalid high-register DEX in the on-device compiler.
@Composable private fun RoomFrame(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MatsuTone.paper).imePadding(),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
}

private val replyShape=RoundedCornerShape(5.dp,19.dp,19.dp,19.dp)
private val userShape=RoundedCornerShape(19.dp,19.dp,5.dp,19.dp)
private val messageInset=PaddingValues(horizontal=14.dp,vertical=9.dp)

// One optional, non-modal hint per original message. No timer loop or model call.
@Composable private fun ColumnScope.WaitHint(job:RoomTiming,range:WorkEstimate.Range,zh:Boolean) {
    val deadline=job.queued+((range.high+59999)/60000)*60000
    var late by remember(job.job,deadline){mutableStateOf(System.currentTimeMillis()>=deadline)}
    LaunchedEffect(job.job,deadline){
        delay((deadline-System.currentTimeMillis()).coerceAtLeast(0L))
        late=true
    }
    Text(if(late)MatsuText.longer_wait(zh) else if(range.includesServiceWait)MatsuText.service_wait(zh,range.minutes()) else MatsuText.usual_wait(zh,range.minutes()),
        Modifier.align(Alignment.End).padding(horizontal=4.dp),color=MatsuTone.muted,fontSize=13.sp,lineHeight=18.sp)
}

@Composable private fun ColumnScope.UserLine(text:String){
    Box(Modifier.align(Alignment.End).padding(start=36.dp).widthIn(max=310.dp)
        .background(MatsuTone.soft,userShape).padding(horizontal=10.dp,vertical=4.dp)){
        UserText(text)
    }
}

@Composable private fun UserText(text:String){
    SelectionContainer { Text(text,Modifier.padding(horizontal=4.dp,vertical=5.dp),
        color=MatsuTone.ink,fontSize=16.sp,lineHeight=23.sp) }
}

private const val prefetchTurns=3
private const val historyBatch=12

@Composable private fun ColumnScope.RoomHistory(
    port:RoomPort,room:String,prefs:android.content.SharedPreferences,anchor:String,
    shown:Set<String>,archive:androidx.compose.runtime.snapshots.SnapshotStateList<JSONObject>,
    live:List<MatsumotoDialogue.Entry>,available:Boolean?,failed:Boolean,attempt:Int,
    retry:()->Unit,zh:Boolean,icon:String?,follow:Boolean,onFollow:(Boolean)->Unit,
    empty:@Composable ColumnScope.()->Unit,entry:@Composable ColumnScope.(Int)->Unit
)=key(room){
    val saved="$anchor.uid"
    var restoring by remember{mutableStateOf(prefs.getString(saved,null))}
    val list=remember{LazyListState(if(restoring==null)live.size else 0)}
    val dragging by list.interactionSource.collectIsDraggedAsState()
    var exhausted by remember{mutableStateOf(false)}
    var readFailed by remember(attempt){mutableStateOf(false)}
    var slow by remember{mutableStateOf(false)}
    val cursor=archive.firstOrNull()?.getString("uid").orEmpty()
    val near by remember{derivedStateOf{list.firstVisibleItemIndex<=prefetchTurns}}
    val error=failed || readFailed
    val loading=available==true && !exhausted && !error
    val status=error || slow
    val jump=rememberUpdatedState(restoring)

    LaunchedEffect(dragging){
        if(dragging){restoring=null;onFollow(false)}
    }
    LaunchedEffect(restoring,available,cursor,live,exhausted,status,follow){
        if(follow){restoring=null;return@LaunchedEffect}
        val id=restoring?:return@LaunchedEffect
        val old=archive.indexOfFirst{it.getString("uid")==id}
        val recent=live.indexOfFirst{it.id==id}
        val index=if(old>=0)old else if(recent>=0)archive.size+recent else -1
        if(index>=0){
            list.scrollToItem(index+if(status)1 else 0,prefs.getInt(anchor,0).coerceAtLeast(0))
            restoring=null
        }else if(exhausted || available==false)restoring=null
    }
    LaunchedEffect(follow,dragging){
        if(follow){
            prefs.edit().remove(anchor).remove(saved).apply()
            snapshotFlow{list.layoutInfo}.collect{info->
                if(!dragging && !list.isScrollInProgress && list.canScrollForward && info.totalItemsCount>0)
                    list.requestScrollToItem(info.totalItemsCount-1,Int.MAX_VALUE/2)
            }
        }else if(!dragging){
            snapshotFlow{
                if(list.isScrollInProgress || jump.value!=null)null
                else list.layoutInfo.visibleItemsInfo.firstOrNull{it.key!="edge" && it.key!="empty"}?.let{
                    Triple(it.key.toString(),-it.offset,list.canScrollForward)
                }
            }.collect{pos->
                if(pos!=null){
                    if(!pos.third)onFollow(true)
                    else prefs.edit().putString(saved,pos.first).putInt(anchor,pos.second).apply()
                }
            }
        }
    }
    LaunchedEffect(error){
        if(error){
            snapshotFlow{near}.first{!it}
            snapshotFlow{near}.first{it}
            retry()
        }
    }
    LaunchedEffect(port,shown,cursor,loading,attempt){
        if(!loading)return@LaunchedEffect
        snapshotFlow{near || jump.value!=null}.first{it}
        val indicator=launch{delay(250);slow=true}
        try{
            val rows=port.earlierMessages(room,cursor,shown)
            ensureActive()
            val page=rows.take(historyBatch).asReversed()
            val fresh=page.distinctBy{it.getString("uid")}.filter{row->
                val uid=row.getString("uid")
                uid !in shown && archive.none{it.getString("uid")==uid}
            }
            check(fresh.isNotEmpty() || rows.isEmpty())
            archive.addAll(0,fresh)
            exhausted=rows.size<=historyBatch
        }catch(cancel:CancellationException){throw cancel}
        catch(_:Exception){readFailed=true}
        finally{indicator.cancel();slow=false}
    }

    LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(12.dp)){
        if(status)item(key="edge"){
            Box(Modifier.fillMaxWidth().heightIn(min=48.dp),contentAlignment=Alignment.Center){
                if(error)TextButton(onClick=retry){Text(MatsuText.retry_history(zh),color=MatsuTone.muted)}
                else CircularProgressIndicator(Modifier.size(18.dp),color=MatsuTone.muted,strokeWidth=2.dp)
            }
        }
        items(archive.size,key={archive[it].getString("uid")}){i->
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
                ArchivedTurn(port,room,archive[i],zh,icon)
            }
        }
        if(live.isEmpty() && archive.isEmpty())item(key="empty"){Column(Modifier.fillMaxWidth(),content=empty)}
        items(live.size,key={live[it].id}){index->
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){entry(index)}
        }
    }
}

// Historical content is read-only and never starts a task.
@Composable private fun ColumnScope.ArchivedTurn(port:RoomPort,room:String,row:JSONObject,zh:Boolean,icon:String?){
    val uid=row.getString("uid")
    val archived=remember(row){MatsumotoDialogue.archived(room,row)}
    val date=remember(row){runCatching{
        val instant=java.time.OffsetDateTime.parse(row.getString("at")).toInstant()
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT)
            .format(java.util.Date.from(instant))
    }.getOrNull()}
    val unbound=row.optBoolean("unbound")
    if(unbound)Text(listOfNotNull(MatsuText.unbound_reply(zh),date).joinToString(" · "),
        Modifier.padding(start=46.dp),fontSize=12.sp,color=MatsuTone.muted)
    else if(date!=null)Text(date,Modifier.align(Alignment.CenterHorizontally),fontSize=12.sp,color=MatsuTone.muted)
    row.optString("citation").takeIf{it.isNotBlank()}?.let{
        Text(it,Modifier.align(Alignment.End),fontSize=13.sp,color=MatsuTone.muted)
    }
    Column(Modifier.fillMaxWidth()){
        val count=row.optInt("fileCount")
        if(count>1)Text(MatsuText.file_count(zh,count.toString()),Modifier.align(Alignment.End),color=MatsuTone.muted,fontSize=13.sp)
        if(!unbound)port.SentAttachments(room,uid,zh)
        archived.optString("input").takeIf{it.isNotBlank()}?.let{UserLine(it)}
    }
    val saved=remember(row){
        val copy=archived
        if(unbound)return@remember row.getString("reply")
        if(!row.optBoolean("display"))RoomInteraction.finish(copy)
        val fields=copy.optJSONObject("interaction")?.optJSONArray("fields")
        val items=if(fields==null)emptyList() else (0 until fields.length()).map(fields::getString)
        (listOf(copy.optString("reply"))+items).filter{it.isNotBlank()}.joinToString("\n\n")
    }
    if(saved.isNotBlank())Row(Modifier.fillMaxWidth().padding(end=12.dp)){
        Box(Modifier.size(42.dp),contentAlignment=Alignment.Center){
            SkillIcon(icon,"M",Modifier.size(34.dp))
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.border(1.dp,MatsuTone.line,replyShape).padding(messageInset)){
            port.AssistantReply(saved)
        }
    }
    if(!unbound)port.DeliveredDocuments(room,uid,zh)
}

@Composable private fun TypingDots(){
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit){while(true){delay(350);step=(step+1)%3}}
    Row(Modifier.height(23.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        repeat(3){Box(Modifier.size(5.dp).background(if(it==step)MatsuTone.ink else MatsuTone.line,CircleShape))}
    }
}

@Composable
private fun ReportSections(port:RoomPort,outline:ReadingOutline,style:String,events:JSONObject,
                           available:Boolean,zh:Boolean,toggle:(Int,Boolean)->Unit,quote:(Int)->Unit){
    Column(Modifier.fillMaxWidth()){
        if(outline.lead.isNotBlank()){
            port.AssistantReply(outline.lead)
            Spacer(Modifier.height(20.dp))
        }
        outline.sections.forEachIndexed{i,part->
            val open=outline.expanded(i,style,events)
            HorizontalDivider(color=MatsuTone.line)
            Row(Modifier.fillMaxWidth().heightIn(min=56.dp).toggleable(open){toggle(i,it)}
                .padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                Text(part.title,Modifier.weight(1f).padding(end=12.dp),color=MatsuTone.ink,
                    fontSize=17.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold)
                Glyph("arrow",MatsuTone.muted,Modifier.size(18.dp).rotate(if(open)0f else -90f))
            }
            if(open){
                port.AssistantReply(part.body)
                if(available)TextButton(onClick={quote(i)},modifier=Modifier.align(Alignment.End).heightIn(min=48.dp)){
                    Text(MatsuText.quote_section(zh),color=MatsuTone.ink)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
