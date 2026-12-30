package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable internal fun ReplyStatus(context:String,status:String,open:(()->Unit)?=null) {
    val shape=RoundedCornerShape(14.dp)
    val style=if(open==null)Modifier else Modifier.clip(shape).background(MatsuTone.soft).clickable(onClick=open)
    Row(Modifier.padding(start=46.dp,end=12.dp).then(style).heightIn(min=48.dp)
        .padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f,fill=false)){
            if(context.isNotBlank())Text(context,color=MatsuTone.muted,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(status,color=if(open==null)MatsuTone.muted else MatsuTone.ink,fontSize=14.sp,lineHeight=20.sp)
        }
        if(open!=null){
            Spacer(Modifier.width(10.dp))
            Text("›",color=MatsuTone.ink,fontSize=20.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ReplyRecovery(row:JSONObject,context:String,room:String,port:RoomPort,zh:Boolean,
    editable:Boolean,onEdit:()->Unit,onConnect:()->Unit,onReceipt:(JSONObject,String)->Unit){
    val uid=row.getString("uid")
    val event=row.optJSONObject("event")
    val issue=row.optString("connectionIssue")
    val connection=issue in setOf("auth","model_unavailable","original_connection")
    val edit=event==null && !row.has("job") && (issue=="citation" || row.has("shareId"))
    val detail=when(issue){
        "citation"->MatsuText.changed_reference
        "original_connection"->MatsuText.original_connection
        "core_timeout"->MatsuText.local_timeout
        "auth"->MatsuText.access_denied
        "model_unavailable"->MatsuText.unsupported_model
        "network"->MatsuText.network_error
        "timeout"->MatsuText.timeout
        else->if(edit)MatsuText.edit_help else MatsuText.check_help
    }
    val label=when{
        connection->MatsuText.needs_connection
        edit->MatsuText.edit_unsent
        event!=null->MatsuText.unknown_result
        else->MatsuText.interrupted
    }
    if((edit && !editable) || (event!=null && MatsuRecovery.origin(event)==null) ||
        (MatsumotoDialogue.staleFeedback(row) && row.optBoolean("feedbackOnly"))){
        ReplyStatus(context,if(issue=="citation")MatsuText.changed_reference(zh) else MatsuText.missing_result(zh))
        return
    }
    var open by remember(uid,room,issue){mutableStateOf(false)}
    ReplyStatus(context,label(zh)){open=true}
    if(!open)return
    val scope=rememberCoroutineScope()
    var checking by remember{mutableStateOf(false)}
    var outcome by remember{mutableStateOf<MatsuText?>(null)}
    val resume=outcome==MatsuText.check_paused
    val action=when{
        connection->when(issue){
            "original_connection"->MatsuText.switch_connection
            "model_unavailable"->MatsuText.choose_model
            else->MatsuText.reconnect
        }
        edit->MatsuText.edit_unsent
        resume->MatsuText.resume
        else->MatsuText.check_result
    }
    ModalBottomSheet(onDismissRequest={open=false},containerColor=MatsuTone.paper,contentColor=MatsuTone.ink){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)){
            Text(label(zh),style=MaterialTheme.typography.titleLarge)
            if(context.isNotBlank())Text(context,color=MatsuTone.muted,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text((outcome?:detail)(zh),Modifier.padding(vertical=18.dp))
            Button(enabled=!checking,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
                colors=ButtonDefaults.buttonColors(containerColor=MatsuTone.ink,contentColor=MatsuTone.paper),
                onClick={
                    if(checking || !port.attachedHere())return@Button
                    when{
                        connection->{open=false;onConnect()}
                        edit->{open=false;onEdit()}
                        else->{
                            checking=true
                            scope.launch {
                                try {
                                    if(event!=null){
                                        val origin=checkNotNull(MatsuRecovery.origin(event))
                                        outcome=MatsuRecovery.progress(event,port.lookup(room,origin))
                                    }else{
                                        val r=checkNotNull(port.agentTurn(room,uid))
                                        val state=MatsumotoDialogue.validate(row,r)
                                        if(!port.attachedHere())return@launch
                                        when{
                                            state in setOf("done","cancelled","active")->{open=false;onReceipt(r,state)}
                                            MatsuRecovery.canResume(row,r)->if(resume){open=false;onReceipt(r,"retry")}
                                                else outcome=MatsuText.check_paused
                                            else->outcome=MatsuText.unknown_result
                                        }
                                    }
                                }catch(c:CancellationException){throw c}
                                catch(_:Exception){outcome=MatsuText.missing_result}
                                finally{checking=false}
                            }
                        }
                    }
                }) { Text((if(checking)MatsuText.check_pending else action)(zh)) }
            TextButton(onClick={open=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){
                Text(MatsuText.back_chat(zh),color=MatsuTone.ink)
            }
        }
    }
}
