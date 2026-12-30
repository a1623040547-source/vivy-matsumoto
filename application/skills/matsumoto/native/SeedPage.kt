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

private fun settingsSummary(values:JSONObject,zh:Boolean):String =
    listOf("units","clock","layout","style").mapNotNull { field ->
        when(values.optString(field)){
            "metric"->MatsuText.seed_metric
            "imperial"->MatsuText.seed_imperial
            "12h"->MatsuText.seed_twelve
            "24h"->MatsuText.seed_twentyfour
            "prose"->MatsuText.seed_prose
            "list"->MatsuText.seed_list
            "table"->MatsuText.seed_table
            "brief"->MatsuText.short_replies
            "plain"->MatsuText.plain_replies
            "detailed"->MatsuText.full_replies
            else->null
        }?.invoke(zh)
    }.joinToString(" · ")

@Composable internal fun SeedPage(host:Main,zh:Boolean) {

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
        if(interrupted)message=if(downloads)MatsuText.interrupted_download(zh)
            else MatsuText.interrupted_folder(zh)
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
                    mode=="save"->MatsuText.save_error(zh)
                    locked!=null->MatsuText.unlock_error(zh)
                    incoming!=null->MatsuText.replace_error(zh)
                    else->MatsuText.invalid_file(zh)
                }
            }
            finally {pass="";busy=false}
        }
    }
    fun publish(uri:android.net.Uri?){
        val request=pending
        pending=null
        if(request==null){
            message=MatsuText.choose_settings(zh)
            return
        }
        runJob {
            check(mode=="save" && request==Triple(k,stamp(),protect))
            check(if(protect)pass.length in 8..128 && pass.isNotBlank() else pass.isEmpty())
            val s=store.read()
            MatsuModel.prune(s,System.currentTimeMillis())
            val name=SeedTransport.save(host,uri,s,JSONObject(proof.getString(k,"{}") ?: "{}"),JSONObject(lens.getString(k,"{}") ?: "{}"),pass)
            home()
            message=if(downloads)MatsuText.verified_download(zh,name)
                else MatsuText.verified_copy(zh,name)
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
    val records=votes>0 || checks>0 || trials>0 || data.optString("feedback").isNotEmpty() || data.optString("choice").isNotEmpty()
    val settings=packet?.getJSONObject("settings")?:Heartseed.settings(data)
    val empty=!records && settings.length()==0
    val bytes=locked
    val saving=mode=="save"
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        if(mode.isEmpty()){
            MatsuHeading(host,MatsuText.move_device(zh),
                MatsuText.contents(zh),true)
            HorizontalDivider(color=MatsuTone.line)
            if(!busy){
                DataRow("save",MatsuText.save_copy(zh),here){mode="save";message=""}
                DataRow("folder",MatsuText.restore_file(zh),MatsuText.choose_copy(zh)){choose()}
            }
        }else{
            Column(Modifier.fillMaxWidth().background(MatsuTone.soft,RoundedCornerShape(20.dp)).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    SkillIcon(host.skills.artwork("matsumoto","heartseed"),"M",Modifier.size(60.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(when{saving->MatsuText.personal_copy(zh);bytes!=null->MatsuText.locked_copy(zh)
                            else->MatsuText.inside_copy(zh)},fontWeight=FontWeight.SemiBold,fontSize=20.sp,color=MatsuTone.ink)
                        if(!saving && source.isNotEmpty())Text(source,fontSize=13.sp,color=MatsuTone.muted,maxLines=2)
                        Text(if(saving)here else MatsuText.restore_target(zh,here),fontSize=14.sp,color=MatsuTone.muted)
                    }
                }
                if(bytes==null){
                    HorizontalDivider(color=MatsuTone.line)
                    if(settings.length()>0)Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(MatsuText.seed_settings(zh),fontSize=13.sp,color=MatsuTone.muted)
                        Text(settingsSummary(settings,zh),fontSize=16.sp,lineHeight=22.sp,color=MatsuTone.ink)
                    }
                    if(records)Row(Modifier.fillMaxWidth()){
                        for((label,value) in listOf(MatsuText.choices(zh) to votes,MatsuText.trials(zh) to trials,MatsuText.checks(zh) to checks)){
                            Column(Modifier.weight(1f)){
                                Text(value.toString(),fontSize=25.sp,fontWeight=FontWeight.Medium,color=MatsuTone.ink)
                                Text(label,fontSize=13.sp,color=MatsuTone.muted)
                            }
                        }
                    }
                    Text(when{
                        empty && saving->MatsuText.empty_export(zh)
                        empty->MatsuText.empty_restore(zh)
                        original>votes->MatsuText.expired(zh,original-votes)
                        else->MatsuText.excluded(zh)
                    },
                        fontSize=13.sp,lineHeight=19.sp,color=MatsuTone.muted)
                }
            }
            if(saving && !empty)DataRow("access",MatsuText.encrypt(zh),
                if(protect)MatsuText.lost_password(zh) else MatsuText.readable(zh),
                toggle=protect){if(!busy){protect=!protect;pass=""}}
            if(protect || bytes!=null){
                OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=pass,onValueChange={pass=it},isError=pass.length>128,singleLine=true,enabled=!busy,
                    label={Text(if(saving)MatsuText.password_hint(zh) else MatsuText.password(zh))},
                    visualTransformation=PasswordVisualTransformation())
                if(pass.length>128)Text(MatsuText.password_limit(zh),color=MatsuTone.error)
            }
            if(packet!=null && !empty){
                val prior=store.read()
                val previous=prior.optJSONArray("votes")?.length()?:0
                SkillNote(if(!records)MatsuText.seed_only(zh) else if(previous>0)MatsuText.replace_choices(zh,previous)
                    else MatsuText.replace_local(zh))
                if(store.read().optBoolean("allowed"))SkillNote(MatsuText.stop_first(zh))
                if(confirm)SkillNote(MatsuText.trust(zh))
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(enabled=!busy,onClick={home()}){Text(if(empty && bytes==null)MatsuText.done(zh) else MatsuText.cancel(zh),color=MatsuTone.muted)}
                when{
                    empty && bytes==null->Unit
                    saving->Button(enabled=!busy && (!protect || pass.isNotBlank() && pass.length in 8..128),
                        onClick={
                            if(data.optInt("revision")!=store.read().optInt("revision"))message=MatsuText.state_changed(zh)
                            else if(config.edit().putBoolean(key,protect).commit()){
                                message="";pending=Triple(k,stamp(),protect)
                                if(downloads)publish(null) else folder.launch(null)
                            }else message=MatsuText.start_error(zh)
                        }){Text(if(downloads)MatsuText.save_downloads(zh) else MatsuText.choose_folder(zh))}
                    bytes!=null->Button(enabled=!busy && pass.length<=128 && pass.isNotBlank(),onClick={message="";runJob{
                        incoming=SeedTransport.unlock(bytes,pass);locked=null
                    }}){Text(MatsuText.preview(zh))}
                    packet!=null && !confirm->Button(enabled=!busy && !store.read().optBoolean("allowed"),onClick={confirm=true}){Text(MatsuText.restore(zh))}
                    packet!=null->Button(enabled=!busy,onClick={runJob{
                        check(before==stamp() && !empty)
                        val old=store.read()
                        check(!old.optBoolean("allowed"))
                        MatsuModel.prune(data,System.currentTimeMillis())
                        check((data.optJSONArray("votes")?.length()?:0)==votes)
                        val p=proof.getString(k,null)
                        val l=lens.getString(k,null)
                        try {
                            if(records)check(proof.edit().putString(k,packet.getJSONObject("proof").toString()).commit())
                            if(records)check(lens.edit().putString(k,packet.getJSONObject("lens").toString()).commit())
                            store.edit(old.optInt("revision")){s->
                                PreferenceIndex.restore(s,data,settings,records,System.currentTimeMillis())
                            }
                            home()
                            message=MatsuText.restored(zh)
                        } catch(e:Exception) {
                            if(records)proof.edit().putString(k,p).commit()
                            if(records)lens.edit().putString(k,l).commit()
                            throw e
                        }
                    }}){Text(MatsuText.replace(zh))}
                }
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message,color=MatsuTone.ink)
    }
}
