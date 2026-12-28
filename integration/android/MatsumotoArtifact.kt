package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONObject

@Composable
internal fun MatsumotoArtifact(reply:String,events:JSONObject?,zh:Boolean,record:(String,Int)->Unit) {
    val items=remember(reply){parseItems(reply)}
    val pine=Color(0xff185448)
    val shape=RoundedCornerShape(15.dp)
    val total=items.count{it.kind=="check"}
    var notes by remember(reply) { mutableStateOf(false) }
    val flips=items.count{it.kind=="flip"}
    val fold=flips>1 && items.first().kind=="text" && items.first().fields.first().length>120
    // v1 used item indices. A preamble parsed as a card could shift every index.
    val legacy=if(fold || items.any{it.kind=="text" && it.fields[0].contains(" :: ")})null else events
    fun value(i:Int):Int{
        val key=itemKey(items[i],i)
        return if(events?.has(key)==true)events.getInt(key) else legacy?.optInt("i$i")?:0
    }
    if(fold) TextButton(onClick={notes=!notes}){
        Text(if(notes){if(zh)"收起说明" else "Hide notes"}else{
            if(zh)"草稿 · 查看说明和限制" else "Draft · Notes and limitations"
        })
    }
    if(total>0){
        val done=items.indices.count{items[it].kind=="check" && value(it)==1}
        Text((if(done==total)"★  " else "")+"$done / $total",color=pine,fontWeight=FontWeight.SemiBold)
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        items.forEachIndexed { i,item->
            val id=itemKey(item,i)
            val choice=value(i)
            val active=choice==1
            val title=item.fields.first()
            when(item.kind){
                "text" -> if(i!=0 || !fold || notes) Text(title.replace("**",""),lineHeight=24.sp)
                "poll" -> {
                    Text(title,fontWeight=FontWeight.Medium)
                    item.fields.drop(1).forEachIndexed { index,label->
                        OutlinedButton(onClick={record(id,if(choice==index+1)0 else index+1)}){
                            Text((if(choice==index+1)"✓ " else "")+label)
                        }
                    }
                    SkillNote(if(zh)"只在本页记录，想告诉我可以直接发消息。" else "Private to this page. Send a message to share.")
                }
                else -> {
                    val flip=item.kind=="flip"
                    val hint=if(flip) { if(zh)"翻面" else "Flip" } else { if(zh)"切换完成状态" else "Toggle" }
                    Row(Modifier.fillMaxWidth().background(if(active)Color(0xffe2f1e9) else Color(0xfff5f3ee),shape)
                        .semantics {stateDescription=if(flip) {
                            if(active){if(zh)"背面" else "Back"}else{if(zh)"正面" else "Front"}
                        } else if(active){if(zh)"已完成" else "Done"} else {if(zh)"待办" else "Open"}}
                        .clickable(role=Role.Button,onClickLabel=hint){record(id,if(active)0 else 1)}
                        .heightIn(min=52.dp).padding(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        if(!flip)Text(if(active)"✓" else "○",color=pine)
                        Text(if(flip && active)item.fields[1] else title,Modifier.weight(1f),color=pine,lineHeight=22.sp,
                            textDecoration=if(active && !flip)TextDecoration.LineThrough else TextDecoration.None)
                        if(flip) Text(hint,color=pine,fontSize=12.sp)
                    }
                }
            }
        }
    }
}
