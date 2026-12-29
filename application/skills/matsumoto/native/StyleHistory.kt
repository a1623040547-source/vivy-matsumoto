package app.vivy.android

import org.json.JSONObject

/** Keep the current style on the project head. Archive only replaced revisions,
 * in the same preferences transaction. Erasure removes the whole chain. */
internal object StyleHistory {
    private fun key(scope:String,n:Int)="styles.${scope.length}:$scope:$n"

    fun change(scope:String,before:JSONObject?,after:JSONObject?,write:(String,String?)->Unit) {
        val old=before?.optInt("revision") ?: 0
        if(old==0)return
        if(after==null) {
            for(i in 1 until old)write(key(scope,i),null)
        } else if(after.optInt("revision")!=old) {
            require(after.getInt("revision")==old+1)
            write(key(scope,old),before.toString())
        }
    }

    fun lookup(scope:String,state:JSONObject,n:Int,now:Long,read:(String)->String?):JSONObject? {
        if(MatsuModel.communication(state,now).isEmpty())return null
        val head=state.getJSONObject("communication")
        val latest=head.optInt("revision")
        if(latest==0 || n !in 0..latest)return null
        val current=n==0 || n==latest
        val row=if(current)JSONObject(head.toString()) else JSONObject(read(key(scope,n)) ?: return null)
        require(row.getInt("revision")==if(current)latest else n)
        return row.put("status",if(current)"current" else "superseded")
    }
}
