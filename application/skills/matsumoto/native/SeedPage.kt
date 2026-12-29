package app.vivy.android

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var protect by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun home(){
        incoming=null;locked=null;pass="";protect=false;mode="";confirm=false;message=""
    }
    var before by remember{mutableStateOf("")}
    fun stamp()=listOf(store.read().optInt("revision"),proof.getString(k,""),lens.getString(k,"")).joinToString("|")
    fun runJob(block:suspend ()->Unit) {
        busy=true
        scope.launch {
            try { block() }
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){
                message=when{
                    mode=="save"->t("Save failed. Choose a folder on this device.","保存失败，请选择本机文件夹。")
                    locked!=null->t("Cannot open this copy. Check the passphrase or choose another file.","未能解锁，请核对口令或更换文件。")
                    incoming!=null->t("Could not replace records. Reopen this file to check the latest state.","无法替换，请重新选取文件核对当前记录。")
                    else->t("Choose a valid Heartseed file stored on this device.","请选择保存在本机的有效心种文件。")
                }
            }
            finally {pass="";busy=false}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null)runJob {
            val s=store.read()
            MatsuModel.prune(s,System.currentTimeMillis())
            SeedTransport.save(host,uri,s,JSONObject(proof.getString(k,"{}") ?: "{}"),JSONObject(lens.getString(k,"{}") ?: "{}"),pass)
            home()
            message=t("Saved and verified on this device.","已保存并回读核对。")
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)runJob {
            before=stamp()
            val bytes=SeedTransport.open(host,uri)
            if(Heartseed.needsPassphrase(bytes))locked=bytes else incoming=SeedTransport.unlock(bytes,"")
            mode="load"
        }
    }
    fun choose(){
        home()
        load.launch(arrayOf("*/*"))
    }
    val here=projectLabel(target)
    val packet=incoming
    val data=packet?.getJSONObject("state") ?: store.read().also{MatsuModel.prune(it,System.currentTimeMillis())}
    val bytes=locked
    val saving=mode=="save"
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        if(mode.isEmpty()){
            MatsuHeading(host,t("Move to another device","换一台设备"),
                t("Take choices and checks with you. Chats and project files stay here.","带走选择与核验记录。对话和工程文件留在原处。"),true)
            HorizontalDivider(color=MatsuTone.line)
            if(!busy){
                DataRow("save",t("Save a copy","保存副本"),here){mode="save";message=""}
                DataRow("folder",t("Restore from a file","从文件恢复"),t("Choose a copy to preview.","选择本机副本，先预览内容。")){choose()}
            }
        }else{
            Column(Modifier.fillMaxWidth().background(MatsuTone.soft,RoundedCornerShape(20.dp)).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    SkillIcon(host.skills.artwork("matsumoto","heartseed"),"M",Modifier.size(60.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(when{saving->t("Your Heartseed","我的心种");bytes!=null->t("Locked copy","加密副本")
                            else->t("Inside this copy","副本内容")},fontWeight=FontWeight.SemiBold,fontSize=20.sp,color=MatsuTone.ink)
                        Text(if(saving)here else t("Restore to ","恢复到 ")+here,fontSize=14.sp,color=MatsuTone.muted)
                    }
                }
                if(bytes==null){
                    HorizontalDivider(color=MatsuTone.line)
                    val votes=data.optJSONArray("votes")?.length()?:0
                    val checks=(packet?.getJSONObject("proof")?:JSONObject(proof.getString(k,"{}")!!)).optInt("count")
                    val trials=(packet?.getJSONObject("lens")?:JSONObject(lens.getString(k,"{}")!!)).optInt("count")
                    Row(Modifier.fillMaxWidth()){
                        for((label,value) in listOf(t("Choices","选择") to votes,t("Trials","比较") to trials,t("Checks","核验") to checks)){
                            Column(Modifier.weight(1f)){
                                Text(value.toString(),fontSize=25.sp,fontWeight=FontWeight.Medium,color=MatsuTone.ink)
                                Text(label,fontSize=13.sp,color=MatsuTone.muted)
                            }
                        }
                    }
                    Text(if(votes+checks+trials==0 && saving)t("No choices or checks yet.","还没有选择或核验记录。")
                        else t("Includes feedback and file fingerprints. No chats or project files.","含反馈和文件指纹，不含聊天和工程文件。"),
                        fontSize=13.sp,lineHeight=19.sp,color=MatsuTone.muted)
                }
            }
            if(saving)DataRow("access",t("Encrypt this copy","加密副本"),
                if(protect)t("A lost passphrase cannot be recovered.","口令丢失后无法找回。") else t("Anyone with the file can read it.","未加密时，获得文件的人都能读取。"),
                toggle=protect){if(!busy){protect=!protect;pass=""}}
            if(protect || bytes!=null){
                OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=pass,onValueChange={if(it.length<=128)pass=it},singleLine=true,enabled=!busy,
                    label={Text(if(saving)t("Passphrase · 8 or more characters","口令 · 至少 8 个字符") else t("Passphrase","口令"))},
                    visualTransformation=PasswordVisualTransformation())
            }
            if(packet!=null){
                val previous=store.read().optJSONArray("votes")?.length()?:0
                SkillNote(t("This replaces $previous local choices, feedback and check references, and clears the last report. Learning stays off. Tasks stay here.",
                    "将替换本机的 ${previous} 次选择、反馈和核验引用，移除上次报告。学习保持关闭，任务不迁移。"))
                if(store.read().optBoolean("allowed"))SkillNote(t("Stop the active follow-up before restoring.","请先停止当前跟进。"))
                if(confirm)SkillNote(t("The sender cannot be verified. Only replace records if you trust this file.","无法验证发送者。请确认文件来源可信。"))
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(enabled=!busy,onClick={home()}){Text(t("Cancel","取消"),color=MatsuTone.muted)}
                when{
                    saving->Button(enabled=!busy && (!protect || pass.isNotBlank() && pass.length>=8),
                        onClick={message="";save.launch("Matsumoto.heartseed")}){Text(t("Choose location","选择位置"))}
                    bytes!=null->Button(enabled=!busy && pass.isNotBlank(),onClick={message="";runJob{
                        incoming=SeedTransport.unlock(bytes,pass);locked=null
                    }}){Text(t("Preview","解锁并预览"))}
                    packet!=null && !confirm->Button(enabled=!busy && !store.read().optBoolean("allowed"),onClick={confirm=true}){Text(t("Restore…","恢复…"))}
                    packet!=null->Button(enabled=!busy,onClick={runJob{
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
                    home()
                    message=t("Restored locally. Review choices before resuming.","已恢复。继续前请检查选择。")
                } catch(e:Exception) {
                    proof.edit().putString(k,p).commit()
                    lens.edit().putString(k,l).commit()
                    throw e
                }
                    }}){Text(t("Replace records","确认替换"))}
                }
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message,color=MatsuTone.ink)
    }
}
