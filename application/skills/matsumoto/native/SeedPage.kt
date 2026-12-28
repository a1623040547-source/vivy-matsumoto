package app.vivy.android

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable internal fun SeedPage(host:Main,zh:Boolean) {
    fun t(en:String,cn:String)=if(zh) cn else en
    val store=remember{MatsuStore(host)}
    val target=remember{host.skills.target()}
    val k=target.getString("id")
    val proof=remember{SkillUserSpace(host,"matsu_proof").data}
    val lens=remember{SkillUserSpace(host,"matsu_lens").data}
    val scope=rememberCoroutineScope()
    var pass by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var incoming by remember{mutableStateOf<JSONObject?>(null)}
    var before by remember{mutableStateOf("")}
    fun stamp()=listOf(store.read().optInt("revision"),proof.getString(k,""),lens.getString(k,"")).joinToString("|")
    fun runJob(block:suspend ()->Unit) {
        busy=true
        scope.launch {
            try { block() }
            catch(_:Exception){message=t("Could not verify. Check local storage, the file and passphrase.","未能核实，请检查本机位置、口令和文件。")}
            finally {pass="";busy=false}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null)runJob {
            val s=store.read()
            MatsuModel.prune(s,System.currentTimeMillis())
            SeedTransport.save(host,uri,s,JSONObject(proof.getString(k,"{}") ?: "{}"),JSONObject(lens.getString(k,"{}") ?: "{}"),pass)
            message=t("Saved and verified on this device.","已保存并回读核对。")
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)runJob {
            before=stamp()
            incoming=SeedTransport.load(host,uri,pass)
            message=t("File checked. The sender is unverified.","格式校验通过，发送者身份未验证。")
        }
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        SkillIcon(host.skills.artwork("matsumoto","heartseed"),"♥",Modifier.size(64.dp))
        SkillTitle(t("Heartseed","心种"))
        Text(t("Project · ","当前工程 · ")+target.getString("path"))
        SkillNote(t("Carries choices, dates, last reaction, round, method and both companions’ counts and last hashes. No source, chat, credentials or permissions. Only local Downloads or device storage.","携带选款、日期、上次反馈、轮次、方法版本和两位伙伴的计数与末次指纹。不含源码、对话、凭据或权限。仅限本机下载或设备存储。"))
        if(incoming==null) {
            OutlinedTextField(value=pass,onValueChange={if(it.length<=128)pass=it},singleLine=true,enabled=!busy,
                label={Text(t("Passphrase (optional)","口令（可选）"))},visualTransformation=PasswordVisualTransformation())
            SkillNote(if(pass.isBlank())t("No encryption. Anyone with the file can read it.","未加密。获得文件的人均可读取。")
                else t("Keep the passphrase. Lost keys cannot be recovered.","请保管口令，丢失后无法恢复。"))
            Button(enabled=!busy && (pass.isEmpty() || pass.isNotBlank() && pass.length>=8),
                onClick={message="";save.launch("Matsumoto.heartseed")}){Text(t("Save locally","保存到本机"))}
            OutlinedButton(enabled=!busy,onClick={message="";load.launch(arrayOf("*/*"))}){Text(t("Inspect a file","检查文件"))}
            if(pass.isNotEmpty() && pass.length<8)SkillNote(t("Use at least 8 characters to export.","导出口令至少 8 个字符。"))
        } else {
            val packet=requireNotNull(incoming)
            val data=packet.getJSONObject("state")
            Text("V1 · "+data.getJSONArray("votes").length()+t(" choices"," 次选择")+
                if(packet.getBoolean("encrypted"))t(" · encrypted"," · 已加密") else t(" · plain"," · 明文"))
            SkillNote(t("Only restore a trusted source. Replaces this project’s Matsumoto history and companion references. The old report is removed. Learning stays off. No tasks are restored. Revoke any ongoing follow-up first.","仅恢复可信来源。替换当前工程的松本历史和伙伴引用，移除原回报。学习保持关闭，不恢复调度。请先撤回已有跟进。"))
            Button(enabled=!busy,onClick={runJob{
                check(before==stamp())
                val old=store.read()
                check(!old.optBoolean("allowed"))
                MatsuModel.prune(data,System.currentTimeMillis())
                val p=proof.getString(k,null)
                val l=lens.getString(k,null)
                try {
                    check(proof.edit().putString(k,packet.getJSONObject("proof").toString()).commit())
                    check(lens.edit().putString(k,packet.getJSONObject("lens").toString()).commit())
                    store.edit(old.optInt("revision")){s->
                        s.keys().asSequence().toList().forEach{s.remove(it)}
                        data.keys().forEach{s.put(it,data.get(it))}
                        s.put("enabled",false).put("restored",true)
                    }
                    incoming=null
                    message=t("Restored locally. Review choices before resuming.","已恢复。继续前请检查选择。")
                } catch(e:Exception) {
                    proof.edit().putString(k,p).commit()
                    lens.edit().putString(k,l).commit()
                    throw e
                }
            }}){Text(t("Trust source and replace here","信任来源并替换当前记录"))}
            TextButton(enabled=!busy,onClick={incoming=null;message=""}){Text(t("Cancel","取消"))}
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message)
    }
}
