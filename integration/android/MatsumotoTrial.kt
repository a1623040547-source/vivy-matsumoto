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

private val trialInk = MatsuTone.ink
private val sheet = RoundedCornerShape(16.dp)

@Composable
internal fun SplitTrial(plan:JSONObject, trial:JSONArray?, zh:Boolean, save:(JSONArray)->Unit) {
    val rows=plan.getJSONArray("rows")
    val original=List(rows.length()){rows.getJSONObject(it).getInt("n")}
    val counts=if(trial==null)original else List(rows.length()){trial.getInt(it)}
    val total=plan.getInt("total")
    val cost=counts.sumOf { it*it }
    val delta=cost-plan.getInt("cost")
    var from by remember(counts) { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth().background(MatsuTone.soft,sheet).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(MatsuText.split(zh)+"  ·  "+total,color=trialInk,fontWeight=FontWeight.Bold)
        Text(if(from<0)MatsuText.move_unit(zh)
            else MatsuText.destination(zh))
        counts.forEachIndexed { i,n ->
            val row=rows.getJSONObject(i)
            val cap=row.getInt("cap")
            val selected=from==i
            val enabled=selected || if(from<0)n>0 else n<cap
            Column(Modifier.fillMaxWidth().background(if(selected)trialInk else Color.White,sheet)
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
                }.heightIn(min=56.dp).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    val ink=if(selected)Color.White else trialInk
                    Text(row.getString("name"),Modifier.weight(1f),color=ink)
                    Text("$n / $cap",color=ink,fontWeight=FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(4.dp).background(MatsuTone.line,sheet)){
                    Box(Modifier.fillMaxWidth(n.toFloat()/total).fillMaxHeight().background(if(selected) MatsuTone.muted else trialInk,sheet))
                }
            }
        }
        Text(MatsuText.squared_load(zh)+" $cost  ·  "+if(delta==0)MatsuText.minimum(zh) else MatsuText.above_minimum(zh,delta),color=trialInk)
        SkillNote(MatsuText.trial_saved(zh))
        if(counts!=original || from>=0) TextButton(onClick={from=-1;save(JSONArray(original))}){
            Text(MatsuText.reset_trial(zh))
        }
    }
}

@Composable
internal fun DirectionSurvey(report:JSONObject,choice:String,zh:Boolean,select:(String)->Unit){
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(MatsuTone.paper,sheet).padding(10.dp)){
        TextButton(onClick={open=!open}){
            Text(if(open)MatsuText.hide_alternatives(zh) else MatsuText.compare_alternatives(zh),color=MatsuTone.muted)
        }
        if(open){
            SkillNote(MatsuText.optional(zh))
            listOf("A","B","C").forEach { key ->
                OutlinedButton(onClick={select(if(key==choice)"" else key)},modifier=Modifier.fillMaxWidth()){
                    Text((if(key==choice)"✓ " else "")+key+"  "+report.getString(key.lowercase()),color=trialInk)
                }
            }
        }
    }
}
