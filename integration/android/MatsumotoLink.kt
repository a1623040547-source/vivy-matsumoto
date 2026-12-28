package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The only extra Core surface used by the room. Never open or copy a credential. */
internal class MatsumotoLink(private val host:Main,private val port:RoomPort) {
    private var running:Gateway?=null
    fun connected()=port.current() && host.gateway.ready()
    fun steer(job:String,text:String,done:(String)->Unit):Boolean {
        if(!port.active(job) || !host.requests.canSteer())return false
        return host.requests.steer(UUID.randomUUID().toString(),text){status->
            if(port.current() && port.job()==job)done(status)
        }
    }
    fun progress(job:String)=if(port.active(job))host.live?.progress.orEmpty().take(100) else ""

    fun cancel(){
        val turn=running?:return
        running=null
        turn.cancelled=true
        Thread({runCatching{turn.connection?.disconnect()}},"Room-cancel").start()
    }
    suspend fun text(instructions:String,rows:JSONArray,partial:(String)->Unit):String {
        check(connected() && running==null)
        val turn=host.gateway.transport()
        turn.beginTurn()
        val revision=turn.modelRevision()
        running=turn
        try {
            val req=JSONObject().put("instructions",instructions).put("tools",JSONArray()).put("input",rows)
            val answer=withContext(Dispatchers.IO){
                val buffer=StringBuilder()
                val response=turn.responses(req,revision,ChatWire(),null,{ chunk->
                    check(!turn.cancelled && buffer.length+chunk.length<=4000)
                    val value=buffer.append(chunk).toString()
                    host.runOnUiThread {
                        if(running===turn && port.current() && revision==host.gateway.defaultRevision())partial(value)
                    }
                },{})
                ChatWire.validate(response)
            }
            check(running===turn && port.current() && revision==host.gateway.defaultRevision() &&
                revision==turn.modelRevision() && answer.isNotBlank() && answer.length<=4000)
            return answer
        } finally {
            if(running===turn)running=null
            turn.endTurn()
        }
    }
}
