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
    override val actions=setOf("fingerprint_file","readback","quantity")
    // Only imported summaries share the project commit. Standalone installations
    // and projects with no imported summary keep their original storage.
    private fun record(host:Main):Pair<android.content.SharedPreferences,String>{
        val project=host.skills.target().getString("id")
        val shared=SkillUserSpace(host,"matsumoto").data
        val key="review.$id.$project"
        return if(shared.contains(key))shared to key else SkillUserSpace(host,id).data to project
    }
    override fun execute(guide:SkillGuide,request:JSONObject) {
        if(!guide.current())return
        if(request.optString("action")=="quantity" && !request.has("path")){
            runCatching{Quantity.check(request)}
                .onSuccess{guide.finish(JSONObject().put("ok",true).put("data",it))}
                .onFailure{guide.fail("supply_count_cap_and_total_or_mean_or_source_path")}
            return
        }
        val host=guide.host
        val path=request.optString("path")
        if(request.optString("action") !in actions || path.isBlank() || path.length>240 ||
            path.startsWith("/") || ".." in path) return guide.fail("invalid")
        val snapshot=runCatching{host.skills.workspace.pin()}.getOrNull() ?: return guide.fail("unavailable")
        kotlin.concurrent.thread(name="Proof") {
            var failure="missing"
            val digest=runCatching {
                val bytes=requireNotNull(snapshot.files()[path])
                failure=if(request.optString("action")=="quantity")"invalid_quantity_file" else "invalid_content"
                if(request.optString("action")=="quantity")
                    return@runCatching Quantity.fromFile(request,bytes)
                        .put("revision",snapshot.revision).put("bytes",bytes.size)
                val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
                val check=when(request.getString("action")){
                    "readback" -> Readback.inspect(bytes,request,hash)
                    else -> JSONObject()
                }
                check.put("revision",snapshot.revision).put("sha256",hash).put("bytes",bytes.size)
            }.getOrNull()
            host.runOnUiThread {
                if(guide.current()) {
                    if(!snapshot.current()) guide.fail("stale")
                    else if(digest==null) guide.fail(failure)
                    else if(request.optString("action")!="fingerprint_file")guide.finish(JSONObject().put("ok",true).put("data",digest))
                    else runCatching {
                        val (p,k)=record(host)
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
        val (p,k)=record(host)
        var state by remember(k){mutableStateOf(JSONObject(p.getString(k,"{}") ?: "{}"))}
        val n=state.optInt("count")
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(n==0) SkillNote(if(zh)"这里还没有核验过的文件。" else "No files checked here yet.")
            else {
                Text(if(zh)"上次核验的文件指纹" else "Last file fingerprint")
                Text(state.optString("last"))
                TextButton(onClick={if(record(host)==(p to k)){
                    val project=host.skills.target().getString("id")
                    val cleared=k==project || SkillUserSpace(host,id).data.edit().remove(project).commit()
                    if(cleared && p.edit().remove(k).commit())state=JSONObject()
                }}){Text(if(zh)"清除指纹" else "Clear fingerprint")}
            }
        }
    }
}
