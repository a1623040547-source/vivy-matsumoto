package app.vivy.android

import org.json.JSONObject

/** A room-local directory of completed assignment references. Core owns goals and live status. */
internal object WorkReferences {
    private fun prefix(room:String,project:String)="refs.$room.${project.length}:$project."
    fun append(room:String,project:String,event:JSONObject,read:(String)->String?,write:(String,String)->Unit){
        if(project.isBlank() || room.isBlank())return
        val key=prefix(room,project)
        val job=event.getString("job")
        val uid=event.getString("sourceUid")
        if(job.isBlank() || uid.isBlank() || read(key+"job."+job)!=null)return
        val page=Math.addExact(read(key+"count")?.toInt()?:0,1)
        write(key+"count",page.toString())
        write(key+"job."+job,page.toString())
        write(key+page,JSONObject().put("job",job).put("source",uid).toString())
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
            rows.put(row)
            next--
            if(job.isNotBlank())break
        }
        val result=JSONObject().put("references",rows).put("verifyWith","task_status")
        if(job.isBlank() && next>0 && next<start)result.put("before",next+1)
        return result
    }
}
