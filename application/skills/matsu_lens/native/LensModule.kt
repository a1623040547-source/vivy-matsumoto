package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.json.JSONArray
import java.security.MessageDigest

internal class LensModule:SkillModule,SkillPages {
    override val id="matsu_lens"
    override val routes=setOf("discovery")
    override val actions=setOf("compare","scope")
    private fun key(host:Main)=host.skills.target().getString("id")
    override fun execute(guide:SkillGuide,request:JSONObject) {
        if(!guide.current())return
        if(request.optString("action")=="scope"){
            val plan=runCatching{Discovery.plan(request)}.getOrNull()
            if(plan==null)guide.fail("invalid") else guide.finish(JSONObject().put("ok",true).put("data",plan))
            return
        }
        val data=runCatching {
            require(request.getString("action")=="compare")
            val labels=listOf("a","b","c").map{(request.get(it) as String).trim().lowercase()}
            require(labels.all{it.length in 1..160})
            val issues=JSONArray()
            if(labels.distinct().size<3)issues.put("overlap")
            if(labels.any{it.length>40})issues.put("long_label")
            val flags=listOf("skip","undo","continues").map {
                val value=request.getBoolean(it)
                if(!value)issues.put(it)
                value
            }
            val bytes=JSONArray(labels+flags).toString().toByteArray()
            val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
            val p=SkillUserSpace(guide.host,id).data
            val k=key(guide.host)
            val state=JSONObject(p.getString(k,"{}") ?: "{}")
            if(state.optString("last")!=digest) {
                state.put("last",digest).put("count",state.optInt("count")+1)
                check(p.edit().putString(k,state.toString()).commit())
            }
            JSONObject().put("issues",issues).put("basis","labels_and_supplied_flags")
        }.getOrNull()
        if(data==null)guide.fail("invalid") else guide.finish(JSONObject().put("ok",true).put("data",data))
    }
    @Composable override fun Page(host:Main,route:String,zh:Boolean,open:(String)->Unit) {
        val p=SkillUserSpace(host,id).data
        val k=key(host)
        var state by remember(k){mutableStateOf(JSONObject(p.getString(k,"{}") ?: "{}"))}
        val n=state.optInt("count")
        val draft=remember{host.skills.workspace.chatDraft()}
        Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                SkillIcon(host.skills.artwork(id,"icon"),"P",Modifier.size(44.dp))
                SkillTitle(if(zh)"产品研判" else "Product discovery")
            }
            SkillNote(if(zh)"先看使用者要完成什么，选成本最低的验证方式。再检查方案是否容易区分，跳过反馈能否继续。" else "Choose the smallest test of the actual need. Check distinct options and whether work continues without feedback.")
            TextButton(onClick={draft(if(zh)"请用 matsu_lens 的 scope 根据本项目中已确认的用途判断交付形式，区分事实和假设，给一项可执行的验收标准。只分析，不修改。" else "Use matsu_lens scope on confirmed project needs. Separate assumptions and give one test. No edits.")}) {
                Text(if(zh)"拟好选型请求" else "Draft a scope review")
            }
            if(n>0) SkillNote(if(zh)"方案比较变更记录 · $n" else "Recorded changes · $n")
            if(n>0) TextButton(onClick={if(p.edit().remove(k).commit())state=JSONObject()}){Text(if(zh)"清除比较记录" else "Clear comparisons")}
            Button(onClick={draft(if(zh)"请用 matsu_lens 复验当前方案，检查跳过、纠错和无反馈时能否继续，列出实测与未知。" else "Use matsu_lens to verify skip, correction and completion without feedback. Separate observations from unknowns.")}) {
                Text(if(zh)"拟好体验检查请求" else "Draft an experience check")
            }
        }
    }
}
