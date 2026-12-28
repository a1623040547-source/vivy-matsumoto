package app.vivy.android

import org.json.JSONObject

fun main(){
    fun plan(need:String,basis:String="unknown",impact:String="ordinary")=Discovery.plan(
        JSONObject().put("need",need).put("basis",basis).put("impact",impact))
    check(plan("answer").getInt("reviewerLimit")==0)
    check(plan("automation").getString("route")=="reversible_sample")
    check(plan("interaction","explicit").getString("route")=="local_application")
    check(plan("automation","repeated").getString("route")=="reuse_or_skill")
    val risk=plan("document","once","external")
    check(risk.getBoolean("needsAuthorization") && !risk.getBoolean("autoPromote"))
    check(risk.getInt("reviewerLimit")==1)
    check(runCatching{plan("interaction","silence")}.isFailure)
    val hash="1".repeat(64)
    val request=JSONObject().put("include","next|draft").put("exclude","published").put("previous",hash)
    fun read(s:String)=Readback.inspect(s.toByteArray(),request,hash)
    val failed=read("draft published")
    check(!failed.getBoolean("literalMatch"))
    check(failed.getJSONArray("missingZeroBased").getInt(0)==0)
    check(failed.getJSONArray("forbiddenZeroBased").getInt(0)==0)
    check(failed.getString("revisionCheck")=="unchanged")
    request.put("previous","2".repeat(64))
    val ok=read("draft next")
    check(ok.getBoolean("literalMatch") && ok.has("unverified") && ok.getString("revisionCheck")=="changed")
    check(!ok.toString().contains("draft"))
    check(runCatching{read("x".repeat(262145))}.isFailure)
    check(runCatching{Readback.inspect(byteArrayOf(-1),request,hash)}.isFailure)
    request.put("exclude","next")
    check(runCatching{read("next")}.isFailure)
    println("PASS scope, opt-in boundary, uncertainty, literal regression, invalid text and revision")
}
