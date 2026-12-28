package app.vivy.android

import androidx.compose.foundation.background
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
    @Composable override fun Content(host:Main,port:RoomPort,zh:Boolean) {
        fun t(en:String,cn:String)=if(zh)cn else en
        val ink=MatsuTone.ink
        val clipboard=LocalClipboardManager.current
        val focus=LocalFocusManager.current
        val icon=remember(host){host.skills.artwork("matsumoto","icon")}
        val target=remember(port){host.skills.target()}
        val project=target.optString("id")
        if(project.isBlank() || target.optBoolean("unavailable")){
            SkillNote(t("Project unavailable. Reopen it in Vivy.","项目不可用，请在 Vivy 中重新打开。"))
            return
        }
        val store=remember { MatsuStore(host) }
        val prefs=remember { SkillUserSpace(host,id).data }
        var wording by remember { mutableStateOf(prefs.getString("wording."+project,"").orEmpty()) }
        val key="room."+project+"."+port.thread
        var messages by remember(key) { mutableStateOf(JSONArray(prefs.getString(key,"[]")!!)) }
        var state by remember(key) { mutableStateOf(store.read()) }
        val draftKey = "$key.draft"
        var input by remember(draftKey) { mutableStateOf(prefs.getString(draftKey,"").orEmpty()) }
        var menu by remember { mutableStateOf(false) }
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
        var foreground by remember { mutableStateOf("") }
        var stream by remember { mutableStateOf("") }
        var clock by remember { mutableLongStateOf(0L) }
        var active by remember { mutableStateOf("") }
        var resumable by remember(port){mutableStateOf(emptySet<String>())}
        var steering by remember { mutableStateOf(false) }
        var sendingSteer by remember { mutableStateOf(false) }
        var progress by remember { mutableStateOf("") }
        DisposableEffect(link) {
            val observer=view.viewTreeObserver
            val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused->if(!focused) reader.release() }
            observer.addOnWindowFocusChangeListener(listener)
            onDispose {
                if(observer.isAlive)observer.removeOnWindowFocusChangeListener(listener)
                link.cancel()
                inspector.cancel()
                reader.release()
            }
        }
        var evidence by remember { mutableStateOf(false) }
        val scroll=rememberScrollState()
        fun persist(list:JSONArray):Boolean {
            while(list.length()>32){
                val victim=(0 until list.length()).firstOrNull {
                    val row=list.getJSONObject(it)
                    val work=row.optJSONObject("work")
                    row.has("reply") && (work==null || work.has("reply") || work.optBoolean("stopped") ||
                        work.optString("review") in listOf("held","large","uncertain"))
                }?:return false
                list.remove(victim)
            }
            if(prefs.edit().putString(key,list.toString()).commit())messages=list
            else {note=t("Could not save locally.","本机保存失败。");return false}
            return true
        }
        fun change(block:(JSONObject)->Unit){
            runCatching{store.edit(state.optInt("revision"),block)}.onSuccess{state=it}
                .onFailure{note=t("The result changed. Check the latest card.","成果有更新，请先查看新卡片。")}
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
        fun restore(text:String){
            if(input.isBlank())edit(text)
            else note=t("Finish your draft first.","请先处理输入框中的草稿。")
        }
        fun fail(uid:String) {
            update(uid){it.put("failed",true).put("reply","")}
            foreground=""
            stream=""
        }
        fun asset(role:String):String? {
            val library=host.skills.library
            val item=library.forTurn().singleOrNull { it.id==role && !it.portable && "method" in it.resources }
                ?:return null
            return library.assets(item).getString("application/skills/$role/method.json")
        }
        fun hint(body:String)=runCatching { MatsuIndex.hint(body,source=::asset) }.getOrDefault("")
        fun canSaveNote()=port.current() && host.skills.fullAccess && !target.optBoolean("unavailable") &&
            target.optString("path").startsWith("/local/") && target.optString("root").isEmpty()
        fun saveNote(){
            val body=input.trim()
            if(body.isEmpty() || steering || foreground.isNotEmpty() || active.isNotEmpty() ||
                !canSaveNote() || port.blocker()!=null){
                note=t("Vivy is unavailable. Your draft is here.","暂时无法保存，草稿已保留。")
                return
            }
            val request=MatsumotoDialogue.noteAssignment(body,hint(body))
            val uid=UUID.randomUUID().toString()
            val row=JSONObject().put("uid",uid).put("input",body).put("mode","[做]").put("reply","")
                .put("submissionUnknown",true)
            if(!persist(JSONArray(messages.toString()).put(row)))return
            edit("");note="";reader.release()
            val cursor=try{port.submitForReview(request)}catch(e:CancellationException){throw e}
                catch(_:Exception){return}
            if(cursor<0)return
            active=port.job()
            update(uid){
                it.remove("submissionUnknown")
                it.put("work",JSONObject().put("job",active).put("previousRound",state.optInt("round"))
                    .put("start",cursor).put("request",request).put("localReview",true))
            }
        }
        fun send(){
            if(foreground.isNotEmpty()){
                link.cancel()
                fail(foreground)
                return
            }
            val body=input.trim()
            if(!port.current() || body.isEmpty())return
            if(!link.connected()){
                note=t("Check the Vivy connection. Your draft is here.","请检查 Vivy 的连接，草稿已保留。")
                return
            }
            if(steering){
                if(sendingSteer)return
                sendingSteer=true
                val targetJob=active
                val target=(0 until messages.length()).map { messages.getJSONObject(it) }
                    .firstOrNull { it.optJSONObject("work")?.optString("job")==targetJob }
                if(target==null || !update(target.getString("uid")){it.getJSONObject("work").put("awaitingChange",true)}){
                    sendingSteer=false
                    return
                }
                fun settle(accepted:Boolean){
                    sendingSteer=false
                    update(target.getString("uid")){
                        val w=it.getJSONObject("work")
                        w.remove("awaitingChange")
                        if(accepted)w.put("changes",(w.optJSONArray("changes")?:JSONArray()).put(body))
                    }
                }
                if(!link.steer(targetJob,body){status->
                    settle(status=="accepted")
                    if(status=="accepted"){
                        if(input==body)edit("")
                        steering=false
                        note=t("Added to the task.","已补充到当前任务。")
                    }else note=t("Check the task before trying again.","请核对任务，草稿已保留。")
                }){
                    settle(false)
                    note=t("This step can't accept changes yet.","当前步骤暂时不能接收补充，草稿已保留。")
                }
                return
            }
            val uid=UUID.randomUUID().toString()
            reader.release()
            val busy=active.isNotBlank()
            val history=MatsumotoDialogue.history(messages,body,busy)
            val style=runCatching { MatsumotoDialogue.style(store.collect()) }.getOrDefault("")
            val start=SystemClock.elapsedRealtime()
            if(!persist(JSONArray(messages.toString()).put(JSONObject().put("uid",uid).put("input",body))))return
            focus.clearFocus();edit("");note="";confirm=false;foreground=uid;stream="";clock=0L
            scope.launch {
                var first=0L
                try{
                    val display:(String)->Unit={partial->
                        if(foreground==uid && !MatsumotoDialogue.echo(body,partial,false)){
                            stream=MatsumotoDialogue.display(partial,false)
                            if(first==0L && stream.isNotEmpty())first=SystemClock.elapsedRealtime()-start
                        }
                    }
                    if(foreground!=uid || !port.current())return@launch
                    val lookup=runCatching { MatsuIndex.lookup(body,source=::asset) }.getOrNull()
                    val method=lookup?.body.orEmpty()
                    val original=link.text(MatsumotoDialogue.instructions(busy,style,body,method),history,display)
                    if(foreground!=uid || !port.current())return@launch
                    val repeated=MatsumotoDialogue.echo(body,original,true)
                    val raw=if(repeated)link.text(MatsumotoDialogue.reconnect,MatsumotoDialogue.oneTurn(body),display)
                        else original
                    if(foreground!=uid || !port.current())return@launch
                    if(repeated)check(MatsumotoDialogue.mode(raw) in setOf("","[聊]") && !MatsumotoDialogue.echo(body,raw,true))
                    val work=!busy && !repeated && MatsumotoDialogue.task(raw)
                    val reply=MatsumotoDialogue.display(raw,true)
                    check(work || reply.isNotBlank())
                    val elapsed=SystemClock.elapsedRealtime()-start
                    if(!update(uid){
                        it.put("reply",reply).put("mode",MatsumotoDialogue.mode(raw)).put("firstMs",if(first==0L)elapsed else first).put("elapsedMs",elapsed)
                        if(work)it.put("unstarted",true)
                        else if(!busy && MatsumotoDialogue.mode(raw) in setOf("[稿]","[答]") &&
                            MatsumotoReview.reconcile(it,body,reply))Unit
                        else if(!repeated && MatsumotoDialogue.mode(raw)=="[答]" && MatsumotoDialogue.inlineChecks(body,reply))it.put("inlineChecks",true)
                        else if(MatsumotoDialogue.needsCheck(raw)){
                            val inspection=JSONObject().put("inspectionOnly",true).put("procedure",MatsumotoDialogue.mode(raw)=="[稿]")
                            MatsumotoReview.enqueue(inspection,reply)
                            it.put("work",inspection).put("reply","")
                        }
                    })return@launch
                    if(work && link.visible() && view.isShown && view.hasWindowFocus()){
                        val request=MatsumotoDialogue.assignment(body,runCatching { lookup?.projectHint?.invoke() }.getOrNull().orEmpty())
                        val cursor=port.submit(request)
                        if(cursor>=0){
                            active=port.job()
                            update(uid){
                                it.remove("unstarted")
                                it.put("work",JSONObject().put("job",active).put("previousRound",state.optInt("round")).put("start",cursor).put("request",request))
                            }
                        }
                    }
                }catch(cancel:CancellationException){throw cancel}
                catch(e:Exception){if(foreground==uid)fail(uid)}
                finally{if(foreground==uid){foreground="";stream=""}}
            }
        }
        LaunchedEffect(foreground){
            if(foreground.isEmpty())return@LaunchedEffect
            val start=SystemClock.elapsedRealtime()
            while(true){delay(500);clock=(SystemClock.elapsedRealtime()-start)/1000}
        }
        LaunchedEffect(port){
            val initial=JSONArray(messages.toString())
            for(i in 0 until initial.length()){
                val m=initial.getJSONObject(i)
                m.optJSONObject("work")?.let { MatsumotoReview.recover(it) }
                if(!m.has("uid"))m.put("uid",UUID.randomUUID().toString())
                if(!m.has("reply") && m.has("job")){
                    m.put("work",JSONObject().put("job",m.optString("job")).put("start",m.optInt("start")).put("request",m.optString("request")))
                    m.put("reply","")
                }else if(!m.has("reply"))m.put("failed",true).put("reply","")
            }
            if(initial.toString()!=messages.toString())persist(initial)
            var previous:List<Any?>?=null
            while(port.current()){
                val latest=runCatching {store.read()}.getOrNull()?:break
                if(latest.optInt("revision")!=state.optInt("revision"))state=latest
                var found=""
                val signal=port.signal()+listOf(sendingSteer)
                val changed=previous!=signal
                previous=signal
                val eligible=mutableSetOf<String>()
                val snapshot=messages
                for(i in 0 until snapshot.length()){
                    val m=snapshot.getJSONObject(i)
                    val w=m.optJSONObject("work")?:continue
                    if(w.has("reply") || w.has("review") || w.optBoolean("stopped"))continue
                    val job=w.getString("job")
                    if(port.active(job)){found=job;continue}
                    val start=w.getInt("start")
                    val request=w.getString("request")
                    if(changed && port.resumable(start,job))eligible.add(job)
                    val reply=if(job in eligible || job in resumable && !changed)null else port.reply(start,request,job) ?: if(changed)port.savedReply(start,request,job) else null
                    if(reply!=null && !sendingSteer)update(m.getString("uid")){
                        val task=it.getJSONObject("work")
                        if(task.optBoolean("awaitingChange")){
                            task.put("review","uncertain")
                        }else MatsumotoReview.enqueue(task,reply)
                    }
                }
                if(changed)resumable=eligible
                if(active!=found){steering=false;sendingSteer=false}
                active=found
                progress=if(found.isEmpty())"" else link.progress(found)
                delay(if(found.isEmpty())950L else 350L)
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
        LaunchedEffect(messages.length(),foreground,active){
            delay(140)
            if(messages.length()>0 && (foreground.isNotEmpty() || scroll.value==0))scroll.scrollTo(scroll.maxValue)
        }
        val pending=foreground.isNotEmpty() || active.isNotEmpty() || (0 until messages.length()).any {
            messages.getJSONObject(it).optJSONObject("work")?.optString("review") in listOf("checking","queued")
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
        val last=messages.optJSONObject(messages.length()-1)
        val latestTask=(messages.length()-1 downTo 0).firstNotNullOfOrNull {
            messages.getJSONObject(it).optJSONObject("work")?.takeIf { task->task.has("job") }
        }
        val report=state.optJSONObject("report")?.takeIf{latestTask?.let {
            it.has("reply") && it.optInt("previousRound",-1)<state.optInt("round")
        }==true}
        val feedback=state.optString("feedback")
        Column(Modifier.fillMaxSize().background(MatsuTone.paper).imePadding(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(14.dp)){
                if(messages.length()==0){
                    Spacer(Modifier.height(88.dp))
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){SkillIcon(icon,"M",Modifier.size(64.dp))}
                }
                if(confirm) AlertDialog(onDismissRequest={confirm=false},containerColor=Color.White,
                    title={Text(t("Clear this conversation?","清空本页对话？"))},
                    text={Text(t("Vivy chat and project records are kept.","Vivy 会话与项目记录将保留。"))},
                    confirmButton={TextButton(onClick={reader.release();persist(JSONArray());confirm=false}){
                        Text(t("Clear","清空"),color=MatsuTone.error)}},
                    dismissButton={TextButton(onClick={confirm=false}){Text(t("Cancel","取消"),color=ink)}})
                for(i in 0 until messages.length()){
                    val m=messages.getJSONObject(i)
                    SelectionContainer(Modifier.align(Alignment.End).padding(start=36.dp).widthIn(max=310.dp)) {
                        Text(m.getString("input"),Modifier
                        .background(MatsuTone.soft,RoundedCornerShape(21.dp)).padding(horizontal=16.dp,vertical=11.dp),color=ink,fontSize=16.sp,lineHeight=23.sp)
                    }
                    val uid=m.optString("uid")
                    val work=m.optJSONObject("work")
                    if(uid==foreground && foreground.isNotEmpty()){
                        if(stream.isNotEmpty())Text(stream,lineHeight=24.sp)
                        else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            CircularProgressIndicator(Modifier.size(16.dp),color=ink,strokeWidth=2.dp)
                            Text(if(clock<3)t("Thinking…","思考中…") else t("Waiting for a reply · ","等待回复 · ")+clock+"s",
                                color=MatsuTone.muted,fontSize=14.sp)
                        }
                    }
                    val answer=m.optString("reply")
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
                    }else if(answer.isNotEmpty() && work?.has("reply")!=true)SelectionContainer { NoteBody(answer) }
                    if(m.optBoolean("submissionUnknown"))SkillNote(t(
                        "Check the Vivy task before retrying. Submission is uncertain.",
                        "未确认是否已提交，请先查看 Vivy 任务，避免重复保存。"))
                    if(m.optBoolean("failed") || m.optBoolean("unstarted")){
                        Text(if(m.optBoolean("failed"))t("Reply interrupted.","回复中断。") else
                            t("Task not started. Check the current Vivy chat.","任务未启动，请检查当前 Vivy 会话。"),color=MatsuTone.error,fontSize=14.sp)
                        TextButton(onClick={restore(m.getString("input"))}){ Glyph("edit",ink,Modifier.size(17.dp));Spacer(Modifier.width(8.dp));Text(t("Restore text","放回输入框"),color=ink) }
                    }
                    if(work!=null){
                        val result=work.optString("reply")
                        if(result.isNotEmpty()){
                            if(work.optString("review")=="recomputed"){
                                SkillNote(t("Recalculated from your figures · Draft","按原始数字重算 · 草稿"))
                                SelectionContainer { Text(result,color=ink,fontSize=16.sp,lineHeight=23.sp) }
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
                        else if(!port.active(work.optString("job"))){
                            if(work.getString("job") in resumable){
                                TextButton(onClick={
                                    if(!port.resume(work.getInt("start"),work.getString("job")))
                                        note=t("Not resumed. Check the original chat and workspace.","未能继续，请核对原会话和工作区。")
                                }){
                                    Text(t("Resume task","继续任务"))
                                }
                            }
                            TextButton(onClick={
                                if(!port.active(work.optString("job"))){
                                    update(uid){it.getJSONObject("work").put("stopped",true)}
                                    restore(m.getString("input"))
                                }
                            }){Text(t("Check Vivy · Stop waiting and keep text","请先核对 Vivy · 结束等待并保留输入"))}
                        }
                    }
                    val readable=if(work?.optBoolean("localReview")==true)"" else work?.optString("reply")?.ifBlank{answer} ?: answer
                    val checked=work?.optString("review")=="checked"
                    if(readable.isNotBlank() && (checked || i==messages.length()-1 && work==null)){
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
                if(report!=null){
                    Column(Modifier.fillMaxWidth().border(1.dp,MatsuTone.line,RoundedCornerShape(18.dp)).padding(16.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Text(if(feedback=="good")t("Accepted","已认可") else
                            t("Project update · ","项目进展 · ")+state.optInt("round"),color=MatsuTone.muted,fontSize=13.sp)
                        Text(report.getString("result"),color=ink,fontWeight=FontWeight.SemiBold,fontSize=18.sp,lineHeight=26.sp)
                        Text(t("Next · ","接下来 · ")+report.getString("next"),color=ink)
                    }
                    SkillNote(t("Shared project report · ","项目共享报告 · ")+report.getString("goal"))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        listOf("good","revise").forEachIndexed{i,value->
                            OutlinedButton(onClick={change {it.put("feedback",if(feedback==value)"" else value)}}){
                                if(feedback==value)Glyph("check",ink,Modifier.size(16.dp))
                                Text(if(i==0)t("Good","好") else t("Revise","再改改"),color=ink)
                            }
                        }
                        MatsuAction("plan",t("Evidence","依据"),evidence){evidence=!evidence}
                    }
                    if(evidence)SkillNote(report.getString("evidence"))
                }
                if(report!=null) {
                    key(state.optInt("round")) {
                        report.optJSONObject("allocation")?.let { plan ->
                            SplitTrial(plan,state.optJSONArray("trialCounts"),zh) { counts ->
                                change { MatsuModel.trial(it,counts) }
                            }
                        }
                        DirectionSurvey(report,state.optString("choice"),zh) { choice ->
                            change { MatsuModel.vote(it,choice,System.currentTimeMillis()) }
                        }
                    }
                    val result = report.getString("result")
                    val options = listOf(result,result+"\n"+report.getString("evidence"),
                        t("Next · ","接下来 · ")+report.getString("next"))
                    key(state.optInt("round")){
                        MatsumotoPreview(zh,options,wording){i->
                            val value="ABC"[i].toString()
                            val k="wording."+project
                            val choice=if(prefs.getString(k,"")==value)"" else value
                            if(prefs.edit().putString(k,choice).commit())wording=choice
                        }
                    }
                    if(wording.isNotEmpty())SkillNote(t("Reading style · ","表达方式 · ")+wording+t(" · Choose again to undo"," · 再选一次即可撤回"))
                }
            }
            if(active.isNotEmpty()){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(t("Project · ","项目 · ")+progress.ifBlank{t("Task running","进行中")},Modifier.weight(1f),fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    TextButton(onClick={steering=!steering;note=""},enabled=!sendingSteer){
                        Text(if(steering)t("Back to chat","返回聊天") else t("Steer task","补充到任务"),color=ink)
                    }
                }
            }
            if(steering)SkillNote(t("Send to the running task","发送给当前任务"))
            if(note.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically){
                Text(note,Modifier.weight(1f),color=MatsuTone.muted,fontSize=14.sp,lineHeight=20.sp)
                MatsuAction("close",t("Dismiss","关闭提示")){note=""}
            }
            MatsumotoComposer(input,zh,foreground.isNotEmpty(),{if(it.length<=1600){edit(it);note=""}else note=t("Limit: 1,600 characters. Draft kept.","最多 1600 字，原草稿已保留。")},{
                    Box {
                        IconButton(onClick={focus.clearFocus();menu=true},modifier=Modifier.semantics {
                            contentDescription=t("Room options","对话选项")
                        }) { Glyph("add",ink,Modifier.size(22.dp)) }
                        AnchoredMenu(expanded=menu,onDismissRequest={menu=false},paper=Color.White){
                            if(menu && !pending && !steering && input.isNotBlank() && canSaveNote())
                                DropdownMenuItem(text={Column(Modifier.padding(vertical=6.dp)){
                                    Text(t("Send to Vivy to create note","发给 Vivy 生成笔记"))
                                    Text(t("Check times and quantities on device","在本机对照原要求检查时间和数量"),
                                        fontSize=13.sp,color=MatsuTone.muted)
                                }},
                                    onClick={menu=false;saveNote()})
                            if(last?.has("elapsedMs")==true && last.optString("mode")!="[做]") DropdownMenuItem(
                                leadingIcon={Glyph("schedule",ink,Modifier.size(20.dp))},text={Text(t("Response timing","回复用时"))},onClick={
                                    menu=false
                                    note=t("First text ","首段文字 ")+last.optLong("firstMs")+" ms  ·  "+
                                        t("Full reply ","完整回复 ")+last.optLong("elapsedMs")+" ms"
                                })
                            DropdownMenuItem(leadingIcon={Glyph("folder",ink,Modifier.size(20.dp))},text={Text(t("Project desk","工作台"))},onClick={
                                menu=false
                                host.pages.open(t("Project desk","工作台")){MatsumotoDesk(host,zh)}
                            })
                            DropdownMenuItem(leadingIcon={Glyph("layers",ink,Modifier.size(20.dp))},text={Text(t("Heartseed","心种"))},onClick={
                                menu=false
                                host.pages.open(t("Heartseed","心种")){SeedPage(host,zh)}
                            })
                            if(messages.length()>0 && !pending) DropdownMenuItem(
                                leadingIcon={Glyph("delete",MatsuTone.error,Modifier.size(20.dp))},text={Text(t("Clear conversation","清空本页对话"),color=MatsuTone.error)},
                                onClick={menu=false;confirm=true})
                        }
                    }

            },{send()})
        }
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
            SelectionContainer { Text(facts.note,color=MatsuTone.ink,fontSize=16.sp,lineHeight=24.sp) }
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
            }){Text(text("Replace entire note with calculation","用重算结果替换整篇笔记"),color=MatsuTone.ink)}
    }
}
