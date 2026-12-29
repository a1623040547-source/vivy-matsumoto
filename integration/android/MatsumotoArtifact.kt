package app.vivy.android

import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONObject

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MatsumotoArtifact(items:List<MatsuItem>,events:JSONObject?,zh:Boolean,current:Boolean,menu:()->Unit,adjacent:Boolean=false,record:(String,Int)->Unit) {
    fun Modifier.choice(checked:Boolean,change:()->Unit)=semantics {
        toggleableState=ToggleableState(checked)
    }.combinedClickable(role=Role.Checkbox,onLongClick=menu,onClick=change)
    val ink=MatsuTone.ink
    val muted=MatsuTone.muted
    val total=items.count{it.kind=="check"}
    fun value(i:Int)=events?.optInt(itemKey(items[i],i))?:0
    Column(Modifier.fillMaxWidth()){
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
                "poll","multiple" -> InlineChoice(item,choice,current,MatsumotoDialogue.chinese(item,zh),menu,adjacent,
                    {record(id,it)},{record("submit",it)})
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InlineChoice(item:MatsuItem,value:Int,current:Boolean,zh:Boolean,menu:()->Unit,adjacent:Boolean,select:(Int)->Unit,submit:(Int)->Unit){
    val multi=item.kind=="multiple"
    fun marked(n:Int)=if(multi && value>0 && n>0)value and (1 shl (n-1))!=0 else n==value
    val ink=MatsuTone.ink
    val muted=MatsuTone.muted
    val options=item.fields.drop(1).mapIndexed{ i,label->i+1 to label }+(-1 to MatsuText.neither(zh))
    Column(Modifier.fillMaxWidth().padding(vertical=6.dp)){
        Text(item.fields.first(),fontSize=17.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold,
            color=if(current)ink else muted,modifier=Modifier.padding(bottom=if(adjacent)0.dp else 9.dp))
        if(!current && !adjacent){
            val selected=if(multi && value==0)null else options.filter{marked(it.first)}.joinToString(" · "){it.second}.takeIf{it.isNotEmpty()}
            Text(if(selected==null)MatsuText.past_question(zh) else MatsuText.previous_answer(zh,selected),
                color=muted,fontSize=14.sp,lineHeight=21.sp)
        }else if(current){
            val shape=RoundedCornerShape(16.dp)
            Column(Modifier.fillMaxWidth().clip(shape).border(1.dp,MatsuTone.line,shape).then(if(multi)Modifier else Modifier.selectableGroup())){
                options.forEachIndexed{index,(number,label)->
                    if(index>0)HorizontalDivider(color=MatsuTone.line)
                    val chosen=marked(number)
                    val mark=if(multi)RoundedCornerShape(5.dp) else CircleShape
                    val surface by animateColorAsState(if(chosen)MatsuTone.soft else MatsuTone.paper,tween(125))
                    val parts=label.split(" · ",limit=2)
                    Row(Modifier.fillMaxWidth().background(surface).semantics{if(multi)toggleableState=ToggleableState(chosen) else selected=chosen}
                        .combinedClickable(role=if(multi)Role.Checkbox else Role.RadioButton,onLongClick=menu,onClick={
                            if(!multi)submit(number)
                            else if(number<0)select(if(chosen)0 else -1)
                            else select(value.coerceAtLeast(0) xor (1 shl (number-1)))
                        })
                        .heightIn(min=52.dp).padding(horizontal=14.dp,vertical=11.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Box(Modifier.size(20.dp).then(if(chosen)Modifier.background(ink,mark)
                            else Modifier.border(1.dp,muted,mark)),contentAlignment=Alignment.Center){
                            if(chosen)Glyph("check",MatsuTone.paper,Modifier.size(14.dp))
                        }
                        Column(Modifier.weight(1f)){
                            Text(parts[0],fontSize=16.sp,lineHeight=22.sp,color=if(number<0 && !chosen)muted else ink,
                                fontWeight=if(chosen || parts.size==2)FontWeight.Medium else FontWeight.Normal)
                            if(parts.size==2)Text(parts[1],color=muted,fontSize=14.sp,lineHeight=20.sp)
                        }
                    }
                }
            }
            if(multi)TextButton(enabled=value!=0,onClick={submit(value)},modifier=Modifier.align(Alignment.End)){
                Text(MatsuText.send(zh),color=if(value!=0)ink else muted)
            }
        }
    }
}
