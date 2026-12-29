package app.vivy.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import org.json.JSONObject

@Composable
internal fun MatsumotoArtifact(reply:String,events:JSONObject?,zh:Boolean,record:(String,Int)->Unit) {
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
    fun t(en:String,cn:String)=if(zh)cn else en
    Column(Modifier.fillMaxWidth()){
        if(fold) TextButton(onClick={notes=!notes}){
            Text(if(notes)t("Hide notes","收起说明") else t("Draft · Notes and limitations","草稿 · 查看说明和限制"),color=ink)
        }
        if(total>0){
            val done=items.indices.count{items[it].kind=="check" && value(it)==1}
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                Text(if(done==total)t("Completed","全部完成") else t("Checklist","清单"),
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
                "text" -> if(i!=0 || !fold || notes) SelectionContainer {
                    NoteBody(title.replace("**",""))
                }
                "poll" -> {
                    var open by remember(id){ mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){open=!open}.heightIn(min=48.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium,color=ink)
                        Text(if(open)t("Close","收起") else item.fields.getOrNull(choice.takeIf{it>0}?:-1)?.take(16)
                            ?:t("Choose","选择"),Modifier.weight(0.45f),color=muted)
                    }
                    if(open){
                        item.fields.drop(1).forEachIndexed { index,label->
                            val chosen=choice==index+1
                            Row(Modifier.fillMaxWidth().toggleable(chosen,role=Role.Checkbox){
                                record(id,if(chosen)0 else index+1)
                            }.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                                Text(label,Modifier.weight(1f),color=ink)
                                Box(Modifier.size(24.dp),contentAlignment=Alignment.Center){
                                    if(chosen)Glyph("check",ink,Modifier.size(20.dp))
                                }
                            }
                        }
                        Text(t("Tap again to undo. This answer stays with this question.","只回答这道题，再点一次可撤回。"),fontSize=13.sp,color=muted)
                    }
                }
                "flip" -> {
                    val shape=RoundedCornerShape(16.dp)
                    Row(Modifier.padding(vertical=4.dp).fillMaxWidth().clip(shape).border(1.dp,MatsuTone.line,shape)
                        .semantics { stateDescription=if(active)t("Back","背面") else t("Front","正面") }
                        .clickable(role=Role.Button,onClickLabel=t("Flip","翻面")){record(id,if(active)0 else 1)}
                        .heightIn(min=60.dp).padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(if(active)item.fields[1] else title,Modifier.weight(1f),color=ink,lineHeight=24.sp)
                        Glyph("layers",muted,Modifier.size(20.dp))
                    }
                }
                else -> {
                    Row(Modifier.fillMaxWidth().toggleable(active,role=Role.Checkbox){record(id,if(it)1 else 0)}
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

@Composable
internal fun NoteBody(body:String){
    val blocks=remember(body){noteBlocks(body)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        for(block in blocks){
            if(block.rows.isEmpty()){
                val formatted=remember(block.text){
                    buildAnnotatedString {
                        if("```" in body || "~~~" in body)append(block.text)
                        else block.text.lines().forEachIndexed { i,line ->
                            if(i>0)append("\n")
                            val title=Regex("^#{1,3} +(.+)$").matchEntire(line)
                            if(title!=null)withStyle(SpanStyle(fontSize=if(line.startsWith("# "))19.sp else 16.sp,fontWeight=FontWeight.SemiBold)){
                                append(title.groupValues[1])
                            }else{
                                val text=if(line.startsWith("- "))"• "+line.drop(2) else line
                                var offset=0
                                for(span in Regex("""\*\*([^*]+)\*\*""").findAll(text)){
                                    append(text.substring(offset,span.range.first))
                                    withStyle(SpanStyle(fontWeight=FontWeight.SemiBold)){append(span.groupValues[1])}
                                    offset=span.range.last+1
                                }
                                append(text.substring(offset))
                            }
                        }
                    }
                }
                Text(formatted,color=MatsuTone.ink,fontSize=16.sp,lineHeight=24.sp)
                continue
            }
            val labels=block.rows.first()
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val stack=labels.size>3 || labels.size*90*androidx.compose.ui.platform.LocalDensity.current.fontScale>maxWidth.value ||
                    block.rows.flatten().any{it.length>24}
                Column {
                    if(stack){
                        for(row in block.rows.drop(1)){
                            HorizontalDivider(color=MatsuTone.line)
                            Column(Modifier.padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                row.forEachIndexed{index,value->
                                    Text(labels[index],fontSize=13.sp,lineHeight=18.sp,color=MatsuTone.muted)
                                    Text(value,fontSize=16.sp,lineHeight=22.sp,color=MatsuTone.ink)
                                }
                            }
                        }
                    }else{
                        block.rows.forEachIndexed{index,row->
                            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                row.forEach{cell->
                                    Text(cell,Modifier.weight(1f),fontSize=if(index==0)14.sp else 16.sp,
                                        fontWeight=if(index==0)FontWeight.Medium else FontWeight.Normal,
                                        lineHeight=21.sp,color=if(index==0)MatsuTone.muted else MatsuTone.ink)
                                }
                            }
                            HorizontalDivider(color=MatsuTone.line)
                        }
                    }
                }
            }
        }
    }
}
