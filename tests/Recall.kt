package app.vivy.android
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

fun main(){
    val data=listOf("matsu_lens","matsu_proof").associateWith { File("application/skills/$it/method.json").readText() }
    val keys=mutableMapOf<String,String>()
    for(raw in data.values){
        val rows=JSONObject(raw).getJSONArray("entries")
        for(i in 0 until rows.length()){
            val row=rows.getJSONObject(i)
            keys[row.getString("text")]=row.getString("title").substringAfter('@').substringBefore(':')
        }
    }
    for(name in listOf("holdout","conflicts","field","unseen","fresh","blind","mixed")){
        val rows=JSONArray(File("methods/$name.json").readText())
        for(i in 0 until rows.length()){
            val row=rows.getJSONArray(i)
            for(j in 1 until row.length()){
                val query=row.getString(j)
                val expected=row.getString(0)
                var reads=0
                val answer=MatsuIndex.read(query,20700L){ reads++;data[it] }
                val ranked=MatsuIndex.candidates(query,20700L);val selected=keys[answer]?:"none"
                check(reads<=1)
                val times=LongArray(31){
                    val start=System.nanoTime()
                    check(MatsuIndex.read(query,20700L){data[it]}==answer)
                    System.nanoTime()-start
                }
                println(listOf(name,i,j,expected,selected,reads,answer.length,times.sorted()[15]/1000,ranked.joinToString(","){it.first.substring(1).dropLast(1)},MatsuIndex.supported(query,20700L)).joinToString("\t"))
            }
        }
    }
}
