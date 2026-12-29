package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
internal fun projectLabel(target:JSONObject):String {
    val name=target.optString("projectName").ifBlank{target.optString("name")}
    val suffix=target.optString("distinguish")
    return if(suffix.isBlank())name else "$name · $suffix"
}

@Composable internal fun DataRow(icon:String,title:String,detail:String="",danger:Boolean=false,
    toggle:Boolean?=null,action:()->Unit){
    val tone=if(danger)MatsuTone.error else MatsuTone.ink
    val interaction=if(toggle==null) Modifier.clickable(role=Role.Button,onClick=action)
        else Modifier.toggleable(toggle,role=Role.Switch){action()}
    Row(Modifier.fillMaxWidth().heightIn(min=62.dp).then(interaction).padding(vertical=14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Glyph(icon,tone,Modifier.size(22.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(title,color=tone,fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.Medium)
            if(detail.isNotEmpty())Text(detail,color=MatsuTone.muted,fontSize=13.sp,lineHeight=19.sp)
        }
        if(toggle!=null) Switch(checked=toggle,onCheckedChange=null,colors=SwitchDefaults.colors(
            checkedTrackColor=MatsuTone.ink,checkedThumbColor=MatsuTone.paper,uncheckedTrackColor=MatsuTone.soft,
            uncheckedBorderColor=MatsuTone.line,uncheckedThumbColor=MatsuTone.muted))
        else if(!danger) Glyph("prev",MatsuTone.muted,Modifier.size(17.dp).rotate(180f))
    }
}

@Composable internal fun MatsuHeading(host:Main,title:String,detail:String,seed:Boolean=false){
    Column(Modifier.fillMaxWidth().padding(top=10.dp,bottom=18.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        SkillIcon(host.skills.artwork("matsumoto",if(seed)"heartseed" else "icon"),"M",Modifier.size(68.dp))
        Text(title,fontSize=21.sp,fontWeight=FontWeight.SemiBold,color=MatsuTone.ink)
        Text(detail,color=MatsuTone.muted,textAlign=TextAlign.Center,fontSize=14.sp,lineHeight=20.sp,
            modifier=Modifier.widthIn(max=280.dp))
    }
}



@Composable internal fun MatsuData(host:Main,zh:Boolean,erase:(()->Unit)?=null) {
    fun t(en:String,cn:String)=if(zh) cn else en
    val store=remember(host){MatsuStore(host)}
    var s by remember { mutableStateOf(store.collect()) }
    var show by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf("") }
    fun edit(change:(JSONObject)->Unit) {
        runCatching { store.edit(s.optInt("revision"),change) }
            .onSuccess { s=it;warning="" }.onFailure {
                warning=t("State changed. Check and try again.","记录已变化，请核对后重试。")
                runCatching{store.read()}.onSuccess{s=it}
            }
    }
    val report=s.optJSONObject("report")
    val target=remember(host){projectLabel(host.skills.target())}
    val votes=s.optJSONArray("votes")
    val enabled=s.optBoolean("enabled")
    Column(Modifier.fillMaxWidth()){
        MatsuHeading(host,t("Matsumoto","松本"),t("Preferences for $target","$target 的偏好设置"))
        HorizontalDivider(color=MatsuTone.line)
        DataRow("adjust",t("Use my choices","参考我的选择"),
            if(enabled)t("Up to 48 comparisons from the last 90 days.","仅参考近 90 天内的 48 次方案选择。")
            else if((votes?.length()?:0)>0)t("Saved choices are paused.","已保留记录，暂不使用。")
            else t("Learn from options you explicitly compare.","只根据你主动比较过的方案调整偏好。"),toggle=enabled){
            edit{
                it.put("enabled",!enabled).remove("forecast")
                if(!enabled) MatsuModel.update(it,System.currentTimeMillis())
            }
        }
        if(votes!=null && votes.length()>0) {
            TextButton(onClick={show=!show}){Text(if(show)t("Hide choices","收起记录") else t("Review choices","查看选择记录"))}
            if(show) {
                for(i in votes.length()-1 downTo 0) {
                    val v=votes.getJSONObject(i)
                    TextButton(onClick={edit{ it.getJSONArray("votes").remove(i);MatsuModel.update(it,System.currentTimeMillis()) }}) {
                        Text(android.text.format.DateFormat.getDateFormat(host).format(java.util.Date(v.optLong("at")))+"   "+v.optString("key")+t("   · Remove","   · 删除记录"))
                    }
                }
                TextButton(onClick={if(clear){edit { MatsuModel.clear(it) };clear=false}else clear=true}) {
                    Text(if(clear)t("Confirm removal","确认清空") else t("Remove all choices","清空选择记录"))
                }
            }
        }
        DataRow("save",t("Heartseed","心种"),t("Transfer preferences and checks.","迁移偏好与核验记录。")){
            host.pages.open(t("Heartseed","心种"),privateInput=true){ SeedPage(host,zh) }
        }
        if(report!=null) DataRow("file",t("Last result","最近成果"),report.getString("goal").take(72)){
            host.pages.open(t("Last result","最近成果")){
                SkillTitle(report.getString("goal"))
                Text(report.getString("result"))
                SkillNote(report.getString("evidence"))
                Text(report.getString("next"))
            }
        }
        if(erase!=null){
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color=MatsuTone.line)
            DataRow("delete",t("Start a new conversation","开始新对话"),t("Remove this chat from the screen.","清空本机松本页面上的消息。"),danger=true,action=erase)
        }
        if(s.optBoolean("allowed")) TextButton(onClick={edit{ it.put("allowed",false).remove("cycle") }}){
            Text(t("Stop follow-up access","撤销跟进授权"))
        }
        if(s.has("schedule")) SkillNote(t("Manage the separate scheduled task in Vivy chat options.","请在 Vivy 会话选项中另行管理已登记的定时任务。"))
        if(warning.isNotBlank())Text(warning,color=MatsuTone.error)
    }
}
