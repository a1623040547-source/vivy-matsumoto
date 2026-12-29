package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

/** The device conversation already contains the user turns and receipts.
 * Join them only on request. Never promote a receipt or a poll to a user fact. */
internal object ProjectEvidence {
    private fun typed(row:JSONObject)=!row.has("shared") && !row.has("shareId") &&
        !row.has("event") && !row.has("scheduled") && !row.optBoolean("generatedInput")

    fun recent(state:JSONObject,rows:JSONArray,project:String,origin:String,query:String):JSONArray {
        require(state.optBoolean("enabled") && project.isNotBlank() && query.isNotBlank() && query.length<=80)
        val items=(0 until rows.length()).map(rows::getJSONObject)
        val end=items.indexOfFirst{it.optString("uid")==origin && it.optString("preferenceProject")==project && typed(it)}
        require(end>=0)
        val prior=items.take(end)
        val jobs=prior.mapNotNull{it.optJSONObject("event")}
            .filter{it.optString("job").isNotBlank()}.associateBy{it.getString("job")}.values.groupBy{it.optString("sourceUid")}
        val out=JSONArray()
        for(row in prior.asReversed()){
            if(row.optString("preferenceProject")!=project || row.optLong("sent")<=state.optLong("privacyChange") ||
                row.has("event") || row.has("scheduled") || row.has("shared") || row.has("shareId"))continue
            val source=row.getString("uid")
            val records=jobs[source].orEmpty().takeLast(2)
            val body=if(typed(row))row.optString("input") else ""
            val choice=row.optString("choiceSnapshot")
            val at=body.indexOf(query,ignoreCase=true)
            if(at<0 && !choice.contains(query,true) && records.none{it.optString("job")==query})continue
            val item=JSONObject().put("source",source).put("sent",row.getLong("sent"))
            if(body.isNotBlank()){
                val from=(at-48).coerceAtLeast(0)
                item.put("excerpt",body.drop(from).dropWhile{it.isLowSurrogate()}.take(192).dropLastWhile{it.isHighSurrogate()})
            }
            if(choice.isNotBlank())item.put("temporarySelection",choice.take(240).dropLastWhile{it.isHighSurrogate()})
            if(records.isNotEmpty()){
                val receipts=JSONArray()
                for(r in records)receipts.put(JSONObject().put("job",r.getString("job")).put("status",r.optString("status")))
                item.put("receipts",receipts)
            }
            out.put(item)
            if(out.length()==3)break
        }
        return out
    }

    // A separate key for each revision keeps old text out of the foreground projection.
    fun key(scope:String,topic:String,n:Int)="evidence.${scope.length}:$scope:${topic.length}:$topic:$n"

    fun record(state:JSONObject,rows:JSONArray,project:String,source:String,args:JSONObject,now:Long):JSONObject {
        val topic=args.getString("topic")
        val quote=args.getString("quote")
        require(state.optBoolean("enabled") && state.optBoolean("excerpts") && project.isNotBlank() && source.isNotBlank())
        require(topic.matches(Regex("[a-z][a-z0-9_]{0,39}")) && quote.isNotBlank() && quote.length<=160)
        val current=(rows.length()-1 downTo 0).asSequence().map(rows::getJSONObject).first{
            !it.has("event") && !it.has("scheduled") && it.optString("preferenceProject")==project
        }
        val sent=current.getLong("sent")
        require(typed(current) && source==current.getString("uid") && current.getString("input").contains(quote) &&
            sent>maxOf(state.optLong("privacyChange"),state.optLong("excerptChange")) && sent<=now)
        val index=state.optJSONObject("evidence")?:JSONObject()
        val head=index.optJSONObject(topic)
        val previous=head?.getInt("revision")?:0
        check(previous==args.getInt("previous") && (head==null || sent>head.getLong("sent")))
        val updated=JSONObject().put("revision",Math.addExact(previous,1)).put("source",source).put("sent",sent)
        state.put("evidence",index.put(topic,updated))
        return JSONObject(updated.toString()).put("quote",quote)
    }

    fun changes(scope:String,before:JSONObject?,state:JSONObject,topic:String?,write:(String,String?)->Unit){
        val index=state.optJSONObject("evidence")
        before?.keys()?.forEach{old->
            if(index?.has(old)!=true)for(n in 1..before.getJSONObject(old).getInt("revision"))
                write(key(scope,old,n),null)
        }
        if(topic!=null){
            val entry=state.remove("pendingEvidence") as JSONObject
            val n=entry.getInt("revision")
            check(index?.getJSONObject(topic)?.getInt("revision")==n)
            write(key(scope,topic,n),entry.toString())
        }
    }

    fun read(state:JSONObject,topic:String,n:Int,ownerReview:Boolean=false,fetch:(Int)->String?):JSONObject? {
        if((!state.optBoolean("enabled") || !state.optBoolean("excerpts")) && !ownerReview)return null
        val head=state.optJSONObject("evidence")?.optJSONObject(topic)?:return null
        val latest=head.getInt("revision")
        if(n !in 0..latest)return null
        val requested=if(n==0)latest else n
        val row=JSONObject(fetch(requested)?:return null)
        check(row.getInt("revision")==requested)
        if(requested==latest)check(row.getString("source")==head.getString("source"))
        return row.put("status",if(requested==latest)"current" else "superseded")
    }
}
