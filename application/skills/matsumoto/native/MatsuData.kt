package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
internal fun projectLabel(target:JSONObject):String {
    val name=target.optString("projectName").ifBlank{target.optString("name")}
    val suffix=target.optString("distinguish")
    return if(suffix.isBlank())name else "$name · $suffix"
}

@Composable internal fun DataRow(icon:String,title:String,detail:String="",danger:Boolean=false,
    toggle:Boolean?=null,expanded:Boolean?=null,action:()->Unit){
    val tone=if(danger)MatsuTone.error else MatsuTone.ink
    val interaction=if(toggle==null) Modifier.clickable(role=Role.Button,onClick=action)
        else Modifier.toggleable(toggle,role=Role.Switch){action()}
    Row(Modifier.fillMaxWidth().heightIn(min=62.dp).then(interaction).padding(vertical=14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Glyph(icon,tone,Modifier.size(22.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(title,color=tone,fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.Medium)
            if(detail.isNotEmpty())Text(detail,color=MatsuTone.muted,fontSize=13.sp,lineHeight=19.sp)
        }
        if(toggle!=null) Switch(checked=toggle,onCheckedChange=null,colors=SwitchDefaults.colors(
            checkedTrackColor=MatsuTone.ink,checkedThumbColor=MatsuTone.paper,uncheckedTrackColor=MatsuTone.soft,
            uncheckedBorderColor=MatsuTone.line,uncheckedThumbColor=MatsuTone.muted))
        else if(expanded!=null) Glyph("arrow",MatsuTone.muted,Modifier.size(17.dp).rotate(if(expanded)180f else 0f))
        else if(!danger) Glyph("prev",MatsuTone.muted,Modifier.size(17.dp).rotate(180f))
    }
}

@Composable internal fun MatsuHeading(host:Main,title:String,detail:String,seed:Boolean=false){
    Column(Modifier.fillMaxWidth().padding(top=10.dp,bottom=18.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        SkillIcon(host.skills.artwork("matsumoto",if(seed)"heartseed" else "icon"),"M",Modifier.size(68.dp))
        Text(title,fontSize=21.sp,fontWeight=FontWeight.SemiBold,color=MatsuTone.ink)
        Text(detail,color=MatsuTone.muted,textAlign=TextAlign.Center,fontSize=14.sp,lineHeight=20.sp,
            modifier=Modifier.widthIn(max=280.dp))
    }
}



// Disabled is distinct from never changed. Resuming skips earlier receipts.
internal class RoomGreetings(host:Main,project:String) {
    private val config=SkillUserSpace(host,"matsumoto").config
    private val key="greetings.$project"
    fun since()=config.getLong(key,0L)
    fun enable(on:Boolean):Boolean {
        val previous=since()
        if(config.edit().putLong(key,if(on)System.currentTimeMillis() else -1L).commit())return true
        config.edit().putLong(key,previous).apply()
        return false
    }
}

@Composable internal fun MatsuData(host:Main,zh:Boolean,erase:(()->Unit)?=null) {
    val store=remember(host){MatsuStore(host)}
    var s by remember { mutableStateOf(store.collect()) }
    var personal by remember {mutableStateOf(store.personal())}
    var show by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf("") }
    fun edit(change:(JSONObject)->Unit) {
        runCatching { store.edit(s.optInt("revision"),change=change) }
            .onSuccess { s=it;warning="" }.onFailure {
                warning=MatsuText.state_changed(zh)
                runCatching{store.read()}.onSuccess{s=it}
            }
    }
    val report=s.optJSONObject("report")
    val target=remember(host){projectLabel(host.skills.target())}
    val greetings=remember(host){RoomGreetings(host,host.skills.target().getString("id"))}
    var greet by remember(greetings){mutableStateOf(greetings.since()>=0)}
    val votes=s.optJSONArray("votes")?:org.json.JSONArray()
    val enabled=s.optBoolean("enabled")
    val saved=store.hasTaste() || s.has("preferences") || personal.has("preferences") || s.has("evidence") || votes.length()>0 || s.has("checks") || s.has("pendingCheck") || s.has("communication") ||
        s.optString("choice").isNotEmpty() || s.optString("feedback").isNotEmpty()
    Column(Modifier.fillMaxWidth()){
        MatsuHeading(host,MatsuText.title(zh),MatsuText.preferences(zh,target))
        HorizontalDivider(color=MatsuTone.line)
        DataRow("schedule",MatsuText.greetings(zh),MatsuText.greetings_detail(zh),toggle=greet){
            if(greetings.enable(!greet)){greet=!greet;warning=""}else warning=MatsuText.state_changed(zh)
        }
        DataRow("adjust",MatsuText.use_choices(zh),
            if(enabled)MatsuText.retention(zh)
            else if(saved)MatsuText.paused(zh)
            else MatsuText.learn_choices(zh),toggle=enabled){
            edit{
                it.put("enabled",!enabled).put("privacyChange",System.currentTimeMillis()).remove("forecast")
                if(enabled)it.remove("pendingCheck")
                if(!enabled) MatsuModel.update(it,System.currentTimeMillis())
            }
        }
        if(enabled)DataRow("edit",MatsuText.excerpts(zh),MatsuText.excerpt_detail(zh),toggle=s.optBoolean("excerpts")){
            edit{it.put("excerpts",!it.optBoolean("excerpts")).put("excerptChange",System.currentTimeMillis())}
        }
        // Pausing prevents application, not inspection or erasure by the owner.
        if(saved) {
            TextButton(onClick={show=!show}){Text(if(show)MatsuText.hide_choices(zh) else MatsuText.review_choices(zh))}
            if(show) {
                for(shared in listOf(false,true)){
                    val profile=if(shared)personal else s
                    val fields=if(shared)PreferenceIndex.fields.keys else PreferenceIndex.fields.keys+"style"
                    for(field in fields){
                        val head=PreferenceIndex.current(profile,field)?:continue
                        val scope=if(shared)MatsuText.personal_setting else MatsuText.local_setting
                        fun label(item:JSONObject)=settingsSummary(JSONObject().put(field,PreferenceIndex.value(item,field)),zh)
                        val source=when{
                            head.optString("source").startsWith("heartseed:")->MatsuText.heartseed
                            head.has("restoredFrom")->MatsuText.from_review
                            head.optString("source").isNotBlank()->MatsuText.from_chat
                            else->null
                        }
                        val date=head.optLong("sent",head.optLong("at")).takeIf{it>0}?.let{
                            android.text.format.DateFormat.getDateFormat(host).format(java.util.Date(it))
                        }
                        var expanded by remember(shared,field,head){mutableStateOf(false)}
                        HorizontalDivider(color=MatsuTone.line)
                        DataRow("adjust",scope(zh,label(head)),listOfNotNull(source?.invoke(zh),date).joinToString(" · "),expanded=expanded){
                            expanded=!expanded
                        }
                        if(expanded){
                            val prior=remember(head){store.previous(field,shared,head)}
                            fun applyReview(old:JSONObject?){
                                val write:(JSONObject)->Unit={target->
                                    PreferenceIndex.correct(target,field,head,old,System.currentTimeMillis())
                                }
                                if(shared)runCatching{store.editPersonal(write)}.onSuccess{personal=it;warning=""}
                                    .onFailure{warning=MatsuText.state_changed(zh);personal=store.personal()}
                                else edit(write)
                            }
                            if(prior!=null)TextButton(onClick={applyReview(prior)}){
                                Text(MatsuText.use_previous(zh,label(prior)),color=MatsuTone.ink)
                            }
                            TextButton(onClick={applyReview(null)}){Text(MatsuText.remove_setting(zh),color=MatsuTone.error)}
                        }
                    }
                }
                val index=s.optJSONObject("evidence")
                index?.keys()?.asSequence()?.toList()?.forEach{topic->
                    val raw=store.note(s,topic,ownerReview=true)
                    if(raw!=null)TextButton(onClick={edit{profile->
                        val entries=profile.getJSONObject("evidence")
                        entries.remove(topic)
                        if(entries.length()==0)profile.remove("evidence")
                        profile.put("privacyChange",System.currentTimeMillis())
                    }}){
                        Text(raw.getString("quote")+MatsuText.remove_choice(zh))
                    }
                }
                val checks=s.optJSONArray("checks")
                if(checks!=null)for(i in 0 until checks.length()){
                    val row=checks.getJSONObject(i)
                    TextButton(onClick={edit{
                            val records=it.getJSONArray("checks")
                            check(records.getJSONObject(i).getString("receipt")==row.getString("receipt"))
                            records.remove(i)
                        }}){
                        Text(row.getString("key").replace('_',' ')+MatsuText.remove_choice(zh))
                    }
                }
                for(i in votes.length()-1 downTo 0) {
                    val v=votes.getJSONObject(i)
                    TextButton(onClick={edit{ it.getJSONArray("votes").remove(i);MatsuModel.update(it,System.currentTimeMillis()) }}) {
                        Text(android.text.format.DateFormat.getDateFormat(host).format(java.util.Date(v.optLong("at")))+"   "+v.optString("key")+MatsuText.remove_choice(zh))
                    }
                }
                TextButton(onClick={if(clear){edit { MatsuModel.clear(it);it.put("clearTaste",true).put("privacyChange",System.currentTimeMillis()) };clear=false}else clear=true}) {
                    Text(if(clear)MatsuText.confirm_remove(zh) else MatsuText.clear_choices(zh))
                }
            }
        }
        DataRow("save",MatsuText.heartseed(zh),MatsuText.transfer(zh)){
            host.pages.open(MatsuText.heartseed(zh),privateInput=true){
                SeedPage(host,zh){ restored->s=restored;show=false;clear=false;warning="" }
            }
        }
        if(report!=null) DataRow("file",MatsuText.last_result(zh),report.getString("goal").take(72)){
            host.pages.open(MatsuText.last_result(zh)){
                SkillTitle(report.getString("goal"))
                Text(report.getString("result"))
                SkillNote(report.getString("evidence"))
                Text(report.getString("next"))
            }
        }
        if(erase!=null){
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color=MatsuTone.line)
            DataRow("delete",MatsuText.clear_chat(zh),MatsuText.remove_help(zh),danger=true,action=erase)
        }
        if(s.optBoolean("allowed")) TextButton(onClick={edit{ it.put("allowed",false).remove("cycle") }}){
            Text(MatsuText.stop_followup(zh))
        }
        if(s.has("schedule")) SkillNote(MatsuText.scheduled_help(zh))
        if(warning.isNotBlank())Text(warning,color=MatsuTone.error)
    }
}
