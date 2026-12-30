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

internal class LensModule:RoomActionSource,SkillPages {
    override fun entryAction()=Discovery.entryAction()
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
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            SkillNote(if(zh)"有多个可尝试的方案时，你可以在松本的回复里直接比较。" else "When alternatives are available, compare them in Matsumoto’s reply.")
            if(n>0)TextButton(onClick={if(p.edit().remove(k).commit())state=JSONObject()}){Text(if(zh)"清除比较记录" else "Clear comparison history")}
        }
    }
}
