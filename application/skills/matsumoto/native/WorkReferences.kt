package app.vivy.android

import org.json.JSONObject

/** A room-local directory of completed assignment references. Core owns goals and live status. */
internal object WorkReferences {
    // uid comes from the host room binding. Never infer a project from the worker mount.
    fun originProject(rows:org.json.JSONArray,uid:String):String? {
        if(uid.isBlank())return null
        val row=(0 until rows.length()).map { rows.getJSONObject(it) }.singleOrNull { it.opt("uid")==uid }
            ?: return null
        if(row.has("event") || row.has("scheduled") || row.has("opening"))return null
        return (row.opt("preferenceProject") as? String)?.takeIf { it.isNotBlank() }
    }
    private fun prefix(room:String,project:String)="refs.$room.${project.length}:$project."
    // A completed foreground turn may still have several outstanding assignments.
    // Bind its origin to the original project while evicting the UI row.
    private fun origin(room:String,uid:String)="refs.$room.origin.$uid"
    fun retire(room:String,row:JSONObject,write:(String,String)->Unit){
        val project=row.optString("preferenceProject")
        val uid=row.optString("uid")
        if(room.isNotBlank() && uid.isNotBlank() && project.isNotBlank() &&
            !row.has("event") && !row.has("scheduled") && !row.has("opening") && row.optString("job").isNotBlank()){
            write(origin(room,uid),project)
            val sent=row.optLong("sent")
            if(sent>0)write(prefix(room,project)+"sent."+uid,sent.toString())
        }
    }
    fun owner(room:String,event:JSONObject,read:(String)->String?):String? =
        read(origin(room,event.getString("sourceUid")))

    // Source message time is not worker start, completion, or a new grant.
    fun sourceSent(room:String,project:String,event:JSONObject,read:(String)->String?):Long {
        val uid=event.optString("sourceUid")
        if(uid.isBlank() || project.isBlank() || room.isBlank() || owner(room,event,read)!=project)return 0L
        return read(prefix(room,project)+"sent."+uid)?.toLongOrNull()?.takeIf{it>0}?:0L
    }

    fun append(room:String,project:String,event:JSONObject,read:(String)->String?,sent:Long=0L,write:(String,String)->Unit){
        if(project.isBlank() || room.isBlank())return
        val key=prefix(room,project)
        val job=event.getString("job")
        val uid=event.getString("sourceUid")
        if(job.isBlank() || uid.isBlank() || read(key+"job."+job)!=null)return
        val page=Math.addExact(read(key+"count")?.toInt()?:0,1)
        write(key+"count",page.toString())
        write(key+"job."+job,page.toString())
        val ref=JSONObject().put("job",job).put("source",uid)
        if(sent>0)ref.put("sent",sent)
        write(key+page,ref.toString())
    }

    fun lookup(room:String,project:String,job:String,before:Int,read:(String)->String?):JSONObject{
        require(project.isNotBlank() && room.isNotBlank() && before>=0)
        val key=prefix(room,project)
        val count=read(key+"count")?.toInt()?:0
        val start=if(job.isNotBlank())read(key+"job."+job)?.toInt()?:0 else if(before==0)count else minOf(count,before-1)
        val rows=org.json.JSONArray()
        var next=start
        while(next>0 && rows.length()<5){
            val row=JSONObject(read(key+next)?:break)
            if(job.isNotBlank() && row.getString("job")!=job)break
            val sent=row.optLong("sent")
            row.remove("sent")
            if(sent>0)row.put("sourceSentAt",java.time.Instant.ofEpochMilli(sent).toString())
            rows.put(row)
            next--
            if(job.isNotBlank())break
        }
        val result=JSONObject().put("references",rows).put("verifyWith","task_status")
        if(job.isBlank() && next>0 && next<start)result.put("before",next+1)
        return result
    }
}
