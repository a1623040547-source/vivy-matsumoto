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
import java.security.MessageDigest

internal class ProofModule:SkillModule,SkillPages {
    override val id="matsu_proof"
    override val routes=setOf("harbor")
    override val actions=setOf("fingerprint_file","readback")
    private fun key(host:Main)=host.skills.target().getString("id")
    override fun execute(guide:SkillGuide,request:JSONObject) {
        if(!guide.current())return
        val host=guide.host
        val path=request.optString("path")
        if(request.optString("action") !in actions || path.isBlank() || path.length>240 ||
            path.startsWith("/") || ".." in path) return guide.fail("invalid")
        val snapshot=runCatching{host.skills.workspace.pin()}.getOrNull() ?: return guide.fail("unavailable")
        kotlin.concurrent.thread(name="Proof") {
            val digest=runCatching {
                val bytes=requireNotNull(snapshot.files()[path])
                val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
                val check=if(request.optString("action")=="readback")Readback.inspect(bytes,request,hash) else JSONObject()
                check.put("revision",snapshot.revision).put("sha256",hash).put("bytes",bytes.size)
            }.getOrNull()
            host.runOnUiThread {
                if(guide.current()) {
                    if(!snapshot.current()) guide.fail("stale")
                    else if(digest==null) guide.fail("missing")
                    else if(request.optString("action")=="readback")guide.finish(JSONObject().put("ok",true).put("data",digest))
                    else runCatching {
                        val p=SkillUserSpace(host,id).data
                        val k=key(host)
                        val state=JSONObject(p.getString(k,"{}") ?: "{}")
                        val h=digest.getString("sha256")
                        if(state.optString("last")!=h) {
                            state.put("last",h).put("count",state.optInt("count")+1)
                            check(p.edit().putString(k,state.toString()).commit())
                        }
                        guide.finish(JSONObject().put("ok",true).put("data",digest))
                    }.onFailure { guide.fail("unavailable") }
                }
            }
        }
    }
    @Composable override fun Page(host:Main,route:String,zh:Boolean,open:(String)->Unit) {
        val p=SkillUserSpace(host,id).data
        val k=key(host)
        var state by remember(k){mutableStateOf(JSONObject(p.getString(k,"{}") ?: "{}"))}
        val n=state.optInt("count")
        val draft=remember{host.skills.workspace.chatDraft()}
        Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().height(164.dp).background(Color(0xFF153849),RoundedCornerShape(20.dp))) {
                Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                    val u=size.height/32
                    fun block(x:Int,y:Int,w:Int,h:Int,c:Long) {
                        drawRect(Color(c),Offset(x*u,y*u),Size(w*u,h*u))
                    }
                    block(7,13,8,15,0xFFFFEDC5)
                    block(7,18,8,4,0xFFF88764)
                    block(6,11,10,2,0xFFF88764)
                    block(8,7,6,4,if(n>0)0xFFFFD679 else 0xFF7296A8)
                    block(7,6,8,1,0xFFF88764)
                    block(9,4,4,2,0xFFF88764)
                    block(5,27,13,2,0xFF68ACB8)
                    for(i in 0 until minOf(12,n))block(17+i*2,8+i%3,1,1,0xFFFFD679)
                    for(i in 0..6)block(i*7,30-i%2,5,1,0xFF68ACB8)
                }
                SkillIcon(host.skills.artwork(id,"icon"),"P",Modifier.align(Alignment.BottomEnd).padding(20.dp).size(74.dp))
            }
            SkillTitle(if(zh)"潮汐灯塔" else "Tide lighthouse")
            SkillNote(if(zh)"每次文件指纹变化，灯塔会多一束光。指纹只确认内容，不代表测试通过。" else "A changed fingerprint adds light. A hash identifies bytes, never a passing test.")
            SkillNote(if(zh)"内容回读 · 对照要求，确认新版本保留了必要内容，删掉了过时说法。还要从实际入口检查能否使用。" else "Check required and retired details against the actual revision. Test the entry point separately.")
            TextButton(onClick={draft(if(zh)"对当前项目已授权的非敏感文本成品用 matsu_proof 的 readback 检查应保留和已废弃的细节，再独立复述读者下一步。说明未测项，不修改文件。" else "Use matsu_proof readback on the authorized non-sensitive text deliverable. Check retained and removed details, retell the reader action and disclose limits. No file edits.")}){
                Text(if(zh)"拟好内容回读请求" else "Draft a content check")
            }
            if(n>0) {
                Text("SHA-256  ·  "+state.optString("last").take(16)+"…")
                TextButton(onClick={if(p.edit().remove(k).commit())state=JSONObject()}){Text(if(zh)"清除指纹" else "Clear fingerprint")}
            }
            Button(onClick={draft(if(zh)"请用 matsu_proof 核对本工程交付文件，记下摘要，独立重走使用入口并检查失败路径。" else "Use matsu_proof on the project deliverable. Save its digest and independently test the entry point and a failure case.")}) {
                Text(if(zh)"拟好复验请求" else "Draft a verification request")
            }
        }
    }
}
