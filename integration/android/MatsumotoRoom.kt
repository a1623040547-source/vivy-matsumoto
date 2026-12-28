package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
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
        val key="room."+project+"."+port.thread
        var messages by remember { mutableStateOf(JSONArray(prefs.getString(key,"[]")!!)) }
        var state by remember { mutableStateOf(store.read()) }
        var input by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf(false) }
        var evidence by remember { mutableStateOf(false) }
        val scroll=rememberScrollState()
        fun persist(list:JSONArray) {
            while(list.length()>32)list.remove(0)
            if(prefs.edit().putString(key,list.toString()).commit())messages=list
            else note=t("Could not save locally.","本机保存失败。")
        }
        fun change(block:(JSONObject)->Unit){
            runCatching{store.edit(state.optInt("revision"),block)}.onSuccess{state=it}
                .onFailure{note=t("The result changed. Check the latest card.","成果有更新，请先查看新卡片。")}
        }
        fun pending()=messages.optJSONObject(messages.length()-1)?.has("reply")==false
        LaunchedEffect(port) {
            while(port.current()){
                val latest=runCatching {store.read()}.getOrNull()?:break
                if(latest.optInt("revision")!=state.optInt("revision"))state=latest
                if(pending()){
                    val list=JSONArray(messages.toString())
                    val m=list.getJSONObject(list.length()-1)
                    val reply=port.reply(m.getInt("start"),m.getString("request"))
                    if(reply!=null){
                        m.put("reply",reply.take(4000))
                        persist(list)
                    }
                }
                delay(900)
            }
        }
        LaunchedEffect(messages){delay(100);scroll.scrollTo(scroll.maxValue)}
        val report=state.optJSONObject("report")
        val feedback=state.optString("feedback")
        Column(Modifier.fillMaxSize().imePadding(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(1f).verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    SkillIcon(host.skills.artwork(id,"icon"),"M",Modifier.size(42.dp))
                    Column(Modifier.weight(1f)){
                        Text(t("What shall we make?","今天，一起做点什么？"),fontWeight=FontWeight.Bold,fontSize=18.sp)
                        SkillNote(t("Uses this Vivy chat","通过当前 Vivy 会话推进"))
                    }
                }
                for(i in 0 until messages.length()){
                    val m=messages.getJSONObject(i)
                    Text(m.getString("input"),Modifier.align(Alignment.End).fillMaxWidth(.88f)
                        .background(Color(0xffe6f0eb),RoundedCornerShape(18.dp)).padding(14.dp),color=ink)
                    if(m.has("reply"))Text(m.getString("reply"),lineHeight=23.sp)
                    else SkillNote(if(host.skills.sessionInfo().optBoolean("running"))t("Working in Vivy…","Vivy 正在处理…")
                        else t("No reply yet. Check the chat before retrying.","尚未收到回复，请先查看会话状态。"))
                }
                if(report!=null){
                    Column(Modifier.fillMaxWidth().background(ink,RoundedCornerShape(20.dp)).padding(18.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Text(if(feedback=="good")t("★  Accepted","★  已认可") else
                            t("Project update · ","项目进展 · ")+state.optInt("round"),color=Color(0xffffd298))
                        Text(report.getString("result"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=19.sp)
                        Text(t("Next · ","接下来 · ")+report.getString("next"),color=Color.White)
                    }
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
                val options=if(report!=null)listOf("a","b","c").map{report.getString(it)} else listOf(
                    t("Show me the simplest useful version.","先看看最简单的可用版本。"),
                    t("Show me how it works, including one difficult case.","带我看看它如何应对一个难题。"),
                    t("Give me the shortest path to a result.","让我用最少的步骤得到结果。"))
                key(state.optInt("round")){
                    MatsumotoPreview(zh,options){i->change{MatsuModel.vote(it,if(it.optString("choice")=="ABC"[i].toString())"" else "ABC"[i].toString(),System.currentTimeMillis())}}
                }
                if(state.optString("choice").isNotEmpty())SkillNote(t("Selected · ","已选 · ")+state.optString("choice")+t(" · Choose again to undo"," · 再选一次即可撤回"))
                Row {
                    TextButton(onClick={host.pages.open(t("Project desk","工作台")){MatsumotoDesk(host,zh)}}){Text(t("Desk","工作台"))}
                    TextButton(onClick={host.pages.open(t("Heartseed","心种")){SeedPage(host,zh)}}){Text(t("Heartseed","心种"))}
                    if(messages.length()>0) TextButton(onClick={
                        if(confirm){persist(JSONArray());confirm=false}else confirm=true
                    }){Text(if(confirm)t("Clear room only","仅清除本页") else t("Clear","清除"))}
                }
                if(confirm)SkillNote(t("Vivy chat and project records remain.","保留 Vivy 会话与项目记录。"))
            }
            if(note.isNotEmpty()) SkillNote(note)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(value=input,onValueChange={input=it.take(1600);note=""},maxLines=4,
                    placeholder={Text(t("Tell me your goal","说说你的目标"))},modifier=Modifier.weight(1f),shape=RoundedCornerShape(22.dp))
                Button(enabled=input.isNotBlank()&&!pending(),onClick={
                    val body=input.trim()
                    val request=t("Matsumoto · inspect this project, verify independently and report evidence. ","松本 · 先查看项目，独立验证后回传依据。")+body
                    val start=port.submit(request)
                    if(start<0)note=t("Check connection, pending work and drafts in Vivy.","请先检查连接、会话任务或草稿。")
                    else{
                        persist(JSONArray(messages.toString()).put(JSONObject().put("input",body).put("request",request).put("start",start)))
                        input="";note="";confirm=false
                    }
                },colors=ButtonDefaults.buttonColors(containerColor=ink)){Text(t("Send","发送"))}
            }
        }
    }
}
