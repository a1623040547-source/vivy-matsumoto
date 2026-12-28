package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private val pine = Color(0xff174d42)
private val sheet = RoundedCornerShape(16.dp)

@Composable
internal fun SplitTrial(plan:JSONObject, trial:JSONArray?, zh:Boolean, save:(JSONArray)->Unit) {
    fun t(en:String,cn:String)=if(zh)cn else en
    val rows=plan.getJSONArray("rows")
    val original=List(rows.length()){rows.getJSONObject(it).getInt("n")}
    val counts=if(trial==null)original else List(rows.length()){trial.getInt(it)}
    val total=plan.getInt("total")
    val cost=counts.sumOf { it*it }
    val delta=cost-plan.getInt("cost")
    var from by remember(counts) { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth().background(Color(0xfffbf3e4),sheet).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(t("Try a different split","试试另一种分法")+"  ·  "+total,color=pine,fontWeight=FontWeight.Bold)
        Text(if(from<0)t("Tap a row to move one unit.","点一行，移出一份。")
            else t("Choose a destination or tap again to cancel.","点接收方，或再点一次取消。"))
        counts.forEachIndexed { i,n ->
            val row=rows.getJSONObject(i)
            val cap=row.getInt("cap")
            val selected=from==i
            val enabled=selected || if(from<0)n>0 else n<cap
            Column(Modifier.fillMaxWidth().background(if(selected)pine else Color.White,sheet)
                .clickable(enabled=enabled){
                    if(from<0) from=i
                    else {
                        if(from!=i) {
                            val next=counts.toMutableList()
                            next[from]--
                            next[i]++
                            save(JSONArray(next))
                        }
                        from=-1
                    }
                }.heightIn(min=54.dp).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    val ink=if(selected)Color.White else pine
                    Text(row.getString("name"),Modifier.weight(1f),color=ink)
                    Text("$n / $cap",color=ink,fontWeight=FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(Color(0xffdae6e1),sheet)){
                    Box(Modifier.fillMaxWidth(n.toFloat()/total).fillMaxHeight().background(Color(0xffdc7e46),sheet))
                }
            }
        }
        Text(t("Squared load","份额平方和")+" $cost  ·  "+if(delta==0)t("Minimum for these caps","当前上限下已最小") else t("+$delta above minimum","比最小值高 $delta"),color=pine)
        SkillNote(t("Saved as a project trial. The report stays unchanged.","试算只保存在本机当前工程，不改原报告。"))
        if(counts!=original || from>=0) TextButton(onClick={from=-1;save(JSONArray(original))}){
            Text(t("Reset trial","恢复原方案"))
        }
    }
}

@Composable
internal fun DirectionSurvey(report:JSONObject,choice:String,zh:Boolean,select:(String)->Unit){
    fun t(en:String,cn:String)=if(zh)cn else en
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(Color(0xffeaf1ed),sheet).padding(10.dp)){
        TextButton(onClick={open=!open}){
            Text(t("What next?","想往哪走？")+"  ·  "+choice.ifEmpty{t("Optional","可跳过")}+if(open)"  −" else "  +",color=pine)
        }
        if(open){
            SkillNote(t("Shared with this project's agent. Tap again to undo.","当前工程的 Agent 可见，再点一次撤回。"))
            listOf("A","B","C").forEach { key ->
                OutlinedButton(onClick={select(if(key==choice)"" else key)},modifier=Modifier.fillMaxWidth()){
                    Text((if(key==choice)"✓ " else "")+key+"  "+report.getString(key.lowercase()),color=pine)
                }
            }
        }
    }
}
