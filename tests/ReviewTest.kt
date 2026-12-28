package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

fun main(){
    val r=MatsumotoReview
    val w=JSONObject().put("job","private-job").put("changes",JSONArray().put("edit"))
    val m=JSONObject().put("input","goal").put("work",w).put("other","private-note")
    r.enqueue(w,java.io.File("evidence/dialogue/cards.txt").readText())
    val content=r.packet(m).getJSONObject(0).getString("content")
    check(!content.contains("private-") && content.contains("edit"))
    val rows=JSONObject(content).getJSONArray("rows")
    check((0 until rows.length()).count{rows.getJSONObject(it).getString("kind")=="flip"}==4)
    r.recover(w)
    check(w.getString("review")=="paused" && !w.has("reply"))
    r.apply(w.put("review","checking"),"PASS")
    check(!w.has("reply") && w.getString("review")=="paused")
    r.apply(w.put("review","checking"),"FIX|two units missing")
    check(w.getBoolean("repair") && !w.has("reply"))
    check(r.packet(m).toString().contains("two units missing"))
    r.apply(w.put("review","checking"),"- [ ] alpha\n- [ ] beta")
    check(!w.has("reply") && !r.packet(m).toString().contains("two units missing"))
    val second=JSONObject(w.toString())
    r.apply(second.put("review","checking"),"FIX|one unit missing")
    check(second.getString("review")=="held" && !second.has("reply"))
    val mismatch=JSONObject(w.toString())
    r.apply(mismatch.put("review","checking"),"PASS|0,2,0|two answers")
    check(!mismatch.has("reply") && mismatch.getBoolean("invalidCounts"))
    check(parseItems("- [ ] one :: note").single().kind=="check")
    r.apply(w.put("review","checking"),"PASS|2,0,0|two items confirmed")
    check(w.getString("reply").contains("beta") && !w.has("candidate"))
    for(summary in listOf("Updated a file", "[file] demo.md\n- [ ] example")){
        val report=JSONObject().put("job","example")
        r.enqueue(report,summary)
        check(report.getString("review")=="summary" && !report.has("evidence"))
    }
    val large=JSONObject()
    r.enqueue(large,"x".repeat(4001))
    check(!large.has("reply") && large.getString("review")=="large")
    println("PASS visible rows, context isolation, interrupted check, bounded repair and withheld output")
}
