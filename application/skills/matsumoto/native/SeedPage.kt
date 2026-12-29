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

    val store=remember{MatsuStore(host)}
    val target=remember{host.skills.target()}
    val k=target.getString("id")
    val downloads=android.os.Build.VERSION.SDK_INT>=29
    val config=remember{SkillUserSpace(host,"matsumoto").config}
    val key="seed.export.$k"
    val interrupted=remember(k){config.contains(key)}
    var mode by remember(k){mutableStateOf(if(interrupted)"save" else "")}
    val proof=remember{SkillUserSpace(host,"matsu_proof").data}
    val lens=remember{SkillUserSpace(host,"matsu_lens").data}
    val scope=rememberCoroutineScope()
    var pass by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var incoming by remember{mutableStateOf<JSONObject?>(null)}
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var pending by remember{mutableStateOf<Triple<String,String,Boolean>?>(null)}
    var source by remember{mutableStateOf("")}
    var protect by remember(k){mutableStateOf(config.getBoolean(key,false))}
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(k){
        if(interrupted)message=if(downloads)t("Saving was interrupted. Check Downloads before trying again.","保存中断，请先查看下载目录，再决定是否重试。")
            else t("Saving was interrupted. Check the selected folder for an unfinished .part file.","保存中断，请检查之前选择的文件夹，可能留有未完成的 .part 文件。")
    }
    fun home(){
        config.edit().remove(key).apply()
        incoming=null;locked=null;pass="";pending=null;source="";protect=false;mode="";confirm=false;message=""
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
                    mode=="save"->t("Could not save the copy. Check available storage.","未能保存副本，请检查剩余空间。")
                    locked!=null->t("Cannot open this copy. Check the passphrase or choose another file.","未能解锁，请核对口令或更换文件。")
                    incoming!=null->t("Could not replace records. Reopen this file to check the latest state.","无法替换，请重新选取文件核对当前记录。")
                    else->t("Choose a valid Heartseed file stored on this device.","请选择保存在本机的有效心种文件。")
                }
            }
            finally {pass="";busy=false}
        }
    }
    fun publish(uri:android.net.Uri?){
        val request=pending
        pending=null
        if(request==null){
            message=t("Choose your settings again to save.","请重新选择加密方式再保存。")
            return
        }
        runJob {
            check(mode=="save" && request==Triple(k,stamp(),protect))
            check(if(protect)pass.length in 8..128 && pass.isNotBlank() else pass.isEmpty())
            val s=store.read()
            MatsuModel.prune(s,System.currentTimeMillis())
            val name=SeedTransport.save(host,uri,s,JSONObject(proof.getString(k,"{}") ?: "{}"),JSONObject(lens.getString(k,"{}") ?: "{}"),pass)
            home()
            message=if(downloads)t("Saved and verified in Downloads · Matsumoto\n$name","已保存并核对 · 下载 / Matsumoto\n$name")
                else t("Saved and verified · $name","已保存并核对 · $name")
        }
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null)publish(uri) else {pending=null;config.edit().remove(key).apply()}
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)runJob {
            before=stamp()
            val (name,bytes)=SeedTransport.open(host,uri)
            source=name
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
    val data=packet?.getJSONObject("state")?.let{JSONObject(it.toString())} ?: store.read()
    val original=data.optJSONArray("votes")?.length()?:0
    MatsuModel.prune(data,System.currentTimeMillis())
    val votes=data.optJSONArray("votes")?.length()?:0
    val checks=(packet?.getJSONObject("proof")?:JSONObject(proof.getString(k,"{}")!!)).optInt("count")
    val trials=(packet?.getJSONObject("lens")?:JSONObject(lens.getString(k,"{}")!!)).optInt("count")
    val empty=votes==0 && checks==0 && trials==0 && data.optString("feedback").isEmpty() && data.optString("choice").isEmpty()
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
                        if(!saving && source.isNotEmpty())Text(source,fontSize=13.sp,color=MatsuTone.muted,maxLines=2)
                        Text(if(saving)here else t("Restore to ","恢复到 ")+here,fontSize=14.sp,color=MatsuTone.muted)
                    }
                }
                if(bytes==null){
                    HorizontalDivider(color=MatsuTone.line)
                    if(!empty)Row(Modifier.fillMaxWidth()){
                        for((label,value) in listOf(t("Choices","选择") to votes,t("Trials","比较") to trials,t("Checks","核验") to checks)){
                            Column(Modifier.weight(1f)){
                                Text(value.toString(),fontSize=25.sp,fontWeight=FontWeight.Medium,color=MatsuTone.ink)
                                Text(label,fontSize=13.sp,color=MatsuTone.muted)
                            }
                        }
                    }
                    Text(when{
                        empty && saving->t("There’s nothing to save yet. Your choices and checks will appear here.","还没有可保存的记录。做过方案选择或核验后，记录会出现在这里。")
                        empty->t("No records to restore. Your local data will stay as it is.","这份副本没有可恢复的记录，本机数据将保持不变。")
                        original>votes->t("Expired choices excluded · ${original-votes}","已排除 ${original-votes} 条过期选择")
                        else->t("Chats and project files stay on this device.","不含聊天和工程文件。")
                    },
                        fontSize=13.sp,lineHeight=19.sp,color=MatsuTone.muted)
                }
            }
            if(saving && !empty)DataRow("access",t("Encrypt this copy","加密副本"),
                if(protect)t("A lost passphrase cannot be recovered.","口令丢失后无法找回。") else t("Anyone with the file can read it.","未加密时，获得文件的人都能读取。"),
                toggle=protect){if(!busy){protect=!protect;pass=""}}
            if(protect || bytes!=null){
                OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=pass,onValueChange={pass=it},isError=pass.length>128,singleLine=true,enabled=!busy,
                    label={Text(if(saving)t("Passphrase · 8 or more characters","口令 · 至少 8 个字符") else t("Passphrase","口令"))},
                    visualTransformation=PasswordVisualTransformation())
                if(pass.length>128)Text(t("Use at most 128 characters.","口令最多 128 个字符。"),color=MatsuTone.error)
            }
            if(packet!=null && !empty){
                val prior=store.read()
                val previous=prior.optJSONArray("votes")?.length()?:0
                SkillNote(if(previous>0)t("Replaces $previous saved choices and local checks. The last report will be cleared. Learning stays off.",
                    "将替换本机的 ${previous} 次选择和核验记录，移除上次报告。学习保持关闭。")
                    else t("Local preferences and checks will be replaced. The last report will be cleared. Learning stays off.",
                    "将替换本机偏好和核验记录，移除上次报告。学习保持关闭。"))
                if(store.read().optBoolean("allowed"))SkillNote(t("Stop the active follow-up before restoring.","请先停止当前跟进。"))
                if(confirm)SkillNote(t("The sender cannot be verified. Only replace records if you trust this file.","无法验证发送者。请确认文件来源可信。"))
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(enabled=!busy,onClick={home()}){Text(if(empty && bytes==null)t("Done","完成") else t("Cancel","取消"),color=MatsuTone.muted)}
                when{
                    empty && bytes==null->Unit
                    saving->Button(enabled=!busy && (!protect || pass.isNotBlank() && pass.length in 8..128),
                        onClick={
                            if(config.edit().putBoolean(key,protect).commit()){
                                message="";pending=Triple(k,stamp(),protect)
                                if(downloads)publish(null) else folder.launch(null)
                            }else message=t("Could not start saving.","无法开始保存。")
                        }){Text(if(downloads)t("Save to Downloads","存入下载目录") else t("Choose folder","选择文件夹"))}
                    bytes!=null->Button(enabled=!busy && pass.length<=128 && pass.isNotBlank(),onClick={message="";runJob{
                        incoming=SeedTransport.unlock(bytes,pass);locked=null
                    }}){Text(t("Preview","解锁并预览"))}
                    packet!=null && !confirm->Button(enabled=!busy && !store.read().optBoolean("allowed"),onClick={confirm=true}){Text(t("Restore…","恢复…"))}
                    packet!=null->Button(enabled=!busy,onClick={runJob{
                        check(before==stamp() && !empty)
                        val old=store.read()
                        check(!old.optBoolean("allowed"))
                        MatsuModel.prune(data,System.currentTimeMillis())
                        check((data.optJSONArray("votes")?.length()?:0)==votes)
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
