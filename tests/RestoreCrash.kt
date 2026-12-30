package app.vivy.android

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import org.json.JSONObject

private lateinit var dir:File
private lateinit var phase:String
private val stores=mutableMapOf<String,Prefs>()
private fun interrupt(point:String){
    if(phase==point)Runtime.getRuntime().halt(73)
}

class Main {
    val skills=this
    fun target()=JSONObject().put("id","atlas")
}
class SkillUserSpace(host:Main,id:String){
    val data=stores.getOrPut(id){Prefs(File(dir,id))}
}
class Prefs(private val file:File){
    private var map=JSONObject(if(file.exists())file.readText() else "{}")
    private var failed=false
    fun getString(key:String,default:String?)=if(map.has(key))map.getString(key) else default
    fun edit()=Editor()
    inner class Editor {
        private val next=JSONObject(map.toString())
        private var n=0
        fun putString(k:String,v:String?)=also{ next.put(k,v);interrupt("stage${++n}") }
        fun remove(k:String)=putString(k,null)
        fun apply(){ check(commit()) }
        fun commit():Boolean{
            map=next
            if((phase=="failed" || phase=="personal" || (phase=="cleanupFailure" && file.name=="matsu_lens")) && !failed){ failed=true;return false }
            val pending=File(dir,"pending")
            pending.writeText(map.toString())
            interrupt("before")
            Files.move(pending.toPath(),file.toPath(),ATOMIC_MOVE)
            if(file.name=="matsumoto")interrupt("after") else interrupt(file.name)
            return true
        }
    }
}
fun main(args:Array<String>){
    dir=File(args[0]);phase=args[1]
    val host=Main()
    val store=MatsuStore(host)
    val prefs=SkillUserSpace(host,"matsumoto").data
    if(phase=="taste"){
        val record=JSONObject().put("paused",true).put("items",JSONObject().put("posters","red")).toString()
        prefs.edit().putString("taste.atlas",record).putString("taste.other",record).apply()
        check(store.hasTaste())
        val start=System.currentTimeMillis()
        store.edit(0){MatsuModel.clear(it);it.put("clearTaste",true)}
        val cleared=JSONObject(prefs.getString("taste.atlas",null)!!)
        check(!store.hasTaste() && cleared.getLong("at")>=start && cleared.getBoolean("paused"))
        check(prefs.getString("taste.other",null)==record)
        println("Scoped preference clear preserved the pause and rejected older writes")
        return
    }
    fun ref(n:Int)=JSONObject().put("count",n).put("last","a".repeat(64))
    val copy=File(dir,"mixed.heartseed")
    val emptyLens=dir.name=="empty"
    val now=System.currentTimeMillis()
    if(phase=="forget" || phase=="delayed"){
        val local=MatsuModel.load("{}")
        fun change(project:String,time:Long,field:String,value:String){
            val uid="$project-$time"
            val row=JSONObject().put("uid",uid).put("sent",time).put("preferenceProject",project)
                .put("input","forget units and use a 24h clock, metric")
            store.editPersonal { profile ->
                PreferenceIndex.change(profile,local,org.json.JSONArray().put(row),project,uid,
                    JSONObject().put("field",field).put("value",value).put("quote",value),1000L+time)
            }
        }
        if(phase=="forget"){
            change("atlas",200,"units","forget")
            return
        }
        check(runCatching{change("other",100,"units","metric")}.isFailure) { "Delayed write revived a forgotten preference" }
        check(PreferenceIndex.current(store.personal(),"units")==null)
        change("atlas",200,"clock","24h")
        change("other",201,"units","metric")
        val current=store.personal()
        check(PreferenceIndex.current(current,"clock")?.getString("value")=="24h")
        check(PreferenceIndex.current(current,"units")?.getString("value")=="metric")
        check(runCatching{change("atlas",199,"units","forget")}.isFailure)
        check(!current.toString().contains("forget units"))
        println("Personal removal survived restart, delayed writes, independent fields and a later change")
        return
    }
    if(phase=="personal"){
        val result=runCatching{store.editPersonal{it.put("preferences",JSONObject().put("units",
            JSONObject().put("value","metric").put("revision",1).put("source","example")))}}
        check(result.isFailure && store.personal().length()==0)
        Runtime.getRuntime().halt(73)
    }
    if(phase=="init"){
        for((id,n) in mapOf("matsu_proof" to 1,"matsu_lens" to 2))
            check(SkillUserSpace(host,id).data.edit().putString("atlas",ref(n).toString()).commit())
        val state=MatsuModel.load("{}")
        PreferenceIndex.restore(state,JSONObject(),JSONObject().put("units","imperial").put("clock","12h"),false,now)
        check(prefs.edit().putString("project.atlas",state.toString()).putString("project.other","unchanged").commit())
        PreferenceIndex.restore(state,JSONObject(),JSONObject().put("units","metric").put("clock","24h"),false,now+1)
        copy.writeBytes(Heartseed.pack(state,ref(8),if(emptyLens)JSONObject() else ref(5),""))
        return
    }
    fun verify(fresh:Boolean){
        val state=store.read()
        val settings=Heartseed.settings(state)
        check(settings.getString("units")==if(fresh)"metric" else "imperial")
        check(settings.getString("clock")==if(fresh)"24h" else "12h")
        check(JSONObject(store.summary("matsu_proof")).getInt("count")==if(fresh)8 else 1)
        check(JSONObject(store.summary("matsu_lens")).getInt("count")==if(!fresh)2 else if(emptyLens)0 else 5)
        check(prefs.getString("project.other",null)=="unchanged")
        check(store.preference("units","project",1)==null) // paused
        for(member in listOf("matsu_proof","matsu_lens"))
            check((SkillUserSpace(host,member).data.getString("atlas",null)==null)==fresh)
        check((prefs.getString(PreferenceIndex.key("project.atlas","units",1),null)!=null)==fresh)
    }
    if(phase=="verify"){
        check(store.personal().length()==0)
        verify(args[2] in setOf("after","matsu_proof","matsu_lens","empty","cleanupFailure"))
        println("Reopened coherent project after "+args[2])
        return
    }
    if(phase=="legacy"){
        val proof=SkillUserSpace(host,"matsu_proof").data
        check(proof.edit().putString("atlas",ref(8).toString()).commit())
        Runtime.getRuntime().halt(73)
    }
    if(phase=="split"){
        check(JSONObject(store.summary("matsu_proof")).getInt("count")==8)
        check(JSONObject(store.summary("matsu_lens")).getInt("count")==2)
        check(Heartseed.settings(store.read()).getString("units")=="imperial")
        println("Reproduced old partial commit after first member")
        return
    }
    val packet=Heartseed.unpack(copy.readBytes(),"")
    val result=runCatching{
        store.edit(store.read().optInt("revision"),reviews=packet){
            PreferenceIndex.restore(it,packet.getJSONObject("state"),packet.getJSONObject("settings"),true,now)
        }
    }
    if(phase=="cleanupFailure"){
        result.getOrThrow()
        check(JSONObject(File(dir,"matsu_lens").readText()).has("atlas"))
        verify(true)
        Runtime.getRuntime().halt(73)
    }
    if(phase=="empty"){
        result.getOrThrow()
        verify(true)
        Runtime.getRuntime().halt(73)
    }
    check(phase=="failed" && result.isFailure)
    verify(false)
    Runtime.getRuntime().halt(73)
}
