package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

/**
 * Read-only projection for a single foreground conversation. The host owns jobs,
 * authorization and persistence. Supply fresh trusted snapshots, never model text.
 */
internal class MatsumotoContext(val project:String,val room:String) {
    init { require(project.isNotBlank() && room.isNotBlank()) }
    data class Binding(val project:String,val room:String,val source:String,val goal:String,
        val target:String,val base:String,val thread:String,val job:String,val turn:Long)
    enum class State(val fact:String) {
        QUEUED("Waiting to start."),
        RUNNING("In progress. No confirmed result yet."),
        STOPPED("Stopped. Do not restart."),
        FAILED("The attempt failed. No confirmed result."),
        FINISHED("The run ended. Output not yet verified.")
    }
    data class Evidence(val binding:Binding,val state:State,val outputRevision:String?=null)
    // Supplied separately after checking the file against the current project revision.
    data class VerifiedOutput(val binding:Binding,val revision:String)
    data class Preference(val project:String,val snapshot:JSONObject)
    data class Transcript(val project:String,val room:String,val rows:JSONArray)

    // Select by an explicit reference or the immediately preceding message only.
    // A background completion must never take over the current topic.
    fun prepare(transcript:Transcript,body:String,bindings:List<Binding>,focus:String?=null,
                observations:List<Evidence>,readback:VerifiedOutput?=null,preferences:()->Preference?,asset:(String)->String?):MatsumotoDialogue.Turn {
        require(transcript.project==project && transcript.room==room)
        val rows=transcript.rows
        val local=bindings.filter{it.project==project && it.room==room}
        val ids=local.map{it.source}.toSet()
        val last=rows.optJSONObject(rows.length()-1)
        val selected=focus ?: last?.optString("uid")?.takeIf{it in ids}
            ?: last?.optString("related")?.takeIf{it in ids}
        val bound=local.singleOrNull{it.source==selected}
        val recent=JSONArray()
        var origin:JSONObject?=null
        var count=0
        for(i in 0 until rows.length()){
            val row=rows.getJSONObject(i)
            val id=row.optString("uid")
            if(id==selected){origin=row;count++}
            if(id !in ids && row.optString("related") !in ids)recent.put(row)
        }
        fun hint():JSONObject {
            val pref=preferences()
            return if(pref?.project==project)pref.snapshot else JSONObject()
        }
        if(selected !in ids && focus==null)
            return MatsumotoDialogue.prepare(recent,body,"",::hint,asset)

        // Do not infer a different task from nearby conversation on a missing receipt.
        val exact=bound?.takeIf { b ->
            count==1 && b.goal.isNotBlank() && b.goal.length<=1600 && b.goal==origin?.optString("input") &&
                b.thread!=room && b.turn>0 && listOf(b.source,b.target,b.base,b.thread,b.job).all{it.isNotBlank()} &&
                // A thread may host another turn only within the same target.
                local.none{ it!=b && (it.job==b.job ||
                    it.thread==b.thread && (it.target!=b.target || it.turn==b.turn)) }
        }
        MatsumotoDialogue.greeting(body,body.any{it=='?' || it=='？'})?.let{return it}
        val evidence=exact?.let{ b ->
            observations.singleOrNull{it.binding.job==b.job}?.takeIf{it.binding==b}
        }
        val fact=when {
            evidence==null -> "Status unknown. Do not repeat the request or infer success."
            evidence.state==State.FINISHED && readback!=null && readback.binding==exact &&
                readback.revision.isNotBlank() && readback.revision!=exact.base &&
                readback.revision==evidence.outputRevision ->
                "The saved change was read back. Quality has not been assessed."
            else -> evidence.state.fact
        }
        val history=JSONArray()
        fun add(role:String,text:String){
            history.put(JSONObject().put("type","message").put("role",role).put("content",text))
        }
        if(exact!=null){
            add("user",exact.goal)
            add("assistant","[state] $fact")
        }
        add("user",body)
        val system="You are Matsumoto. Respond in the user's language. For a follow-up, briefly relate the original request to this verified state only: $fact Never start or repeat work. No technical identifiers. If the topic changed, answer it directly. Use [聊] for casual chat or [答] for an answer."
        return MatsumotoDialogue.Turn(system,history,true)
    }
}
