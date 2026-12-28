package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable internal fun MatsuData(host:Main,zh:Boolean) {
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
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(report!=null) {
            TextButton(onClick={host.pages.open(t("Last result","最近成果")){
                SkillTitle(report.getString("goal"))
                Text(report.getString("result"))
                SkillNote(report.getString("evidence"))
                Text(report.getString("next"))
            }}){Text(t("Last result","最近成果"))}
        }
        TextButton(onClick={host.pages.open(t("Heartseed","心种"),privateInput=true){ SeedPage(host,zh) }}){
            Text(t("Heartseed · Save or restore","心种 · 保存与恢复"))
        }
        HorizontalDivider()
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(t("Remember my choices here","在这里记住我的选择"),Modifier.weight(1f))
            Switch(checked=s.optBoolean("enabled"),onCheckedChange={on->edit{
                it.put("enabled",on).remove("forecast")
                if(on) MatsuModel.update(it,System.currentTimeMillis())
            }})
        }
        SkillNote(if(s.optBoolean("enabled"))t("Only explicit comparisons, up to 48 in 90 days.","只参考你主动选过的方案，最多保留 90 天、48 次。")
            else t("Past choices are kept but won’t be used.","已暂停使用，原有的选择记录会保留。"))
        val votes=s.optJSONArray("votes")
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
        if(s.optBoolean("allowed")) TextButton(onClick={edit{ it.put("allowed",false).remove("cycle") }}){
            Text(t("Stop follow-up access","撤销跟进授权"))
        }
        if(s.has("schedule")) SkillNote(t("Manage the separate scheduled task in Vivy chat options.","请在 Vivy 会话选项中另行管理已登记的定时任务。"))
        if(warning.isNotBlank())Text(warning,color=MatsuTone.error)
    }
}
