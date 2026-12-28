package app.vivy.android

import org.json.JSONObject
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/** Literal regression checks on bounded UTF-8 files. No document content is returned. */
internal object Readback {
    fun inspect(data:ByteArray,request:JSONObject,digest:String):JSONObject {
        require(data.size in 1..262144)
        val text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString()
        require('\u0000' !in text)
        fun items(name:String):List<String>{
            val field=request.optString(name)
            if(field.isEmpty())return emptyList()
            val entries=field.split('|').map{it.trim()}
            require(entries.size<=12 && entries.all{it.length in 1..120} && entries.distinct().size==entries.size)
            return entries
        }
        val keep=items("include")
        val omit=items("exclude")
        require(keep.isNotEmpty() && keep.none{a->omit.any{it in a}})
        val missing=keep.indices.filter{keep[it] !in text}
        val retained=omit.indices.filter{omit[it] in text}
        val prior=request.optString("previous")
        require(prior.isEmpty() || prior.matches(Regex("[0-9a-f]{64}")))
        return JSONObject().put("missingZeroBased",JSONArray(missing)).put("forbiddenZeroBased",JSONArray(retained))
            .put("literalMatch",missing.isEmpty() && retained.isEmpty())
            .put("revisionCheck",when(prior){""->"no_prior";digest->"unchanged";else->"changed"})
            .put("unverified","meaning, usability, execution and independent review")
    }
}
