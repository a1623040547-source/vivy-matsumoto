package app.vivy.android

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

// Synthetic source, destination and a second process. No chat or source IDs cross the boundary.
fun main(args:Array<String>){
    val file=File(args[1])
    val now=1700000000000L
    val blank=JSONObject()
    fun change(state:JSONObject,field:String,value:String,at:Long){
        val message=JSONObject().put("uid","private-$at").put("sent",at).put("input","Use $value")
            .put("preferenceProject","draft")
        PreferenceIndex.change(state,state,JSONArray().put(message),"draft","private-$at",
            JSONObject().put("field",field).put("value",value).put("quote",value),at)
    }
    if(args[0]=="write"){
        val source=MatsuModel.load("{}")
        change(source,"units","metric",now-4)
        change(source,"clock","24h",now-3)
        change(source,"layout","list",now-2)
        source.put("communication",JSONObject().put("revision",1).put("mode","brief").put("source","private-style"))
        source.put("evidence","private-notes").put("allowed",true)
        val plain=Heartseed.pack(source,blank,blank,"")
        check(!String(plain,Charsets.ISO_8859_1).contains("private"))
        val decoded=Heartseed.unpack(plain,"")
        check(decoded.getInt("version")==2 && decoded.getJSONObject("settings").length()==4)
        check(!decoded.toString().contains("private") && !decoded.toString().contains("allowed"))
        val locked=Heartseed.pack(source,blank,blank,"test-only")
        check(Heartseed.needsPassphrase(locked))
        check(runCatching{Heartseed.unpack(locked,"bad-test")}.isFailure)
        check(Heartseed.unpack(locked,"test-only").getJSONObject("settings").toString()==decoded.getJSONObject("settings").toString())
        locked[locked.lastIndex]=(locked.last().toInt() xor 1).toByte()
        check(runCatching{Heartseed.unpack(locked,"test-only")}.isFailure)
        file.writeBytes(plain)
        println("Portable profile written without identifiers, messages or permissions")
        return
    }
    val packet=Heartseed.unpack(file.readBytes(),"")
    val settings=packet.getJSONObject("settings")
    val local=MatsuModel.load("{}").put("report","keep").put("pendingCheck",true).put("forecast","B").put("evidence","local only")
    change(local,"units","imperial",now-10)
    val before=JSONObject(local.getJSONObject("preferences").toString())
    fun restore(){ PreferenceIndex.restore(local,packet.getJSONObject("state"),settings,false,now) }
    restore()
    val archived=mutableMapOf<String,String?>()
    PreferenceIndex.archive("destination",before,local.getJSONObject("preferences")){k,v->archived[k]=v}
    check(JSONObject(archived.values.single()!!).getString("value")=="imperial")
    check(!local.has("pendingCheck") && !local.has("forecast"))
    val first=local.toString()
    restore()
    check(first==local.toString() && local.getString("report")=="keep")
    val saved=MatsuModel.load(local.toString())
    check(!saved.getBoolean("enabled") && PreferenceIndex.effective(saved,blank).length()==0)
    check(MatsuModel.communication(saved,now).isEmpty() && saved.getString("evidence")=="local only")
    saved.put("enabled",true)
    val active=PreferenceIndex.effective(saved,blank)
    for(key in PreferenceIndex.fields.keys)check(active.getJSONObject(key).getString("value")==settings.getString(key))
    check(active.getJSONObject("units").getInt("revision")==2)
    check(MatsuModel.communication(saved,now+300L*86400000)=="brief")
    check(runCatching{change(saved,"clock","12h",now-1)}.isFailure)
    change(saved,"clock","12h",now+1)
    val old=Heartseed.unpack(Heartseed.pack(JSONObject().put("choice","B"),blank,blank,""),"")
    check(old.getInt("version")==1)
    PreferenceIndex.restore(saved,old.getJSONObject("state"),old.getJSONObject("settings"),true,now+2)
    check(!saved.has("report") && saved.getString("choice")=="B")
    saved.put("enabled",true)
    check(PreferenceIndex.effective(saved,blank).getJSONObject("clock").getString("value")=="12h")
    change(saved,"units","forget",now+3)
    check(!Heartseed.settings(saved).has("units"))
    check(PreferenceIndex.effective(MatsuModel.load("{}"),blank).length()==0)
    println("Paused restore, revision, replay, correction, erasure, project isolation and legacy merge passed")
}
