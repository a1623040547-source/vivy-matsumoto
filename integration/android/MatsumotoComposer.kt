package app.vivy.android

import androidx.compose.foundation.*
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
            Glyph(symbol,color,Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MatsumotoComposer(input:String,zh:Boolean,edit:(String)->Unit,
    send:()->Unit,feedback:Boolean=false,hasFiles:Boolean=false,enabled:Boolean=true,voice:VoiceControls?=null,attach:(@Composable ()->Unit)?=null) {
    val ink=MatsuTone.ink
    val ready=enabled && (input.isNotBlank() || hasFiles || feedback)
    val hint=if(feedback)MatsuText.add_comment(zh) else MatsuText.message(zh)
    val label=MatsuText.send(zh)
    val shape=RoundedCornerShape(28.dp)
    val compact=LocalConfiguration.current.screenHeightDp<500
    VoiceSurface(voice, Modifier.fillMaxWidth().background(MatsuTone.paper,shape).border(1.dp,Color(0xFFD7D7D7),shape)
        .padding(3.dp)) {
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom) {
        if(attach==null)Spacer(Modifier.width(14.dp)) else attach()
        BasicTextField(value=input,onValueChange=edit,maxLines=if(compact)2 else 5,cursorBrush=SolidColor(ink),
            textStyle=TextStyle(color=ink,fontSize=16.sp,lineHeight=23.sp),
            modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics{contentDescription=hint},
            decorationBox={field->
                Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.CenterStart){
                    if(input.isEmpty())Text(hint,color=MatsuTone.muted,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    field()
                }
            })
        voice?.mic?.invoke()
        IconButton(onClick=send,enabled=ready,modifier=Modifier.size(48.dp).semantics{contentDescription=label}){
            Box(Modifier.size(36.dp).background(if(ready)ink else MatsuTone.line,CircleShape),
                contentAlignment=Alignment.Center){
                Glyph("send",if(ready)Color.White else MatsuTone.muted,Modifier.size(21.dp))
            }
        }
    }
    }
}
