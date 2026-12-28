package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import org.json.JSONObject
import java.util.UUID

@Composable internal fun MatsumotoDesk(host:Main,zh:Boolean) {
    fun t(en:String,cn:String)=if(zh) cn else en
    val store=remember(host){MatsuStore(host)}
    val draft=remember(host){host.skills.workspace.chatDraft()}
    var s by remember { mutableStateOf(store.collect()) }
    var show by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf("") }
    val ink=MatsuTone.ink
    var compare by remember(s.optInt("round")){ mutableStateOf(false) }
    fun edit(change:(JSONObject)->Unit) {
        runCatching { store.edit(s.optInt("revision"),change) }
            .onSuccess { s=it;warning="" }.onFailure {
                warning=t("State changed. Check and try again.","记录已变化，请核对后重试。")
                runCatching{store.read()}.onSuccess{s=it}
            }
    }
    LaunchedEffect(store) {
        var ticks=0
        while(true) {
            delay(3000)
            val now=runCatching { if(++ticks%20==0) store.collect() else store.read() }.getOrNull() ?: break
            if(now.optInt("revision")!=s.optInt("revision")) s=now
        }
    }
    val report=s.optJSONObject("report")
    val model=if(s.optBoolean("enabled"))s.optJSONObject("model") else null
    val styles=listOf(t("Simple","简明"),t("Thorough","周全"),t("Efficient","省时"))
    val initial=listOf(t("Start with the essentials","先完成最小可用版本"),t("Check edge cases first","先排查容易遗漏的情况"),t("Reduce repeated steps","先减少重复操作"))
    val pick=s.optString("choice")
    val feedback=s.optString("feedback")
    val owner=s.optString("owner")==host.thread
    val active=s.optBoolean("allowed")
    val schedule=s.optInt("schedule",-1)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical=8.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(if(report==null)t("YOUR PROJECT","当前工程") else t("ROUND ","第 ")+s.optInt("round")+t(""," 轮"),color=MatsuTone.muted,fontSize=13.sp)
            Text(report?.optString("goal") ?: t("Start in chat","从聊天开始"),
                color=ink,fontWeight=FontWeight.Bold,fontSize=23.sp,lineHeight=30.sp)
            Text(report?.optString("result") ?: t("Describe one goal in chat. Come back for the result and its evidence.","在聊天里说出一个目标，在这里查看成果和依据。"),color=ink)
            if(report!=null) Text(t("Next · ","下一步 · ")+report.optString("next"),color=MatsuTone.muted)
        }
        if(report!=null) {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("good","revise").forEachIndexed { i,value ->
                    OutlinedButton(onClick={edit{it.put("feedback",if(feedback==value) "" else value)}},modifier=Modifier.weight(1f)) {
                        Text((if(feedback==value)"✓ " else "")+if(i==0)t("Looks good","好，就这样") else t("Revise","再改改"))
                    }
                }
            }
            Text(t("Agent’s evidence","Agent 提交的依据"),fontWeight=FontWeight.Bold)
            SkillNote(report.getString("evidence"))
            SkillNote(t("Project revision · ","工程版本 · ")+s.optString("sourceRevision").take(16))
        }
        TextButton(onClick={compare=!compare}) {
            Text(if(compare)t("Hide options","收起方案") else t("Compare directions","比较方案"),color=ink)
        }
        val hint=model?.optString("hint").orEmpty()
        if(compare){
        listOf("A","B","C").sortedBy { if(it==hint) 0 else 1 }.forEach { key ->
            val i=key[0]-'A'
            val selected=pick==key
            Row(Modifier.fillMaxWidth().background(if(selected)MatsuTone.line else MatsuTone.soft,RoundedCornerShape(15.dp))
                .clickable { edit { MatsuModel.vote(it,if(selected) "" else key,System.currentTimeMillis()) } }.padding(14.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(if(selected)"✓" else key,color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(styles[i],color=ink,fontWeight=FontWeight.SemiBold)
                    Text(report?.optString(key.lowercase()) ?: initial[i],color=ink)
                }
            }
        }
        if(pick.isNotEmpty()) SkillNote(t("Tap again to undo. This choice is available to this project’s Agent.","再点一次撤回。当前工程的 Agent 可读取这次选择。"))
        }
        Button(onClick={
            draft(t("Use Matsumoto for this project. Read workflow and inspect. Check the actual result independently and return evidence via report. My goal → ",
                "请用松本推进当前工程，读 workflow 和 inspect，独立核验后用 report 回传成果与依据。我的目标是")+
                (report?.optString("goal") ?: "")+when(feedback){"revise"->t(" · revise"," · 请改进");else->""})
        },modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)) {
            Text(t("Continue in chat draft","带入聊天草稿"))
        }
        if(warning.isNotEmpty()) Text(warning,color=MaterialTheme.colorScheme.error)
        TextButton(onClick={show=!show}){ Text(t("Preferences & background tasks","偏好与后台任务")+if(show)"  −" else "  ＋") }
        if(show) {
            SkillNote(t("Learn from explicit A/B/C choices in this project only. The Agent can see the estimate. Up to 48 rounds, 90 days. Off pauses use. Clear removes history, not this round.","只从本工程明确选款学习，Agent 可见倾向摘要。最多 48 轮、90 天。关闭后暂停使用，清空不改变本轮选择。"))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(t("Remember choices","记住选择"),Modifier.weight(1f))
                Switch(checked=s.optBoolean("enabled"),onCheckedChange={on->edit{
                    it.put("enabled",on).remove("forecast")
                    if(on) MatsuModel.update(it,System.currentTimeMillis())
                }})
            }
            if(model!=null) {
                SkillNote(t("Choices ","选择 ")+model.optInt("count")+"  ·  "+(if(hint.isEmpty())t("Uncertain","暂不判断") else t("Estimate ","倾向 ")+hint)+
                    t("  ·  Matches ","  ·  预测一致 ")+model.optInt("hits")+"/"+model.optInt("trials"))
                val votes=s.optJSONArray("votes")
                if(votes!=null) for(i in votes.length()-1 downTo maxOf(0,votes.length()-4)) {
                    val v=votes.getJSONObject(i)
                    TextButton(onClick={edit{ it.getJSONArray("votes").remove(i);MatsuModel.update(it,System.currentTimeMillis()) }}) {
                        Text(t("Round ","轮次 ")+v.optInt("round")+"   "+v.optString("key")+t("   · Remove","   · 删除记录"))
                    }
                }
            }
            TextButton(onClick={if(clear){edit { MatsuModel.clear(it) };clear=false}else clear=true}) {
                Text(if(clear)t("Confirm clear","确认清空") else t("Clear history","清空偏好历史"))
            }
            SkillNote(t("Hourly follow-up requires sending a chat request and allowing background use. Uses model quota. Manage or delete the task in Chat options. Android may defer it.","每小时跟进需发送聊天请求、允许连接后台使用，会消耗模型额度。会话选项可管理或删除，系统可能延迟。"))
            if(active) SkillNote(if(!owner)t("Manage in the original chat.","请回原会话管理。") else if(schedule<0)t("Awaiting confirmation in chat","待聊天确认") else t("Last schedule ID ","上次登记编号 ")+schedule)
            if(!active || owner) OutlinedButton(onClick={
                if(active) {
                    edit { it.put("allowed",false).remove("cycle");it.remove("schedule") }
                    if(schedule>=0 && !s.optBoolean("allowed")) draft(t("Delete only the Matsumoto schedule after checking its ID and cycle ","请核对并仅删除松本定时任务，编号与标记 ")+schedule)
                } else {
                    edit{it.put("allowed",true).put("owner",host.thread).put("cycle",UUID.randomUUID().toString())}
                    if(s.optBoolean("allowed")) draft(t("Use matsumoto.recurring once to schedule hourly progress in this project. Report the schedule ID.","请用 matsumoto.recurring 为本工程登记每小时跟进，回报定时任务编号。"))
                }
            }) { Text(if(active)t("Revoke and prepare removal","撤回并拟好移除请求") else t("Prepare hourly request","拟好每小时跟进请求")) }
        }
    }
}
