package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.security.MessageDigest

internal class ProofModule:SkillModule,SkillPages {
    override val id="matsu_proof"
    override val routes=setOf("delivery")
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
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                SkillIcon(host.skills.artwork(id,"icon"),"D",Modifier.size(44.dp))
                SkillTitle(if(zh)"交付验收" else "Delivery review")
            }
            SkillNote(if(zh)"对照原始要求回读文件，找出遗漏和过时内容。指纹只能识别版本，功能还要实际试用。" else "Check the final file for omissions and retired details. A fingerprint identifies a revision. Test behavior separately.")
            TextButton(onClick={draft(if(zh)"对当前项目已授权的非敏感文本成品用 matsu_proof 的 readback 检查应保留和已废弃的细节，再独立复述读者下一步。说明未测项，不修改文件。" else "Use matsu_proof readback on the authorized non-sensitive text deliverable. Check retained and removed details, retell the reader action and disclose limits. No file edits.")}){
                Text(if(zh)"拟好内容回读请求" else "Draft a content check")
            }
            if(n>0) SkillNote(if(zh)"指纹变更记录 · $n" else "Recorded changes · $n")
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
