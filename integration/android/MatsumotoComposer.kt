package app.vivy.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun MatsumotoComposer(input:String,zh:Boolean,sending:Boolean,edit:(String)->Unit,
    options:@Composable ()->Unit,send:()->Unit) {
    val ink=MaterialTheme.colorScheme.onSurface
    val ready=input.isNotBlank() || sending
    val hint=if(zh)"说点什么…" else "Message Matsumoto"
    val label=if(sending){if(zh)"停止回复" else "Stop reply"}else{if(zh)"发送" else "Send"}
    Row(Modifier.fillMaxWidth().background(ink.copy(alpha=.055f),RoundedCornerShape(26.dp))
        .padding(horizontal=3.dp,vertical=2.dp),verticalAlignment=Alignment.Bottom) {
        options()
        BasicTextField(value=input,onValueChange=edit,maxLines=5,cursorBrush=SolidColor(ink),
            textStyle=TextStyle(color=ink,fontSize=16.sp,lineHeight=22.sp),
            modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics{contentDescription=hint},
            decorationBox={field->
                Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.CenterStart){
                    if(input.isEmpty())Text(hint,color=ink.copy(alpha=.56f),fontSize=15.sp)
                    field()
                }
            })
        IconButton(onClick=send,enabled=ready,modifier=Modifier.size(48.dp).semantics{contentDescription=label}){
            Box(Modifier.size(35.dp).background(if(ready)Color(0xff185448) else ink.copy(alpha=.09f),CircleShape),
                contentAlignment=Alignment.Center){
                Glyph(if(sending)"stop" else "send",if(ready)Color.White else ink.copy(alpha=.4f),Modifier.size(21.dp))
            }
        }
    }
}
