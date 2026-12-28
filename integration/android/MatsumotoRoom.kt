package app.vivy.android

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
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

/** Private distribution only. The host owns turns, the room owns its local presentation. */
internal object MatsumotoRoom:SideRoom {
    private const val id="matsumoto"
    @OptIn(ExperimentalFoundationApi::class)
    @Composable override fun Content(host:Main,port:RoomPort,zh:Boolean) {
        fun t(en:String,cn:String)=if(zh)cn else en
        val ink=MatsuTone.ink
        val clipboard=LocalClipboardManager.current
        val focus=LocalFocusManager.current
        val icon=remember(host){host.skills.artwork("matsumoto","icon")}
        val target=remember(port){host.skills.target()}
        val project=target.optString("id")
        val store=remember(host,port) { MatsuStore(host) }
        val prefs=remember { SkillUserSpace(host,id).data }

        val key=remember(prefs){RoomHandoff.deviceKey(prefs,"room."+project+"."+port.thread)}
        val orders=remember(port,key){RoomHandoff(port,prefs,key)}
        val inflight=remember(port,key){mutableStateMapOf<String,Boolean>()}
        fun phase(m:JSONObject)=RoomIntent.Phase.entries.firstOrNull{it.name==m.optString("dispatch")}
        fun changing(m:JSONObject)=phase(m)?.terminal==false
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
        val link=remember(port){port.conversation}
        val inspector=remember(port){port.inspection}
        val scope=rememberCoroutineScope()
        val reader=remember {PreviewReader()}
        val view=LocalView.current
        var audioId by remember { mutableStateOf("") }
        val replies=remember(port){mutableStateMapOf<String,RoomConversation>()}
        val streams=remember(port){mutableStateMapOf<String,String>()}
        var actions by remember { mutableStateOf("") }
        var stopJob by remember { mutableStateOf("") }
        var active by remember { mutableStateOf("") }
        DisposableEffect(link) {
            val observer=view.viewTreeObserver
            val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused->if(!focused) reader.release() }
            observer.addOnWindowFocusChangeListener(listener)
            onDispose {
                if(observer.isAlive)observer.removeOnWindowFocusChangeListener(listener)
                replies.values.forEach { it.cancel() }
                link.cancel()
                inspector.cancel()
                reader.release()
            }
        }

        val scroll=rememberScrollState()
        fun persist(list:JSONArray):Boolean {
            while(list.length()>32){
                val victim=(0 until list.length()).firstOrNull {
                    val row=list.getJSONObject(it)
                    val work=row.optJSONObject("work")
                    !changing(row) && row.has("reply") && (work==null || work.has("reply") || work.optBoolean("stopped") ||
                        work.optString("review") in listOf("held","large","uncertain"))
                }?:return false
                list.remove(victim)
            }
            if(prefs.edit().putString(key,list.toString()).commit())messages=list
            else {note=t("Could not save locally.","本机保存失败。");return false}
            return true
        }
        fun update(uid:String,change:(JSONObject)->Unit):Boolean {
            if(!port.current())return false
            val list=JSONArray(messages.toString())
            for(i in 0 until list.length()){
                val m=list.getJSONObject(i)
                if(m.optString("uid")==uid){
                    change(m)
                    return persist(list)
                }
            }
            return false
        }
        val failureChecks=remember(port,key){mutableMapOf<String,Long>()}
        fun observe(m:JSONObject,initial:Boolean=false,stop:Boolean=false){
            val uid=m.getString("uid")
            val body=m.getString("input")
            val failed=phase(m)==RoomIntent.Phase.FAILED || (!stop && phase(m)==RoomIntent.Phase.RECOVERING)
            if(failed && SystemClock.elapsedRealtime() < (failureChecks[uid] ?: 0L))return
            if(inflight.put(uid,true)!=null)return
            scope.launch{
                try{
                    val next=if(failed){
                        failureChecks[uid]=SystemClock.elapsedRealtime()+10_000L
                        val checked=orders.recheckFailure(uid,body) ?: return@launch
                        if(checked.runStatus in listOf("Failed","Provider failed"))failureChecks[uid]=Long.MAX_VALUE
                        checked.phase().takeUnless{it==RoomIntent.Phase.UNKNOWN} ?: return@launch
                    }else if(initial){
                        val order=RoomIntent.addressFor(body,"[做] "+m.optString("address"))?.let{orders.resolve(m,null,it)}
                        if(order==null)RoomIntent.Phase.UNRESOLVED else {
                            val receipt=orders.reserveOnce(order,"Only work in the resolved project. Check the requested change and report the actual result.")
                            receipt?.let{orders.dispatchOnce(order,it)}?.phase() ?: RoomIntent.Phase.UNKNOWN
                        }
                    }else orders.refresh(uid,body,stop)
                    val file=if(next==RoomIntent.Phase.FINISHED)orders.readback(uid,body) else null
                    if(next!=phase(m))update(uid){
                        it.put("dispatch",next.name)
                        if(file!=null)it.put("readback",file)
                    }
                }catch(e:CancellationException){throw e}
                catch(_:Exception){
                    if(!failed && phase(m)!=RoomIntent.Phase.UNKNOWN)update(uid){it.put("dispatch",RoomIntent.Phase.UNKNOWN.name)}
                }finally{inflight.remove(uid)}
            }
        }
        fun fail(uid:String,cancelled:Boolean=false) {
            update(uid){
                it.put("failed",true).put("reply","")
                if(cancelled)it.put("cancelled",true)
            }
            replies.remove(uid)
            streams.remove(uid)
        }
        fun asset(role:String):String? {
            val library=host.skills.library
            val item=library.forTurn().singleOrNull { it.id==role && !it.portable && "method" in it.resources }
                ?:return null
            return library.assets(item).getString("application/skills/$role/method.json")
        }
        fun send(retry:JSONObject?=null){
            val start=SystemClock.elapsedRealtime()
            val body=retry?.optString("input") ?: input.trim()
            if(retry!=null && (messages.optJSONObject(messages.length()-1)!==retry || retry.has("work") || retry.has("submissionUnknown") || retry.has("continuedBy")))return
            if(!port.current() || body.isEmpty())return
            if(!link.connected()){
                note=t("Check the Vivy connection. Your draft is here.","请检查 Vivy 的连接，草稿已保留。")
                return
            }
            if(replies.size>=2){
                note=t("Two replies are on the way. Your message is saved.","还有两条回复没到，这条先留在输入框里。")
                return
            }
            val channel=port.replyChannel()
            val uid=retry?.getString("uid") ?: UUID.randomUUID().toString()
            reader.release()
            val previous=if(retry==null)messages else JSONArray(messages.toString()).also{it.remove(it.length()-1)}
            val prior=previous.optJSONObject(previous.length()-1)?.takeIf{MatsumotoDialogue.recoverable(it)}
            if(!persist(JSONArray(previous.toString()).put(JSONObject().put("uid",uid).put("input",body))))return
            if(retry==null)edit("")
            note="";confirm=false;replies[uid]=channel
            scope.launch {
                val timeout=launch {
                    delay(15000)
                    if(replies[uid]===channel && streams[uid].isNullOrBlank()){
                        channel.cancel()
                        fail(uid)
                    }
                }
                var first=0L
                try{
                    if(replies[uid]!==channel || !port.current())return@launch
                    val turn=MatsumotoDialogue.prepare(previous,body,active,{
                        // read() returns a fresh project-scoped snapshot. Recompute expiry
                        // without committing an unrelated settings revision during send.
                        store.read().also{ MatsuModel.update(it,System.currentTimeMillis()) }
                    },::asset)
                    val display:(String)->Unit={partial->
                        if(replies[uid]===channel && !MatsumotoDialogue.echo(body,partial,false)){
                            val stream=MatsumotoDialogue.display(partial,false,turn.followUp)
                            streams[uid]=stream
                            if(first==0L && stream.isNotEmpty())first=SystemClock.elapsedRealtime()-start
                        }
                    }
                    if(replies[uid]!==channel || !port.current())return@launch
                    val original=channel.text(turn.system,turn.history,display)
                    if(replies[uid]!==channel || !port.current())return@launch
                    val repeated=MatsumotoDialogue.mode(original)!="[候]" && MatsumotoDialogue.echo(body,original,true)
                    val raw=if(repeated)channel.text(MatsumotoDialogue.reconnect,turn.history,display)
                        else original
                    if(replies[uid]!==channel || !port.current())return@launch
                    if(repeated)check(MatsumotoDialogue.mode(raw) in setOf("","[聊]") && !MatsumotoDialogue.echo(body,raw,true))
                    val work=!repeated && MatsumotoDialogue.mode(raw) in setOf("[做]","[续]","[改]")
                    val reply=MatsumotoDialogue.display(raw,true,turn.followUp)
                    check(work || reply.isNotBlank())
                    val elapsed=SystemClock.elapsedRealtime()-start
                    if(!update(uid){
                        it.put("reply",reply).put("mode",MatsumotoDialogue.mode(raw)).put("firstMs",if(first==0L)elapsed else first).put("elapsedMs",elapsed)
                        if(prior!=null && turn.followUp && MatsumotoDialogue.mode(raw) !in setOf("[候]","[聊]"))it.put("related",prior.getString("uid"))
                        if(work){
                            val address=RoomIntent.addressFor(body,raw)
                            if(address!=null)it.put("address",address).put("dispatch",RoomIntent.Phase.CHECKING.name)
                            else it.put("held",true)
                        }
                        else if(active.isBlank() && MatsumotoDialogue.mode(raw) in setOf("[稿]","[答]") &&
                            MatsumotoReview.reconcile(it,body,reply))Unit
                        else if(!repeated && MatsumotoDialogue.mode(raw)=="[答]" && MatsumotoDialogue.inlineChecks(body,reply))it.put("inlineChecks",true)
                        else if(MatsumotoDialogue.needsCheck(raw)){
                            val inspection=JSONObject().put("inspectionOnly",true).put("procedure",MatsumotoDialogue.mode(raw)=="[稿]")
                            MatsumotoReview.enqueue(inspection,reply)
                            it.put("work",inspection).put("reply","")
                        }
                    })return@launch
                    if(work)messages.optJSONObject((0 until messages.length()).firstOrNull{messages.getJSONObject(it).optString("uid")==uid} ?: -1)
                        ?.takeIf{phase(it)==RoomIntent.Phase.CHECKING}?.let{observe(it,initial=true)}
                }catch(cancel:CancellationException){throw cancel}
                catch(e:Exception){if(replies[uid]===channel)fail(uid)}
                finally { timeout.cancel();if(replies[uid]===channel){replies.remove(uid);streams.remove(uid)} }
            }
        }
        LaunchedEffect(port){
            val initial=JSONArray(messages.toString())
            for(i in 0 until initial.length()){
                val m=initial.getJSONObject(i)
                m.optJSONObject("work")?.let { MatsumotoReview.recover(it) }
                if(changing(m))m.put("dispatch",RoomIntent.Phase.UNKNOWN.name)
                if(m.optBoolean("queued")){m.remove("queued");m.put("held",true).remove("ack")}
                if(!m.has("uid"))m.put("uid",UUID.randomUUID().toString())
                if(!m.has("reply") && m.has("job")){
                    m.put("work",JSONObject().put("job",m.optString("job")).put("start",m.optInt("start")).put("request",m.optString("request")))
                    m.put("reply","")
                }else if(!m.has("reply"))m.put("failed",true).put("reply","")
            }
            if(initial.toString()!=messages.toString())persist(initial)
            while(port.current()){
                // Historical job receipts are read-only. A selected host chat cannot authorize a room execution.
                active=(0 until messages.length()).mapNotNull{messages.getJSONObject(it).optJSONObject("work")?.optString("job")}
                    .singleOrNull{port.active(it)}.orEmpty()
                if(!view.isShown)failureChecks.clear() else for(i in 0 until messages.length()){
                    val entry=messages.getJSONObject(i)
                    if((changing(entry) || phase(entry)==RoomIntent.Phase.FAILED) && entry.getString("uid") !in inflight)observe(entry)
                }
                delay(2500)
            }
        }
        LaunchedEffect(inspector){
            while(port.current()){
                delay(250)
                if(!inspector.connected() || !view.isShown)continue
                val entry=(0 until messages.length()).map { messages.getJSONObject(it) }
                    .firstOrNull { it.optJSONObject("work")?.optString("review")=="queued" } ?: continue
                val uid=entry.getString("uid")
                val w=entry.getJSONObject("work")
                if(!update(uid){it.getJSONObject("work").put("review","checking")})continue
                val timeout=launch { delay(45000);inspector.cancel() }
                try {
                    val role=MatsumotoReview.instructions(w)
                    val packet=runCatching { MatsumotoReview.packet(entry) }.getOrNull()
                    if(packet==null){
                        update(uid){it.getJSONObject("work").put("review","large")}
                        continue
                    }
                    val bound=MatsumotoReview.binding(key,entry)
                    val response=inspector.text(role,packet){}
                    update(uid){ MatsumotoReview.accept(key,it,bound,response) }
                }catch(cancel:CancellationException){throw cancel}
                catch(e:Exception){update(uid){MatsumotoReview.recover(it.getJSONObject("work"))}}
                finally { timeout.cancel() }
            }
        }
        LaunchedEffect(messages.length(),replies.size,active){
            delay(140)
            if(messages.length()>0 && (replies.isNotEmpty() || scroll.value==0))scroll.scrollTo(scroll.maxValue)
        }
        val pending=replies.isNotEmpty() || active.isNotEmpty() || (0 until messages.length()).any {
            changing(messages.getJSONObject(it)) || messages.getJSONObject(it).optBoolean("queued") || messages.getJSONObject(it).optJSONObject("work")?.optString("review") in listOf("checking","queued")
        }
        var previousEnd by remember(scroll){mutableIntStateOf(-1)}
        var readingNote by remember(scroll){mutableStateOf(false)}
        LaunchedEffect(scroll.maxValue) {
            val end=scroll.maxValue
            val wasAtBottom=previousEnd>=0 && scroll.value==previousEnd
            val follow=!readingNote
            readingNote=false
            previousEnd=end
            if(follow && (wasAtBottom || end-scroll.value in 1..240) && !scroll.isScrollInProgress)scroll.scrollTo(end)
        }

        fun details(){
            focus.clearFocus()
            host.pages.open(t("Conversation & privacy","会话与隐私")){page->
                MatsuData(host,zh)
                if(messages.length()>0 && !pending)TextButton(onClick={page.dismiss();confirm=true}){
                    Text(t("Clear conversation","清空本页对话"),color=MatsuTone.error)
                }
            }
        }
        Column(Modifier.fillMaxSize().background(MatsuTone.paper).imePadding(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(12.dp)){
                if(stopJob.isNotBlank())ConfirmAction(t("Stop this task?","停止这项任务？"),t("Saved changes will remain.","已经保存的修改会保留。"),t("Stop","停止"),t("Keep going","继续执行"),
                    {stopJob=""},{if(port.stop(stopJob)){
                        val owner=(0 until messages.length()).map{messages.getJSONObject(it)}.singleOrNull{it.optJSONObject("work")?.optString("job")==stopJob}
                        if(owner!=null)update(owner.getString("uid")){it.getJSONObject("work").put("stopped",true)}
                    }else note=t("This task is no longer active.","这项任务已不在运行。")
                    stopJob=""})

                if(messages.length()==0){
                    Spacer(Modifier.height(88.dp))
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){IconButton(onClick=::details,modifier=Modifier.size(72.dp)){ SkillIcon(icon,"M",Modifier.size(64.dp)) }}
                }
                if(confirm) AlertDialog(onDismissRequest={confirm=false},containerColor=Color.White,
                    title={Text(t("Clear this conversation?","清空本页对话？"))},
                    text={Text(t("Only these messages will be removed. Your choices, files and Vivy chats stay.","只删除这里的消息。方案选择、文件和 Vivy 会话都会保留。"))},
                    confirmButton={TextButton(onClick={reader.release();persist(JSONArray());confirm=false}){
                        Text(t("Clear","清空"),color=MatsuTone.error)}},
                    dismissButton={TextButton(onClick={confirm=false}){Text(t("Cancel","取消"),color=ink)}})
                for(i in 0 until messages.length()){
                    val m=messages.getJSONObject(i)
                    SelectionContainer(Modifier.align(Alignment.End).padding(start=36.dp).widthIn(max=310.dp)) {
                        Text(m.getString("input"),Modifier
                        .background(MatsuTone.soft,RoundedCornerShape(19.dp,19.dp,5.dp,19.dp)).padding(horizontal=14.dp,vertical=9.dp),color=ink,fontSize=16.sp,lineHeight=23.sp)
                    }
                    val uid=m.optString("uid")
                    val work=m.optJSONObject("work")
                    val state=phase(m)
                    val answer=m.optJSONObject("readback")?.let{
                        val path=it.getString("path")
                        val intro=if(zh || m.optString("input").any{c->c.code in 0x4e00..0x9fff})"我重新打开了 $path，读到的是" else "I reopened $path and found"
                        "$intro\n\n"+it.getString("excerpt")
                    } ?: state?.let{if(zh || m.optString("input").any{c->c.code in 0x4e00..0x9fff})it.zh else it.en} ?:m.optString("reply")
                    if(m.optBoolean("held")) {
                        val cn=m.optString("input").any{it.code in 0x4e00..0x9fff} || zh ||
                            m.has("related") && i>0 && messages.getJSONObject(i-1).optString("input").any{it.code in 0x4e00..0x9fff}
                        SkillNote(if(cn)"还没确定要改哪个项目，这次没有开始。" else "I couldn’t identify the intended project. Nothing started.")
                    }
                    val live=uid in replies && !m.has("reply")
                    val shown=if(live)streams[uid].orEmpty() else answer
                    if(live || (shown.isNotBlank() && !m.optBoolean("inlineChecks") && work?.has("reply")!=true)){
                        Row(Modifier.fillMaxWidth().padding(end=12.dp),verticalAlignment=Alignment.Top){
                            IconButton(onClick=::details,modifier=Modifier.size(42.dp).semantics{contentDescription=t("Conversation & privacy","会话与隐私")}){
                                SkillIcon(icon,"M",Modifier.size(34.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            val shape=RoundedCornerShape(5.dp,19.dp,19.dp,19.dp)
                            Box(Modifier.border(1.dp,MatsuTone.line,shape).combinedClickable(
                                onLongClick={actions=uid},onClick={actions=if(actions==uid)"" else uid}
                            ).padding(horizontal=14.dp,vertical=9.dp)){
                                if(shown.isEmpty())TypingDots()
                                else Text(shown,color=ink,fontSize=16.sp,lineHeight=23.sp)
                            }
                        }
                        if(actions==uid && changing(m) && uid !in inflight)TextButton(onClick={observe(m,stop=true);actions=""}){
                            Text(t("Stop this task","停止这项任务"))
                        }
                        if(actions==uid && active.isNotEmpty() && work?.optString("job")==active)TextButton(onClick={stopJob=work.getString("job")}){
                            Text(t("Stop this task","停止这项任务"))
                        }
                        if(live && actions==uid)TextButton(onClick={replies[uid]?.cancel();fail(uid,true);actions=""}){
                            Text(t("Stop this reply","停止这条回复"))
                        }
                    }
                    if(m.optBoolean("inlineChecks") && work==null){
                        key(uid){
                            MatsumotoArtifact(answer,m.optJSONObject("events"),zh){field,value->
                                update(uid){row->
                                    if(row.optString("reply")==answer){
                                        val events=row.optJSONObject("events")?:JSONObject()
                                        row.put("events",events.put(field,value))
                                    }
                                }
                            }
                        }
                    }
                    if(m.optBoolean("notApplied"))SkillNote(t("This change hasn't reached the task.","这次修改没能加到原任务中。"))
                    if(m.optBoolean("changePending"))SkillNote(t("Change not confirmed yet.","还没确认这次修改是否生效。"))
                    if(m.optBoolean("submissionUnknown"))SkillNote(t(
                        "Check the Vivy task before retrying. Submission is uncertain.",
                        "未确认是否已提交，请先查看 Vivy 任务，避免重复保存。"))
                    if((m.optBoolean("failed") || m.optBoolean("unstarted")) && !m.has("continuedBy") && messages.optJSONObject(i+1)?.optString("related")!=uid){
                        if(m.has("cancelled"))SkillNote(t("Reply stopped","已停止回复"))
                        else {
                            SkillNote(if(zh || m.optString("input").any{it.code in 0x4e00..0x9fff})"刚才没接上。消息还在，事情还没开始。" else "The reply was interrupted. Your message is still here.")
                            if(i==messages.length()-1 && !m.has("request") && !m.has("submissionUnknown"))TextButton(onClick={
                                send(m)
                            }){Text(t("Try again","重试"))}
                        }
                    }
                    if(work!=null){
                        val result=work.optString("reply")
                        if(result.isNotEmpty()){
                            if(work.optString("review")=="recomputed"){
                                SkillNote(t("Recalculated from your figures · Draft","按原始数字重算 · 草稿"))
                                SelectionContainer { NoteBody(result) }
                                var original by remember(uid){mutableStateOf(false)}
                                TextButton(onClick={original=!original}){
                                    Text(if(original)t("Hide initial draft","收起初稿") else t("Initial draft · unchecked","查看未核实的初稿"),color=ink)
                                }
                                if(original)NoteBody(work.optString("candidate"))
                            }else if(work.optString("review")=="summary"){
                                if(work.optBoolean("localReview"))key(uid){
                                    SavedNoteCheck(port,m,host.pages.generation,zh){readingNote=true}
                                }else {
                                    SkillNote(t("Task report · File contents unverified","任务回报 · 尚未核实文件内容"))
                                    SelectionContainer { Text(remember(result){MatsumotoReview.publicReport(result)},color=ink,fontSize=16.sp,lineHeight=23.sp) }
                                }
                            } else key(uid){
                                MatsumotoArtifact(result,work.optJSONObject("events"),zh){field,value->
                                    update(uid){
                                        val target=it.getJSONObject("work")
                                        if(target.optString("reply")==result){
                                            val events=target.optJSONObject("events")?:JSONObject()
                                            target.put("events",events.put(field,value))
                                        }
                                    }
                                }
                            }
                        }else if(work.has("review")){
                            when(work.optString("review")){
                                "checking","queued" -> SkillNote(if(work.optBoolean("repair"))
                                    t("Correcting the draft…","正在修订草稿…") else if(inspector.connected())
                                    t("Checking the result…","正在核对成品…") else t("Waiting for connection","等待连接"))
                                "uncertain" -> SkillNote(t("Change unconfirmed. Check the original task in Vivy.","补充要求未确认，请在 Vivy 核对原任务。"))
                                "large" -> SkillNote(t("Too long to check here. Full result in Vivy.","内容较长，未复核。请在 Vivy 查看全文。"))
                                else -> {
                                    val paused=work.optString("review")=="paused"
                                    SkillNote(if(paused)t("Check interrupted. Draft saved.","复核中断，草稿已保存。")
                                        else if(work.optBoolean("invalidCounts"))t("Could not confirm the controls.","未能确认页面控件数量。")
                                        else if(work.optBoolean("unsupportedFigures"))t("I couldn't trace a time or quantity to your request. The draft is unverified.","草稿里有时间或数量找不到依据，暂未通过核对。")
                                        else if(work.optBoolean("procedure"))t("Draft only. Some rules could not be verified.","草稿中仍有规则未能核实。")
                                        else t("Unverified · ","未通过复核 · ")+work.optString("reason"))
                                    if(paused)TextButton(onClick={
                                        update(uid){it.getJSONObject("work").put("review","queued")}
                                    }){Text(t("Resume check","继续复核"))}
                                    var show by remember(uid){mutableStateOf(work.optBoolean("unparsed"))}
                                    TextButton(onClick={show=!show}){ Text(if(show)t("Hide draft","收起草稿") else t("View draft","查看草稿")) }
                                    if(show)NoteBody(work.optString("candidate"))
                                }
                            }
                        }else if(work.optBoolean("stopped"))SkillNote(t("Waiting stopped.","已停止等待。"))
                        else if(work.has("job") && !port.active(work.optString("job")))SkillNote(t("No confirmed result for this earlier task.","旧任务尚无可核实的结果。"))
                    }
                    val readable=if(work?.optBoolean("localReview")==true)"" else work?.optString("reply")?.ifBlank{answer} ?: answer
                    val checked=work?.optString("review")=="checked"
                    if(readable.isNotBlank() && (actions==uid || audioId==uid && reader.state!=PreviewAudio.Idle)){
                        var detail by remember(uid){ mutableStateOf(false) }
                        val speaking=audioId==uid && (reader.state==PreviewAudio.Loading || reader.state==PreviewAudio.Reading)
                        val unavailable=reader.state==PreviewAudio.Unavailable && audioId==uid
                        Column {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                MatsuAction("copy",t("Copy","复制")){
                                    clipboard.setText(AnnotatedString(readable))
                                    note=t("Copied","已复制")
                                }
                                MatsuAction(if(speaking)"stop" else "voice",
                                    if(speaking)t("Stop","停止") else if(unavailable)t("Retry","重试朗读") else t("Listen","朗读"),speaking){
                                    if(speaking)reader.release() else {
                                        audioId=uid
                                        reader.read(host,readable,if(readable.any{it.code in 0x4e00..0x9fff})Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH)
                                    }
                                }
                                if(checked) {
                                    MatsuAction("plan",t("See check","看复核依据"),detail){detail=!detail}
                                    if(work?.optBoolean("revised")==true)Text(t("Revised","已修订"),fontSize=13.sp,color=MatsuTone.muted)
                                }
                            }
                            if(detail)SelectionContainer { Text(work?.optString("evidence").orEmpty(),color=MatsuTone.muted,fontSize=14.sp,lineHeight=21.sp) }
                            if(unavailable)Text(t("Offline voice unavailable. Tap the speaker to retry.","离线语音不可用，点扬声器重试。"),color=MatsuTone.muted,fontSize=13.sp)
                        }
                    }
                }
            }
            if(note.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically){
                Text(note,Modifier.weight(1f),color=MatsuTone.muted,fontSize=14.sp,lineHeight=20.sp)
                MatsuAction("close",t("Dismiss","关闭提示")){note=""}
            }
            MatsumotoComposer(input,zh,{if(it.length<=1600){edit(it);note=""}else note=t("Limit: 1,600 characters. Draft kept.","最多 1600 字，原草稿已保留。")},{send()})
        }
    }
}

@Composable private fun TypingDots(){
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit){while(true){delay(350);step=(step+1)%3}}
    Row(Modifier.height(23.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        repeat(3){Box(Modifier.size(5.dp).background(if(it==step)MatsuTone.ink else MatsuTone.line,CircleShape))}
    }
}

@Composable
private fun SavedNoteCheck(port:RoomPort,message:JSONObject,generation:Long,zh:Boolean,onRead:()->Unit){
    val task=message.getJSONObject("work")
    val job=task.getString("job")
    val start=task.getInt("start")
    val brief=buildString {
        append(message.getString("input"))
        task.optJSONArray("changes")?.let { changes ->
            for(i in 0 until changes.length())appendLine().append(changes.getString(i))
        }
    }
    var saved by remember(port,generation,job,start,brief){mutableStateOf<MatsumotoDelivery.Finding?>(null)}
    var expanded by remember(port,generation,job){mutableStateOf(false)}
    var replacement by remember(port,generation,job,start,brief){mutableStateOf<(() -> Boolean)?>(null)}
    var expected by remember(port,generation,job,start,brief){mutableStateOf("")}
    var failed by remember(port,generation,job,start,brief){mutableStateOf(false)}
    var retry by remember(job){mutableIntStateOf(0)}
    var status by remember(port,generation,job,start,brief,zh,retry){mutableStateOf("")}
    fun text(en:String,cn:String)=if(zh)cn else en
    val missing=text("Cannot verify this saved version.","无法核对这次保存的版本。")
    LaunchedEffect(port,generation,job,start,brief,zh,retry){
        saved=null
        replacement=null
        val ref=try{port.output(start,job)}catch(e:CancellationException){throw e}catch(_:Exception){null}
        val finding=try {
            MatsumotoDelivery.local(brief,ref,port::readOutput,port::current)
        }catch(e:CancellationException){throw e}catch(_:Exception){null}
        status=when(finding?.display()){
            MatsumotoDelivery.Decision.UNTRACED_AMOUNT ->
                text("Check this wording against the brief · ","请对照原要求核对这些写法 · ")+
                    finding.figures().joinToString(if(zh)"、" else ", ").ifEmpty{text("unlisted values","较长数值")}
            MatsumotoDelivery.Decision.NO_FINDING ->
                text("No extra times or quantities detected. Omissions and rules unchecked.",
                     "未发现新增的时间或数量，未检查遗漏或规则。")
            else -> missing
        }
        if(status!=missing && finding!=null){
            val original=finding.document()
            val rules=ref?.let{port.noteRules(it)}
            if(original!=null && ref!=null && rules!=null){
                val facts=MatsumotoFacts.inspect(brief)?.check
                val gaps=MatsumotoDelivery.unmatchedClauses(brief,original,rules::containsClause)
                if(expected.isNotEmpty() && original!=expected){
                    status=text("Readback differs. Open the current note.","回读内容不同，请核对当前笔记。")
                }else if(expected.isNotEmpty()){
                    status=text("Saved and read back. The replacement matches.","已重新读取，保存内容与修订稿一致。")
                    expanded=true
                }else if(facts!=null && original==facts.note){
                    status=text("The saved note matches the calculation.","保存内容与重算结果一致。")
                }else if(gaps>0 && finding.display()==MatsumotoDelivery.Decision.NO_FINDING){
                    status=text("Some wording has no exact match in the request or project instructions.","原要求和项目说明中找不到部分原文，仍需核实。")
                }
                if(facts!=null && !facts.matches(original) && expected.isEmpty() && !failed){
                    val sha=java.security.MessageDigest.getInstance("SHA-256").digest(original.toByteArray()).joinToString(""){"%02x".format(it)}
                    replacement={port.replaceNote(ref,sha,rules.version,facts.note)}
                }
            }
            saved=finding
            while(finding.display()!=MatsumotoDelivery.Decision.UNAVAILABLE)delay(500)
            saved=null
            status=missing
        }
    }
    if((status==missing || failed) && port.job()==job && !port.active(job)){
        TextButton(onClick={failed=false;expanded=false;retry++}){Text(text("Recheck saved note","重新核对已保存的笔记"),color=MatsuTone.muted)}
    }
    SkillNote(if(failed)text("Could not confirm the change. Reopen the current note.","未能确认修改，请重新打开当前笔记。")
        else status.ifEmpty{text("Reading the saved version…","正在读取保存版本…")})
    saved?.document()?.let { body ->
        val facts=remember(brief){MatsumotoFacts.inspect(brief)?.check}
        if(facts!=null && !facts.matches(body)){
            SkillNote(text("Recalculated separately · Saved note unchanged","独立重算 · 未更改原文件"))
            SelectionContainer { NoteBody(facts.note) }
        }
        TextButton(onClick={if(!expanded)onRead();expanded=!expanded}){
            Text(if(expanded)text("Hide note","收起笔记") else text("Read saved note","阅读已保存笔记"),color=MatsuTone.ink)
        }
        if(expanded)SelectionContainer { NoteBody(body) }
        if(expanded && facts!=null && !facts.matches(body) && replacement!=null)TextButton(onClick={
                val commit=replacement ?: return@TextButton
                replacement=null
                if(commit())expected=facts.note else failed=true
                retry++
            }){Text(text("Replace entire note with this draft","用这份修订稿替换整篇笔记"),color=MatsuTone.ink)}
    }
}
