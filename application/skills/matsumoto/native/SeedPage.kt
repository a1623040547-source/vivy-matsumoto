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
    var mode by remember { mutableStateOf("") }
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
        if(mode.isEmpty()){
            MatsuHeading(host,t("Move to another device","换一台设备"),
                t("Take choices and checks with you. Chats and project files stay here.","带走选择与核验记录。对话和工程文件留在原处。"),true)
            HorizontalDivider(color=MatsuTone.line)
            DataRow("save",t("Save a copy","保存副本"),t("Choose a location and optional passphrase.","选择保存位置，可设置口令。")){mode="save"}
            DataRow("folder",t("Restore from a file","从文件恢复"),t("Review the contents before replacing data.","先核对内容，再决定是否替换。")){mode="load"}
            return@Column
        }
        SkillTitle(if(mode=="save")t("Save a copy","保存副本") else t("Restore from a file","从文件恢复"))
        SkillNote(projectLabel(target))
        if(incoming==null) {
            SkillNote(if(mode=="save")t("Includes choices, dates, feedback, method versions, counts and fingerprints.","包含选择、日期、反馈、方法版本、计数和文件指纹。") else t("For encrypted files enter the passphrase first.","如文件已加密，请先填写口令。"))
            OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=pass,onValueChange={if(it.length<=128)pass=it},singleLine=true,enabled=!busy,
                label={Text(t("Passphrase (optional)","口令（可选）"))},visualTransformation=PasswordVisualTransformation())
            if(mode=="save") {
            SkillNote(if(pass.isBlank())t("No encryption. Anyone with the file can read it.","未加密。获得文件的人均可读取。")
                else t("Keep the passphrase. Lost keys cannot be recovered.","请保管口令，丢失后无法恢复。"))
            Button(modifier=Modifier.fillMaxWidth(),enabled=!busy && (pass.isEmpty() || pass.isNotBlank() && pass.length>=8),
                onClick={message="";save.launch("Matsumoto.heartseed")}){Text(t("Save locally","保存到本机"))}
            } else OutlinedButton(modifier=Modifier.fillMaxWidth(),enabled=!busy,onClick={message="";load.launch(arrayOf("*/*"))}){Text(t("Inspect a file","检查文件"))}
            TextButton(modifier=Modifier.fillMaxWidth(),enabled=!busy,onClick={mode="";message="";pass=""}){Text(t("Cancel","取消"))}
            if(mode=="save" && pass.isNotEmpty() && pass.length<8)SkillNote(t("Use at least 8 characters to export.","导出口令至少 8 个字符。"))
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
            TextButton(modifier=Modifier.fillMaxWidth(),enabled=!busy,onClick={incoming=null;message=""}){Text(t("Cancel","取消"))}
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message)
    }
}
