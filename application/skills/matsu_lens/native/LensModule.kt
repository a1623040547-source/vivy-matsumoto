package app.vivy.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.json.JSONArray
import java.security.MessageDigest

internal class LensModule:SkillModule,SkillPages {
    override val id="matsu_lens"
    override val routes=setOf("sky")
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
            Box(Modifier.fillMaxWidth().height(164.dp).background(Color(0xFF2A284C),RoundedCornerShape(20.dp))) {
                Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                    val u=size.height/32
                    fun block(x:Int,y:Int,w:Int,h:Int,c:Long) {
                        drawRect(Color(c),Offset(x*u,y*u),Size(w*u,h*u))
                    }
                    block(6,5,7,9,0xFFFFDA91)
                    block(5,7,1,5,0xFFFFDA91)
                    block(9,4,5,7,0xFF2A284C)
                    for(i in 0 until minOf(n,12)){
                        val x=15+i*7%29
                        val y=4+i*5%14
                        block(x-1,y,3,1,0xFFF8B5D9)
                        block(x,y-1,1,3,0xFFFFF4D6)
                    }
                    for(i in 0..10)block(i*4,24+i%3,4,4,0xFF8A87D5)
                }
                SkillIcon(host.skills.artwork(id,"icon"),"L",Modifier.align(Alignment.BottomEnd).padding(20.dp).size(74.dp))
            }
            SkillTitle(if(zh)"星空观测站" else "Sky observatory")
            SkillNote(if(zh)"每次比较设计改变，夜空就多一颗星。试着不回答问题，看看作品能否继续完成。" else "Changed comparisons add stars. Try skipping the question. Can the work still finish?")
            SkillNote(if(zh)"产品研判 · 先看谁要用、用完能做什么。需求还不清楚时，只试最小的一步。" else "Product discovery · Identify the audience and what they can do. Test the smallest uncertainty first.")
            TextButton(onClick={draft(if(zh)"请用 matsu_lens 的 scope 根据本项目中已确认的用途判断交付形式，区分事实和假设，给一项可执行的验收标准。只分析，不修改。" else "Use matsu_lens scope on confirmed project needs. Separate assumptions and give one test. No edits.")}) {
                Text(if(zh)"拟好选型请求" else "Draft a scope review")
            }
            if(n>0) TextButton(onClick={if(p.edit().remove(k).commit())state=JSONObject()}){Text(if(zh)"清除比较记录" else "Clear comparisons")}
            Button(onClick={draft(if(zh)"请用 matsu_lens 复验当前方案，检查跳过、纠错和无反馈时能否继续，列出实测与未知。" else "Use matsu_lens to verify skip, correction and completion without feedback. Separate observations from unknowns.")}) {
                Text(if(zh)"拟好体验检查请求" else "Draft an experience check")
            }
        }
    }
}
