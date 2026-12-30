package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

/** Closed vocabulary. Never persist a quote or an inferred identity in this index. */
internal object PreferenceIndex {
    val fields=mapOf("units" to setOf("metric","imperial"),
        "clock" to setOf("12h","24h"),"layout" to setOf("prose","list","table"))
    const val PERSONAL="personal.preferences"

    fun scheduledRefresh(state:JSONObject,thread:String,schedule:Int):Boolean =
        schedule>=0 && thread.isNotBlank() && state.optBoolean("allowed") &&
            state.optString("owner")==thread && state.optInt("schedule",-1)==schedule &&
            state.optString("cycle").isNotBlank()

    fun change(profile:JSONObject,local:JSONObject,rows:JSONArray,project:String,origin:String,
               request:JSONObject,now:Long):JSONObject {
        require(project.isNotBlank() && origin.isNotBlank() && local.optBoolean("enabled"))
        val field=request.getString("field")
        val value=request.getString("value")
        val allowed=fields.getValue(field)
        require(value in allowed || value=="forget")
        val message=(rows.length()-1 downTo 0).asSequence().map(rows::getJSONObject).first{
            !it.has("event") && !it.has("scheduled") && it.optString("preferenceProject")==project
        }
        val quote=request.getString("quote")
        val sent=message.getLong("sent")
        require(!message.has("shareId") && !message.has("shared") && !message.optBoolean("generatedInput") &&
            origin==message.getString("uid") && quote.isNotBlank() && quote.length<=160 &&
            message.getString("input").contains(quote) && sent<=now &&
            sent>maxOf(local.optLong("privacyChange"),profile.optLong("privacyChange")))
        val removed=profile.optJSONObject("preferenceRemovals")
        require(sent>(removed?.optLong(field)?:0L))
        val index=profile.optJSONObject("preferences")?:JSONObject()
        val old=index.optJSONObject(field)
        if(old!=null){
            if(old.getString("source")==origin && old.getString("value")==value)return old
            check(sent>old.getLong("sent") && origin!=old.getString("source"))
        }
        if(value=="forget"){
            erase(profile,field,sent)
            return JSONObject().put("removed",true)
        }
        val item=JSONObject().put("source",origin).put("sent",sent).put("value",value)
            .put("revision",Math.addExact(old?.getInt("revision")?:0,1))
        removed?.remove(field)
        if(removed?.length()==0)profile.remove("preferenceRemovals")
        profile.put("preferences",index.put(field,item))
        return item
    }

    // Deletion may precede an older write from a concurrent project. Keep only
    // the field's cutoff, even for an empty profile. Other settings stay independent.
    private fun erase(profile:JSONObject,field:String,at:Long){
        val index=profile.optJSONObject("preferences")
        index?.remove(field)
        if(index?.length()==0)profile.remove("preferences")
        val removed=profile.optJSONObject("preferenceRemovals")?:JSONObject()
        profile.put("preferenceRemovals",removed.put(field,at))
    }

    // A confirmed import is local evidence, never a message or grant from another device.
    fun restore(local:JSONObject,data:JSONObject,settings:JSONObject,records:Boolean,now:Long){
        if(records){
            for(key in listOf("round","choice","feedback","votes","model","report","checks","trialCounts","sourceRevision"))
                local.remove(key)
            for(key in listOf("round","choice","feedback","votes"))local.put(key,data.get(key))
        }
        val source="heartseed:"+java.util.UUID.randomUUID()
        val index=local.optJSONObject("preferences")?:JSONObject()
        for(field in settings.keys()){
            val style=field=="style"
            val key=if(style)"mode" else "value"
            val value=settings.getString(field)
            require(if(style)value in setOf("brief","plain","detailed") else value in fields.getValue(field))
            val old=if(style)local.optJSONObject("communication") else index.optJSONObject(field)
            if(old?.optString(key)==value && old.optInt("revision")>0)continue
            val row=JSONObject().put(key,value).put("source",source).put("sent",now)
                .put("revision",Math.addExact(old?.optInt("revision")?:0,1))
            if(style)local.put("communication",row.put("at",now))
            else local.put("preferences",index.put(field,row))
        }
        local.remove("pendingCheck")
        local.remove("forecast")
        local.put("enabled",false).put("restored",true).put("privacyChange",now)
    }

    fun effective(local:JSONObject,shared:JSONObject):JSONObject {
        val out=JSONObject()
        if(!local.optBoolean("enabled"))return out
        for(field in fields.keys){
            val project=local.optJSONObject("preferences")?.optJSONObject(field)
            val item=project?:shared.optJSONObject("preferences")?.optJSONObject(field)?:continue
            if(item.optString("value") !in fields.getValue(field))continue
            out.put(field,JSONObject().put("value",item.getString("value"))
                .put("audience",if(project==null)"personal" else "project").put("revision",item.getInt("revision")))
        }
        return out
    }

    fun current(profile:JSONObject,field:String):JSONObject? =
        if(field=="style")profile.optJSONObject("communication")
        else profile.optJSONObject("preferences")?.optJSONObject(field)

    fun value(row:JSONObject,field:String)=row.getString(if(field=="style")"mode" else "value")

    // Owner actions are local evidence. Never reuse a message as the source of a correction.
    fun correct(profile:JSONObject,field:String,expected:JSONObject,previous:JSONObject?,now:Long){
        val head=checkNotNull(current(profile,field))
        val revision=head.optInt("revision")
        check(head.optString("source")==expected.optString("source") && revision==expected.optInt("revision") &&
            value(head,field)==value(expected,field))
        if(previous==null){
            if(field=="style")profile.put("privacyChange",now).remove("communication")
            else erase(profile,field,now)
            return
        }
        require(revision>1 && previous.getInt("revision")==revision-1)
        val restored=value(previous,field)
        require(restored in (if(field=="style")setOf("brief","plain","detailed") else fields.getValue(field)))
        val item=JSONObject().put("sent",now).put("source","review:"+java.util.UUID.randomUUID())
            .put("revision",Math.addExact(revision,1)).put("restoredFrom",revision-1)
        if(field=="style")profile.put("communication",item.put("at",now).put("mode",restored))
        else profile.getJSONObject("preferences").put(field,item.put("value",restored))
    }

    fun key(scope:String,field:String,n:Int)="pref.${scope.length}:$scope:$field:$n"
    fun archive(scope:String,before:JSONObject?,after:JSONObject?,write:(String,String?)->Unit){
        for(field in fields.keys){
            val old=before?.optJSONObject(field)?:continue
            val n=old.getInt("revision")
            val current=after?.optJSONObject(field)
            if(current==null)for(i in 1 until n)write(key(scope,field,i),null)
            else if(current.getInt("revision")!=n){
                check(current.getInt("revision")==n+1)
                write(key(scope,field,n),old.toString())
            }
        }
    }
}
