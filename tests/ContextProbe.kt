package app.vivy.android
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
fun main(args:Array<String>){
    val dir=File(args.single())
    val q="Lake project. Please write a two-line pickup sign telling customers when to bring the reusable containers back and whether they must leave money. Use our current policy."
    val read=mutableListOf<String>()
    val a=MatsuIndex.read(q,20815){key->read.add(key);File(dir,key).takeIf{it.exists()}?.readText()}
    val b=JSONObject(File(dir,"lake").readText()).getJSONArray("entries").getJSONObject(0).getString("text")
    println(MatsuIndex.candidates(q,20815))
    println("read=$read")
    for((i,body) in listOf(a,b).withIndex()){
        val messages=JSONArray().put(JSONObject().put("role","system").put("content",MatsumotoDialogue.instructions(false,"",q,body)))
        messages.put(MatsumotoDialogue.history(JSONArray(),q).getJSONObject(0).also{it.remove("type")})
        File(dir,"arm$i.json").writeText(JSONObject().put("messages",messages).toString())
    }
}
