package app.vivy.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun MatsuAction(symbol:String,label:String,selected:Boolean=false,act:()->Unit) {
    val color=if(selected) MatsuTone.ink else MatsuTone.muted
    IconButton(onClick=act,modifier=Modifier.size(48.dp).semantics { contentDescription=label }) {
        Box(Modifier.size(34.dp).background(if(selected) MatsuTone.soft else Color.Transparent,CircleShape),
            contentAlignment=Alignment.Center) {
            if(symbol=="voice") Canvas(Modifier.size(20.dp)){
                val u=size.width/24f
                val shape=Path().apply{
                    moveTo(2*u,9*u);lineTo(6*u,9*u);lineTo(12*u,4*u);lineTo(12*u,20*u)
                    lineTo(6*u,15*u);lineTo(2*u,15*u);close()
                }
                drawPath(shape,color,style=Stroke(1.8f*u,join=StrokeJoin.Round))
                for(r in listOf(5,9))drawArc(color,-44f,88f,false,Offset((13-r)*u,(12-r)*u),
                    Size(r*2*u,r*2*u),style=Stroke(1.8f*u,cap=StrokeCap.Round))
            } else Glyph(symbol,color,Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun MatsumotoComposer(input:String,zh:Boolean,sending:Boolean,edit:(String)->Unit,
    options:@Composable ()->Unit,send:()->Unit) {
    val ink=MatsuTone.ink
    val ready=input.isNotBlank() || sending
    val hint=if(zh)"发消息给松本" else "Message Matsumoto"
    val label=if(sending){if(zh)"停止回复" else "Stop reply"}else{if(zh)"发送" else "Send"}
    val shape=RoundedCornerShape(28.dp)
    val compact=LocalConfiguration.current.screenHeightDp<500
    Row(Modifier.fillMaxWidth().background(MatsuTone.paper,shape).border(1.dp,Color(0xFFD7D7D7),shape)
        .padding(3.dp),verticalAlignment=Alignment.Bottom) {
        options()
        BasicTextField(value=input,onValueChange=edit,maxLines=if(compact)2 else 5,cursorBrush=SolidColor(ink),
            textStyle=TextStyle(color=ink,fontSize=16.sp,lineHeight=23.sp),
            modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics{contentDescription=hint},
            decorationBox={field->
                Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.CenterStart){
                    if(input.isEmpty())Text(hint,color=MatsuTone.muted,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    field()
                }
            })
        IconButton(onClick=send,enabled=ready,modifier=Modifier.size(48.dp).semantics{contentDescription=label}){
            Box(Modifier.size(36.dp).background(if(ready)ink else MatsuTone.line,CircleShape),
                contentAlignment=Alignment.Center){
                Glyph(if(sending)"stop" else "send",if(ready)Color.White else MatsuTone.muted,Modifier.size(21.dp))
            }
        }
    }
}
