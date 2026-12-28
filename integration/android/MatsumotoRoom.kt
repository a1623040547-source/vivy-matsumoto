package app.vivy.android

import androidx.compose.foundation.background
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
        val ink=Color(0xff13473e)
        val project=remember { host.skills.target().getString("id") }
        val store=remember { MatsuStore(host) }
        val prefs=remember { SkillUserSpace(host,id).data }
        var wording by remember { mutableStateOf(prefs.getString("wording."+project,"").orEmpty()) }
        val key="room."+project+"."+port.thread
        var messages by remember { mutableStateOf(JSONArray(prefs.getString(key,"[]")!!)) }
        var state by remember { mutableStateOf(store.read()) }
        val draftKey = "$key.draft"
        var input by remember(draftKey) { mutableStateOf(prefs.getString(draftKey,"").orEmpty()) }
        var menu by remember { mutableStateOf(false) }
        fun edit(value:String) {
            input = value.take(1600)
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
            edit("");note="";confirm=false;foreground=uid;stream="";clock=0L
            scope.launch {
                var first=0L
                try{
                    val display:(String)->Unit={partial->
                        if(foreground==uid && !MatsumotoDialogue.echo(body,partial,false)){
                            stream=MatsumotoDialogue.visible(partial,false)
                            if(first==0L && stream.isNotEmpty())first=SystemClock.elapsedRealtime()-start
                        }
                    }
                    if(foreground!=uid || !port.current())return@launch
                    val original=link.text(MatsumotoDialogue.instructions(busy,style,body),history,display)
                    if(foreground!=uid || !port.current())return@launch
                    val repeated=MatsumotoDialogue.echo(body,original,true)
                    val raw=if(repeated)link.text(MatsumotoDialogue.reconnect,MatsumotoDialogue.oneTurn(body),display)
                        else original
                    if(foreground!=uid || !port.current())return@launch
                    if(repeated)check(MatsumotoDialogue.mode(raw) in setOf("","[聊]") && !MatsumotoDialogue.echo(body,raw,true))
                    val reply=MatsumotoDialogue.visible(raw,true)
                    check(reply.isNotBlank())
                    val elapsed=SystemClock.elapsedRealtime()-start
                    val work=!busy && !repeated && MatsumotoDialogue.task(raw)
                    if(!update(uid){
                        it.put("reply",reply).put("mode",MatsumotoDialogue.mode(raw)).put("firstMs",if(first==0L)elapsed else first).put("elapsedMs",elapsed)
                        if(work)it.put("unstarted",true)
                        else if(!repeated && MatsumotoDialogue.inlineChecks(body,reply))it.put("inlineChecks",true)
                        else if(MatsumotoDialogue.needsCheck(raw)){
                            val inspection=JSONObject().put("inspectionOnly",true)
                            MatsumotoReview.enqueue(inspection,reply)
                            it.put("work",inspection).put("reply","")
                        }
                    })return@launch
                    if(work && link.visible() && view.isShown && view.hasWindowFocus()){
                        val request=MatsumotoDialogue.assignment(body)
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
                    val role=if(w.optBoolean("repair")) MatsumotoReview.repair else MatsumotoReview.inspect
                    val packet=runCatching { MatsumotoReview.packet(entry) }.getOrNull()
                    if(packet==null){
                        update(uid){it.getJSONObject("work").put("review","large")}
                        continue
                    }
                    val response=inspector.text(role,packet){}
                    update(uid){ MatsumotoReview.apply(it.getJSONObject("work"),response) }
                }catch(cancel:CancellationException){throw cancel}
                catch(e:Exception){update(uid){MatsumotoReview.recover(it.getJSONObject("work"))}}
                finally { timeout.cancel() }
            }
        }
        LaunchedEffect(messages.length(),foreground,active){
            delay(140)
            if(messages.length()>1)scroll.scrollTo(scroll.maxValue)
        }
        val pending=foreground.isNotEmpty() || active.isNotEmpty() || (0 until messages.length()).any {
            messages.getJSONObject(it).optJSONObject("work")?.optString("review") in listOf("checking","queued")
        }
        LaunchedEffect(scroll.maxValue) {
            if(foreground.isNotBlank() && scroll.maxValue-scroll.value<360)scroll.scrollTo(scroll.maxValue)
        }
        val last=messages.optJSONObject(messages.length()-1)
        val latestTask=(messages.length()-1 downTo 0).firstNotNullOfOrNull {
            messages.getJSONObject(it).optJSONObject("work")?.takeIf { task->task.has("job") }
        }
        val report=state.optJSONObject("report")?.takeIf{latestTask?.let {
            it.has("reply") && it.optInt("previousRound",-1)<state.optInt("round")
        }==true}
        val feedback=state.optString("feedback")
        Column(Modifier.fillMaxSize().imePadding(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(14.dp)){
                if(messages.length()==0){
                    Spacer(Modifier.height(46.dp))
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){MatsumotoScene()}
                }
                if(confirm) AlertDialog(onDismissRequest={confirm=false},containerColor=Color.White,
                    title={Text(t("Clear this conversation?","清空本页对话？"))},
                    text={Text(t("Vivy chat and project records are kept.","Vivy 会话与项目记录将保留。"))},
                    confirmButton={TextButton(onClick={reader.release();persist(JSONArray());confirm=false}){
                        Text(t("Clear","清空"),color=Color(0xffa43127))}},
                    dismissButton={TextButton(onClick={confirm=false}){Text(t("Cancel","取消"),color=ink)}})
                for(i in 0 until messages.length()){
                    val m=messages.getJSONObject(i)
                    Text(m.getString("input"),Modifier.align(Alignment.End).widthIn(max=278.dp)
                        .background(Color(0xffe6f0eb),RoundedCornerShape(18.dp,18.dp,5.dp,18.dp)).padding(horizontal=14.dp,vertical=10.dp),color=ink)
                    val uid=m.optString("uid")
                    val work=m.optJSONObject("work")
                    if(uid==foreground && foreground.isNotEmpty()){
                        if(stream.isNotEmpty())Text(stream,lineHeight=24.sp)
                        else SkillNote(if(clock<3)"···" else t("Waiting for a reply · ","等待回复 · ")+clock+"s")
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
                    }else if(answer.isNotEmpty() && work?.has("reply")!=true)Text(answer,lineHeight=24.sp)
                    if(m.optBoolean("failed") || m.optBoolean("unstarted")){
                        SkillNote(if(m.optBoolean("failed"))t("Reply interrupted.","回复中断。") else
                            t("Task not started. Check the current Vivy chat.","任务未启动，请检查当前 Vivy 会话。"))
                        TextButton(onClick={restore(m.getString("input"))}){ Text(t("Restore text","放回输入框")) }
                    }
                    if(work!=null){
                        val result=work.optString("reply")
                        if(result.isNotEmpty()){
                            if(work.optString("review")=="checked"){
                                var detail by remember(uid) { mutableStateOf(false) }
                                TextButton(onClick={detail=!detail}){
                                    Text(if(work.optBoolean("revised"))t("Revised · See check","已修订 · 看复核依据")
                                         else t("See check","看复核依据"))
                                }
                                if(detail) SkillNote(work.optString("evidence"))
                            }
                            key(uid){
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
                                        else t("Unverified · ","未通过复核 · ")+work.optString("reason"))
                                    if(paused)TextButton(onClick={
                                        update(uid){it.getJSONObject("work").put("review","queued")}
                                    }){Text(t("Resume check","继续复核"))}
                                    var show by remember(uid){mutableStateOf(false)}
                                    TextButton(onClick={show=!show}){ Text(if(show)t("Hide draft","收起草稿") else t("View draft","查看草稿")) }
                                    if(show)Text(work.optString("candidate"))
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
                    if(answer.isNotBlank() && i==messages.length()-1 && work==null){
                        val speaking=audioId==uid && (reader.state==PreviewAudio.Loading || reader.state==PreviewAudio.Reading)
                        TextButton(onClick={
                            if(speaking)reader.release() else{
                                audioId=uid
                                reader.read(host,answer,if(answer.any{it.code in 0x4e00..0x9fff})Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH)
                            }
                        },contentPadding=PaddingValues(0.dp)){
                            Text(if(speaking)t("Stop","停止") else if(reader.state==PreviewAudio.Unavailable && audioId==uid)
                                t("Offline voice unavailable · Retry","离线语音不可用 · 重试") else t("Listen","朗读"),
                                color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f),fontSize=13.sp)
                        }
                    }
                }
                if(report!=null){
                    Column(Modifier.fillMaxWidth().background(ink,RoundedCornerShape(20.dp)).padding(18.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Text(if(feedback=="good")t("★  Accepted","★  已认可") else
                            t("Project update · ","项目进展 · ")+state.optInt("round"),color=Color(0xffffd298))
                        Text(report.getString("result"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=19.sp)
                        Text(t("Next · ","接下来 · ")+report.getString("next"),color=Color.White)
                    }
                    SkillNote(t("Shared project report · ","项目共享报告 · ")+report.getString("goal"))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        listOf("good","revise").forEachIndexed{i,value->
                            OutlinedButton(onClick={change {it.put("feedback",if(feedback==value)"" else value)}}){
                                Text((if(feedback==value)"✓ " else "")+if(i==0)t("Good","好") else t("Revise","再改改"))
                            }
                        }
                        TextButton(onClick={evidence=!evidence}){Text(t("Evidence","依据"))}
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
                    Text(progress.ifBlank{t("Task running","任务进行中")},Modifier.weight(1f),fontSize=13.sp,maxLines=2)
                    TextButton(onClick={steering=!steering;note=""},enabled=!sendingSteer){
                        Text(if(steering)t("Back to chat","返回聊天") else t("Steer task","补充到任务"))
                    }
                }
            }
            if(steering)SkillNote(t("Send to the running task","发送给当前任务"))
            if(note.isNotEmpty()) SkillNote(note)
            MatsumotoComposer(input,zh,foreground.isNotEmpty(),{edit(it);note=""},{
                    Box {
                        IconButton(onClick={menu=true},modifier=Modifier.semantics {
                            contentDescription=t("Room options","对话选项")
                        }) { Text("+",color=MaterialTheme.colorScheme.onSurface,fontSize=25.sp) }
                        AnchoredMenu(expanded=menu,onDismissRequest={menu=false},paper=Color.White){
                            if(last?.has("elapsedMs")==true) DropdownMenuItem(
                                text={Text(t("Response timing","回复用时"))},onClick={
                                    menu=false
                                    note=t("First text ","首段文字 ")+last.optLong("firstMs")+" ms  ·  "+
                                        t("Full reply ","完整回复 ")+last.optLong("elapsedMs")+" ms"
                                })
                            DropdownMenuItem(text={Text(t("Project desk","工作台"))},onClick={
                                menu=false
                                host.pages.open(t("Project desk","工作台")){MatsumotoDesk(host,zh)}
                            })
                            DropdownMenuItem(text={Text(t("Heartseed","心种"))},onClick={
                                menu=false
                                host.pages.open(t("Heartseed","心种")){SeedPage(host,zh)}
                            })
                            if(messages.length()>0 && !pending) DropdownMenuItem(
                                text={Text(t("Clear conversation","清空本页对话"),color=Color(0xffa43127))},
                                onClick={menu=false;confirm=true})
                        }
                    }

            },{send()})
        }
    }
}
