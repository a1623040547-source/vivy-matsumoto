package app.vivy.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal object ShareDrafts {
    fun unsent(messages:JSONArray,draft:JSONObject?)=draft?.takeIf{d->
        (d.optJSONArray("attachments")?.length()?:0) in 1..6 && d.optString("id").isNotEmpty() &&
            (0 until messages.length()).none{messages.getJSONObject(it).optString("shareId")==d.optString("id")}
    }

    fun find(queue:JSONArray,id:String)=(0 until queue.length()).firstOrNull {
        queue.getJSONObject(it).getString("id")==id
    }
    fun append(queue:JSONArray,item:JSONObject):JSONArray {
        val id=item.getString("id")
        require(UUID.fromString(id).toString()==id)
        if(find(queue,id)!=null)return queue
        val files=item.optJSONArray("attachments")?:JSONArray()
        val text=item.optString("text")
        require(files.length()<=6 && text.length<=1600 && (text.isNotBlank() || files.length()>0))
        val names=JSONArray()
        for(i in 0 until files.length()){
            val file=files.getJSONObject(i)
            names.put(JSONObject().put("name",file.optString("name").replace(Regex("[\\p{Cc}\\p{Cf}]"),"").take(100))
                .put("format",file.optString("format").take(16)).put("size",file.optLong("size",-1)))
        }
        // Keep display metadata only. File grants and opaque tool references belong to the host.
        return JSONArray(queue.toString()).put(JSONObject().put("id",id).put("text",text)
            .put("source",item.optString("source").take(64)).put("files",names))
    }
    fun remove(queue:JSONArray,id:String)=JSONArray(queue.toString()).also { copy->
        find(copy,id)?.let{copy.remove(it)}
    }
}

@Composable internal fun ShareStrip(item:JSONObject,zh:Boolean,discard:(()->Unit)?=null){
    val files=item.getJSONArray("files")
    val source=if(item.optString("source")=="android.share")"Android" else ""
    Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
        Glyph(if(files.length()>0)"file" else "share",MatsuTone.muted,Modifier.size(18.dp))
        Column(Modifier.weight(1f).padding(horizontal=10.dp,vertical=6.dp)){
            Text((MatsuText.shared(zh))+(if(source.isEmpty())"" else " · $source"),
                fontSize=13.sp,color=MatsuTone.muted,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(files.length()>0) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                for(i in 0 until files.length()){
                    val f=files.getJSONObject(i)
                    val size=f.optLong("size",-1)
                    Text(f.optString("name").ifBlank{MatsuText.file(zh)}+when{
                        size<0->""
                        size<1024->" · $size B"
                        else->" · ${size/1024} KB"
                    },color=MatsuTone.ink,fontSize=14.sp,maxLines=1)
                }
            }
        }
        if(discard!=null) MatsuAction("close",MatsuText.remove_share(zh),act=discard)
    }
}
