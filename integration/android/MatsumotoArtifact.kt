package app.vivy.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONObject

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MatsumotoArtifact(reply:String,events:JSONObject?,zh:Boolean,menu:()->Unit,render:@Composable (String)->Unit,record:(String,Int)->Unit) {
    fun Modifier.choice(checked:Boolean,change:()->Unit)=semantics {
        toggleableState=ToggleableState(checked)
    }.combinedClickable(role=Role.Checkbox,onLongClick=menu,onClick=change)
    val items=remember(reply){parseItems(reply)}
    val ink=MatsuTone.ink
    val muted=MatsuTone.muted
    val total=items.count{it.kind=="check"}
    var notes by remember(reply) { mutableStateOf(false) }
    val flips=items.count{it.kind=="flip"}
    val fold=flips>1 && items.first().kind=="text" && items.first().fields.first().length>120
    val legacy=if(fold || items.any{it.kind=="text" && it.fields[0].contains(" :: ")})null else events
    fun value(i:Int):Int{
        val key=itemKey(items[i],i)
        return if(events?.has(key)==true)events.getInt(key) else legacy?.optInt("i$i")?:0
    }
    Column(Modifier.fillMaxWidth()){
        if(fold) TextButton(onClick={notes=!notes}){
            Text(if(notes)MatsuText.hide_notes(zh) else MatsuText.draft_notes(zh),color=ink)
        }
        if(total>0){
            val done=items.indices.count{items[it].kind=="check" && value(it)==1}
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                Text(if(done==total)MatsuText.completed(zh) else MatsuText.checklist(zh),
                    Modifier.weight(1f),color=ink,fontWeight=FontWeight.SemiBold,fontSize=17.sp)
                Text("$done / $total",color=muted,fontSize=14.sp)
            }
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(MatsuTone.line)){
                if(done>0)Box(Modifier.fillMaxHeight().fillMaxWidth(done.toFloat()/total).background(ink,CircleShape))
            }
            Spacer(Modifier.height(6.dp))
        }
        items.forEachIndexed { i,item->
            val id=itemKey(item,i)
            val choice=value(i)
            val active=choice==1
            val title=item.fields.first()
            when(item.kind){
                "text" -> if(i!=0 || !fold || notes) {
                    render(title)
                }
                "poll" -> {
                    var open by remember(id){ mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick=menu,role=Role.Button){open=!open}.heightIn(min=48.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium,color=ink)
                        Text(if(open)MatsuText.close(zh) else item.fields.getOrNull(choice.takeIf{it>0}?:-1)?.take(16)
                            ?:MatsuText.choose(zh),Modifier.weight(0.45f),color=muted)
                    }
                    if(open){
                        item.fields.drop(1).forEachIndexed { index,label->
                            val chosen=choice==index+1
                            Row(Modifier.fillMaxWidth().choice(chosen){
                                record(id,if(chosen)0 else index+1)
                            }.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                                Text(label,Modifier.weight(1f),color=ink)
                                Box(Modifier.size(24.dp),contentAlignment=Alignment.Center){
                                    if(chosen)Glyph("check",ink,Modifier.size(20.dp))
                                }
                            }
                        }
                        Text(MatsuText.undo_answer(zh),fontSize=13.sp,color=muted)
                    }
                }
                "flip" -> {
                    val shape=RoundedCornerShape(16.dp)
                    Row(Modifier.padding(vertical=4.dp).fillMaxWidth().clip(shape).border(1.dp,MatsuTone.line,shape)
                        .semantics { stateDescription=if(active)MatsuText.reverse(zh) else MatsuText.front(zh) }
                        .combinedClickable(onLongClick=menu,role=Role.Button,onClickLabel=MatsuText.flip(zh)){record(id,if(active)0 else 1)}
                        .heightIn(min=60.dp).padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(if(active)item.fields[1] else title,Modifier.weight(1f),color=ink,lineHeight=24.sp)
                        Glyph("layers",muted,Modifier.size(20.dp))
                    }
                }
                else -> {
                    Row(Modifier.fillMaxWidth().choice(active){record(id,if(active)0 else 1)}
                        .heightIn(min=54.dp).padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(13.dp)){
                        Box(Modifier.size(21.dp).then(if(active)Modifier.background(ink,CircleShape)
                            else Modifier.border(1.5.dp,muted,CircleShape)),contentAlignment=Alignment.Center){
                            if(active)Glyph("check",MatsuTone.paper,Modifier.size(15.dp))
                        }
                        Text(title,Modifier.weight(1f),color=if(active)muted else ink,lineHeight=24.sp,
                            textDecoration=if(active)TextDecoration.LineThrough else TextDecoration.None)
                    }
                    if(items.getOrNull(i+1)?.kind=="check")Box(Modifier.padding(start=34.dp).fillMaxWidth().height(1.dp).background(MatsuTone.line))
                }
            }
        }
    }
}
