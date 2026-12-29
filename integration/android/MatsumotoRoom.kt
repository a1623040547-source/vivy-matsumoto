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
        val reader=remember {PreviewReader()}
        val view=LocalView.current
        var audioId by remember { mutableStateOf("") }
        var actions by remember { mutableStateOf("") }

        val roomKey="core.room.$key"
        var room by remember(key){mutableStateOf(prefs.getString(roomKey,null)?:UUID.randomUUID().toString().also{
            check(prefs.edit().putString(roomKey,it).commit())
        })}
        val scroll=remember(room){ScrollState(prefs.getInt("anchor.$room",Int.MAX_VALUE))}
        val streams=remember(room){mutableStateMapOf<String,String>()}
        DisposableEffect(port,room){
            val observer=view.viewTreeObserver
            val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused->if(!focused) reader.release() }
            observer.addOnWindowFocusChangeListener(listener)
            onDispose {
                if(observer.isAlive)observer.removeOnWindowFocusChangeListener(listener)

                val at=if(scroll.maxValue==Int.MAX_VALUE || scroll.value>=scroll.maxValue-2)Int.MAX_VALUE else scroll.value
                prefs.edit().putInt("anchor.$room",at).apply()
                reader.release()
            }
        }

        var follow by remember(room){mutableStateOf(true)}
        var lastEnd by remember(room){mutableIntStateOf(Int.MAX_VALUE)}
        LaunchedEffect(scroll){
            snapshotFlow{Triple(scroll.value,scroll.maxValue,scroll.isScrollInProgress)}.collect{(pos,end,moving)->
                if(end!=Int.MAX_VALUE){
                    if(moving || lastEnd==Int.MAX_VALUE)follow=pos>=end-2
                    if(end!=lastEnd && follow && !moving)scroll.scrollTo(end)
                    lastEnd=end
                }
            }
        }
        fun pending(row:JSONObject)=row.optString("core") in setOf("queued","active","retry")
        fun persist(list:JSONArray,clearDraft:Boolean=false):Boolean{
            while(list.length()>64){
                if(pending(list.getJSONObject(0)))return false
                list.remove(0)
            }
            val e=prefs.edit().putString(key,list.toString())
            if(clearDraft)e.remove(draftKey)
            if(!e.commit()){note=t("Could not save locally.","本机保存失败。");return false}
            messages=list
            if(clearDraft)input=""
            return true
        }
        fun update(uid:String,change:(JSONObject)->Unit):Boolean {
            if(!port.current())return false
            val list=JSONArray(messages.toString())
            val row=(0 until list.length()).map{list.getJSONObject(it)}.singleOrNull{it.optString("uid")==uid}?:return false
            change(row)
            return persist(list)
        }
        fun send(){
            val body=input.trim()
            if(body.isBlank() || !port.current())return
            if(!port.conversation.connected()){note=t("Reconnect in Vivy. Your draft is saved.","连接暂时不可用，草稿已保留。");return}
            val row=JSONObject().put("uid",UUID.randomUUID().toString()).put("core","queued").put("input",body)
            if(!persist(JSONArray(messages.toString()).put(row),true))return
            reader.release();actions="";note="";follow=true
        }
        fun next()=(0 until messages.length()).map{messages.getJSONObject(it)}.firstOrNull(::pending)
        val hasPending=next()!=null
        LaunchedEffect(port,room){
            snapshotFlow{next()?.getString("uid")}.collect{uid->
                if(uid==null)return@collect
                var faults=0
                while(port.current()){
                    val row=next()?.takeIf{it.getString("uid")==uid}?:break
                    if(!view.isShown || !port.conversation.connected()){delay(600);continue}
                    val goal=row.getString("input")
                    try{
                        val previous=row.optString("job")
                        val phase=row.getString("core")
                        val reply=if(phase=="active")port.agentTurn(room,uid)
                            else {
                                val hint=runCatching{MatsumotoDialogue.style(store.read().also{MatsuModel.update(it,System.currentTimeMillis())})}.getOrDefault("")
                                val prior=(0 until messages.length()).map{messages.getJSONObject(it)}.takeWhile{it.optString("uid")!=uid}.lastOrNull()
                                port.sendAgent(room,uid,goal,MatsumotoDialogue.guidance(hint,prior),if(phase=="retry")previous else "")
                            }
                        if(reply==null && phase!="active"){delay(450);continue}
                        val receipt=checkNotNull(reply)
                        val state=MatsumotoDialogue.validate(row,receipt)
                        val text=receipt.optString("text")
                        if(state=="active"){
                            streams[uid]=receipt.optString("stream").ifBlank{receipt.optString("comment")}
                        }else streams.remove(uid)
                        if(previous.isBlank() || phase!="active" || state!="active"){
                            check(update(uid){
                                it.put("thread",receipt.getString("thread")).put("job",receipt.getString("job")).put("core",state)
                                if(text.isNotBlank())it.put("reply",text)
                            })
                        }
                        if(state!="active")break
                        faults=0
                    }catch(c:CancellationException){throw c}
                    catch(e:Exception){
                        if(!port.current())break
                        if(++faults>=3){update(uid){it.put("core","interrupted")};break}
                    }
                    delay(if(faults>0)1200 else 350)
                }
            }
        }
        fun details(){
            focus.clearFocus()
            host.pages.open(t("Conversation & privacy","会话与隐私")){page->
                MatsuData(host,zh)
                if(messages.length()>0 && !hasPending)TextButton(onClick={page.dismiss();confirm=true}){
                    Text(t("Clear conversation","清空本页对话"),color=MatsuTone.error)
                }
            }
        }
        Column(Modifier.fillMaxSize().background(MatsuTone.paper).imePadding(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(12.dp)){
                if(messages.length()==0){
                    Spacer(Modifier.height(88.dp))
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){IconButton(onClick=::details,modifier=Modifier.size(72.dp)){ SkillIcon(icon,"M",Modifier.size(64.dp)) }}
                }
                if(confirm) AlertDialog(onDismissRequest={confirm=false},containerColor=Color.White,
                    title={Text(t("Clear this conversation?","清空本页对话？"))},
                    text={Text(t("Only these messages will be removed. Your choices, files and Vivy chats stay.","只删除这里的消息。方案选择、文件和 Vivy 会话都会保留。"))},

                    confirmButton={TextButton(onClick={
                        val fresh=UUID.randomUUID().toString()
                        if(prefs.edit().putString(roomKey,fresh).putString(key,"[]").commit()){
                            reader.release();messages=JSONArray();room=fresh
                        }
                        confirm=false
                    }){
                        Text(t("Clear","清空"),color=MatsuTone.error)}},
                    dismissButton={TextButton(onClick={confirm=false}){Text(t("Cancel","取消"),color=ink)}})
                for(i in 0 until messages.length()){
                    val m=messages.getJSONObject(i)
                    SelectionContainer(Modifier.align(Alignment.End).padding(start=36.dp).widthIn(max=310.dp)) {
                        Text(m.getString("input"),Modifier
                        .background(MatsuTone.soft,RoundedCornerShape(19.dp,19.dp,5.dp,19.dp)).padding(horizontal=14.dp,vertical=9.dp),color=ink,fontSize=16.sp,lineHeight=23.sp)
                    }
                    val uid=m.optString("uid")

                    val live=pending(m)
                    val answer=m.optString("reply").ifBlank{m.optJSONObject("work")?.optString("reply").orEmpty()}
                    val shown=if(live)streams[uid].orEmpty() else answer
                    val interactive=!live && parseItems(answer).any{it.kind!="text"}
                    if(interactive)key(uid){
                        MatsumotoArtifact(answer,m.optJSONObject("events"),zh || m.optString("input").any{it.code in 0x4e00..0x9fff}){field,value->
                            update(uid){row->row.put("events",(row.optJSONObject("events")?:JSONObject()).put(field,value))}
                        }
                    }
                    if(live || shown.isNotBlank() && !interactive){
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

                        if(actions==uid && live && m.has("job"))TextButton(onClick={port.stopAgent(room,uid,m.getString("job"));actions=""}){
                            Text(t("Stop this reply","停止这次回复"))
                        }
                    }
                    if(m.optString("core")=="interrupted"){
                        TextButton(onClick={update(uid){it.put("core",if(it.has("job"))"retry" else "queued")}}){
                            Text(t("Continue from here","从这里继续"))
                        }
                    }
                    val readable=if(live)"" else answer
                    if(readable.isNotBlank() && (actions==uid || audioId==uid && reader.state!=PreviewAudio.Idle)){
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
                            }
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
