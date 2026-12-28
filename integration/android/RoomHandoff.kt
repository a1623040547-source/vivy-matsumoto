package app.vivy.android

import android.content.SharedPreferences
import org.json.JSONObject
import java.util.UUID

/**
 * Private integration only. A reservation does not imply a running executor.
 * Origin and target must be resolved by the caller before this boundary.
 */
internal class RoomHandoff(private val port:RoomPort, private val prefs:SharedPreferences, private val scopeKey:String) {
    companion object {
        // Only the selected legacy room may move, together with its order identity.
        // Do not combine old transcripts or import another chat's draft.
        fun deviceKey(prefs:SharedPreferences,legacy:String):String=synchronized(prefs){
            val key="conversation.device"
            if(!prefs.contains(key)){
                val editor=prefs.edit().putString(key,"[]")
                for((from,to) in listOf(legacy to key,"$legacy.draft" to "$key.draft","orders.room.$legacy" to "orders.room.$key"))
                    prefs.getString(from,null)?.let{editor.putString(to,it).remove(from)}
                check(editor.commit())
            }
            key
        }
    }

    private val room=synchronized(prefs){
        prefs.getString("orders.room.$scopeKey",null) ?: UUID.randomUUID().toString().also{
            check(prefs.edit().putString("orders.room.$scopeKey",it).commit())
        }
    }

    suspend fun resolve(origin:JSONObject,correction:JSONObject?,explicitPath:String):RoomIntent? {
        if(explicitPath.isBlank() || !port.current())return null
        val source=JSONObject(origin.toString())
        val change=correction?.let{JSONObject(it.toString())}
        val target=if(explicitPath.startsWith("/"))port.resolveTarget(explicitPath)?.takeIf{it.optString("path")==explicitPath}
            else port.resolveProjectName(explicitPath,source.getString("input"))?.takeIf{it.optString("name").trim().equals(explicitPath,true)}
        if(target==null || !target.optString("path").startsWith("/local/"))return null
        return RoomIntent.bind(room,source,change,target.getString("path"),target)
    }

    private fun key(order:RoomIntent):String{
        require(order.room==room && port.current())
        return "orders.$room."+order.source
    }

    // Persist identity across process death. A fresh lookup cannot replace a known
    // execution with a different thread or move an accepted order back to pending.
    private fun record(order:RoomIntent,response:JSONObject,previous:RoomIntent.Receipt?=null):RoomIntent.Receipt =
        synchronized(prefs){
            val slot=key(order)
            val entry=JSONObject(checkNotNull(prefs.getString(slot,null)))
            val saved=entry.optJSONObject("receipt")?.let{RoomIntent.Receipt(it.getString("thread"),it.getString("job"),it.getString("status"))}
            if(previous!=null)order.verify(response,port.thread,previous)
            val receipt=order.verify(response,port.thread,saved)
            if(saved!=receipt){
                val compact=JSONObject().put("thread",receipt.thread).put("job",receipt.job).put("status",receipt.status)
                entry.put("receipt",compact)
                check(prefs.edit().putString(slot,entry.toString()).commit())
            }
            receipt
        }

    /** A durable local claim precedes any suspension. Unknown outcomes are lookup-only. */
    suspend fun reserveOnce(order:RoomIntent,assignment:String):RoomIntent.Receipt? {
        require(assignment.isNotBlank() && assignment.length<=4000)
        val slot=key(order)
        val claimed=synchronized(prefs){
            if(prefs.contains(slot))false else {
                val entry=JSONObject().put("sourceUid",order.source).put("goal",order.goal)
                    .put("target",order.target()).put("correctionUid",order.correctionUid)
                    .put("correction",order.correction)
                check(prefs.edit().putString(slot,entry.toString()).commit())
                true
            }
        }
        if(!claimed)return recover(order)
        val found=port.lookup(room,order.source)
        if(found!=null)return record(order,found)
        val response=port.reserve(room,order.source,order.goal,order.target(),assignment,
            order.correctionUid,order.correction)
        return record(order,response)
    }

    fun restore(source:String):RoomIntent?{
        val entry=prefs.getString("orders.$room.$source",null)?.let(::JSONObject) ?: return null
        require(entry.getString("sourceUid")==source)
        val original=JSONObject().put("uid",source).put("input",entry.getString("goal"))
        val correction=entry.optString("correctionUid").takeIf{it.isNotBlank()}?.let{
            JSONObject().put("uid",it).put("input",entry.getString("correction"))
        }
        val target=entry.getJSONObject("target")
        return RoomIntent.bind(room,original,correction,target.getString("path"),target)
    }

    suspend fun recover(order:RoomIntent,previous:RoomIntent.Receipt?=null):RoomIntent.Receipt? {
        key(order)
        val saved=restore(order.source) ?: return null
        require(saved.goal==order.goal && saved.path==order.path && saved.id==order.id &&
            saved.revision==order.revision && saved.correctionUid==order.correctionUid && saved.correction==order.correction)
        return port.lookup(room,order.source)?.let{record(order,it,previous)}
    }

    // Private caller must supply the isolated host. A lost wake-up response is
    // reconciled by lookup only. Never replace the original request or job.
    suspend fun dispatchOnce(order:RoomIntent,reservation:RoomIntent.Receipt):RoomIntent.Observation? {
        val current=recover(order,reservation) ?: return null
        if(current.status!="pending")return observe(order,current)
        val claim="dispatch."+key(order)
        val first=synchronized(prefs){
            if(prefs.contains(claim)){
                check(prefs.getString(claim,null)==current.job)
                false
            }else{
                check(prefs.edit().putString(claim,current.job).commit())
                true
            }
        }
        if(!first)return observe(order,current)
        val response=port.dispatch(room,order.source,current.job)
        val next=record(order,response,current)
        return order.observe(response,port.thread,next)
    }

    suspend fun observe(order:RoomIntent,previous:RoomIntent.Receipt):RoomIntent.Observation? {
        key(order)
        val response=port.lookup(room,order.source) ?: return null
        val current=record(order,response,previous)
        return order.observe(response,port.thread,current)
    }

    suspend fun readback(source:String,goal:String):JSONObject? {
        val order=restore(source)?.takeIf{it.goal==goal} ?: return null
        val receipt=recover(order)?.takeIf{it.status=="accepted"} ?: return null
        val doc=port.readResult(room,source,receipt.job) ?: return null
        return order.checked(doc)
    }

    // A previous failure may have been an interruption. Only an exact,
    // already accepted receipt can resume observation. Never reserve or wake it.
    suspend fun recheckFailure(source:String,goal:String):RoomIntent.Observation? {
        val order=restore(source)?.takeIf{it.goal==goal} ?: return null
        val saved=prefs.getString(key(order),null)?.let(::JSONObject)?.optJSONObject("receipt") ?: return null
        if(saved.optString("status")!="accepted")return null
        return observe(order,RoomIntent.Receipt(saved.getString("thread"),saved.getString("job"),"accepted"))
    }

    suspend fun refresh(source:String,goal:String,stop:Boolean=false):RoomIntent.Phase {
        val order=restore(source) ?: return RoomIntent.Phase.UNRESOLVED
        require(order.goal==goal)
        val receipt=recover(order) ?: return RoomIntent.Phase.UNKNOWN
        if(!stop && receipt.status=="pending" && !prefs.contains("dispatch."+key(order))){
            val current=port.resolveTarget(order.path) ?: return RoomIntent.Phase.UNKNOWN
            if(current.optString("revision")!=order.revision || current.optString("id")!=order.id ||
                current.optString("path")!=order.path)return RoomIntent.Phase.UNKNOWN
            return dispatchOnce(order,receipt)?.phase() ?: RoomIntent.Phase.UNKNOWN
        }
        if(stop){
            if(receipt.status=="pending")cancel(order,receipt)
            else if(receipt.status=="accepted")port.stopRunning(room,source,receipt.job)
        }
        return observe(order,receipt)?.phase() ?: RoomIntent.Phase.UNKNOWN
    }

    suspend fun cancel(order:RoomIntent,previous:RoomIntent.Receipt?):RoomIntent.Receipt? {
        val current=recover(order,previous)
        if(current!=null && current.status!="pending")return current
        val entry=JSONObject(checkNotNull(prefs.getString(key(order),null)))
        val known=entry.optJSONObject("receipt")
        if(current==null && known!=null)return null
        port.cancelPending(room,order.source,current?.job.orEmpty())
        return recover(order,current)
    }
}
