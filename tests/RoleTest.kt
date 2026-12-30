package app.vivy.android

import org.json.JSONObject

fun main(args:Array<String>){
    fun plan(need:String,basis:String="unknown",impact:String="ordinary")=Discovery.plan(
        JSONObject().put("need",need).put("basis",basis).put("impact",impact))
    if(args.isNotEmpty()){
        println(Discovery.plan(JSONObject(args.single())))
        return
    }
    val entry=Discovery.entryAction()
    val manifest=JSONObject(java.io.File("application/skills/matsumoto/skills/matsu_lens/skill.json").readText())
    check(entry.getString("member")==manifest.getString("id"))
    val action=manifest.getJSONObject("actionSpecs").getJSONObject(entry.getString("action"))
    val schema=entry.getJSONObject("inputSchema")
    check(action.getString("effect")=="read" && !schema.getBoolean("additionalProperties"))
    check(action.getJSONArray("required").toString()==schema.getJSONArray("required").toString())
    val keys=schema.getJSONObject("properties")
    val fields=action.getJSONArray("fields")
    check(fields.length()==keys.length())
    repeat(fields.length()){i->
        val key=fields.getString(i)
        val values=keys.getJSONObject(key).getJSONArray("enum")
        repeat(values.length()){j->
            Discovery.plan(JSONObject().put("need","answer").put("basis","unknown")
                .put("impact","ordinary").put(key,values.getString(j)))
        }
    }
    // Same need and evidence. Only the requested outcome changes.
    fun decide(need:String,outcome:String,gap:String="none",trial:String="unknown",basis:String="explicit")=
        Discovery.plan(JSONObject().put("need",need).put("basis",basis).put("impact","external")
            .put("outcome",outcome).put("gap",gap).put("trial",trial))
    for((need,reusable) in mapOf("automation" to "reuse_or_skill","document" to "reusable_document",
        "interaction" to "local_application","integration" to "inspect_host_gap")){
        for(basis in listOf("explicit","once","repeated")){
            val once=decide(need,"act",basis=basis)
            check(once.getString("route")=="single_action"){"$need/$basis expanded: $once"}
            check(once.getBoolean("needsAuthorization") && !once.has("experiment") && !once.has("review"))
            check(once.getInt("repairLimit")==0 && !once.getBoolean("autoPromote"))
            check(decide(need,"reuse",basis=basis).getString("route")==reusable)
        }
        for(outcome in listOf("act","reuse","explore")){
            val open=decide(need,outcome,"direction")
            check(open.getString("route")=="compare_options" && open.getJSONObject("split").has("clarify"))
            check(!open.has("review") && open.getInt("repairLimit")==0)
            check(decide(need,outcome,"direction","declined").getString("route")=="retain_current")
            check(decide(need,outcome,"direction","unchanged").getString("route")=="revisit_need")
        }
        check(decide(need,"explore").getString("route")=="compare_options")
        val blocked=decide(need,"act","access").getJSONObject("split")
        check(!blocked.has("clarify") && !blocked.has("background") && blocked.getString("hold").isNotBlank())
    }
    check(runCatching{decide("automation","invalid")}.isFailure)
    check(plan("answer").getInt("reviewerLimit")==0)
    check(plan("automation").getString("route")=="reversible_sample")
    check(plan("interaction","explicit").getString("route")=="local_application")
    check(plan("automation","repeated").getString("route")=="reuse_or_skill")
    check(plan("automation","repeated").getString("experiment").contains("Routine"))
    check(!plan("answer").has("experiment"))
    val risk=plan("document","once","external")
    check(risk.getBoolean("needsAuthorization") && !risk.getBoolean("autoPromote"))
    check(risk.getInt("reviewerLimit")==1)
    check(runCatching{plan("interaction","silence")}.isFailure)
    fun scope(need:String,basis:String,gap:String,trial:String="unknown")=Discovery.plan(JSONObject()
        .put("need",need).put("basis",basis).put("gap",gap).put("impact","ordinary").put("trial",trial))
    check(scope("document","once","direction").getString("route")=="compare_options")
    check(plan("document","once").getString("route")=="single_document")
    check(plan("document","repeated").getString("route")=="reusable_document")
    check(!scope("document","once","direction").getJSONObject("split").has("background"))
    val repeat=scope("document","repeated","direction")
    check(repeat.getString("route")=="compare_options" && repeat.getJSONObject("split").has("background"))
    check(!scope("answer","once","direction").has("split"))
    check(!scope("interaction","repeated","direction","declined").has("split"))
    check(!scope("automation","repeated","direction","skipped").getJSONObject("split").has("clarify"))
    check(!scope("integration","unknown","access").getJSONObject("split").has("clarify"))
    check(runCatching{scope("automation","once","guess")}.isFailure)
    for(impact in listOf("consequential","external")){
        val risky=Discovery.plan(JSONObject().put("need","automation").put("basis","repeated")
            .put("gap","direction").put("impact",impact))
        val hold=risky.getJSONObject("split").getString("hold")
        check("Choice-dependent" in hold && "external actions" in hold)
    }
    for(need in listOf("answer","document","interaction","automation","integration")){
        for(impact in listOf("ordinary","external","consequential")){
            for(trial in listOf("unknown","skipped","declined","unchanged","worse","helped")){
                val p=Discovery.plan(JSONObject().put("need",need).put("basis","once")
                    .put("impact",impact).put("trial",trial))
                val work=need!="answer" && trial in setOf("unknown","skipped","helped")
                val review=work && impact!="ordinary"
                check(p.getInt("reviewerLimit")==if(review)1 else 0){"$need/$impact/$trial"}
                check(p.getInt("repairLimit")==if(work)2 else 0)
                check(p.has("review")==review)
                if(review){
                    val spec=p.getJSONObject("review")
                    check(spec.getString("member")=="matsu_proof")
                    check(!spec.has("job") && !spec.has("verdict"))
                    check(spec.getString("authorTool")=="task_review" && !spec.has("path"))
                    check(spec.getString("state")=="suggested" && spec.getString("evidence").isNotBlank())
                    check(spec.has("skill_call")==(need=="document" || need=="interaction"))
                    if(spec.has("skill_call")){
                        val call=spec.getJSONObject("skill_call")
                        check(call.getString("namespace")=="matsu_proof" && call.getString("action")=="resource")
                        val args=call.getJSONObject("args")
                        check(args.length()==3 && args.getString("name")=="method" && args.getInt("limit")==1)
                        val methods=JSONObject(java.io.File("application/skills/matsumoto/skills/matsu_proof/method.json").readText()).getJSONArray("entries")
                        check((0 until methods.length()).count{
                            methods.getJSONObject(it).getString("title").startsWith(args.getString("query"))
                        }==1)
                    }
                }
            }
        }
    }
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
    fun assess(need:String,trial:String)=Discovery.plan(JSONObject().put("need",need)
        .put("basis","repeated").put("impact","consequential").put("trial",trial))
    check(assess("automation","worse").getInt("repairLimit")==0)
    check(assess("automation","declined").getString("route")=="retain_current")
    check(assess("automation","unchanged").getString("route")=="revisit_need")
    check(assess("automation","skipped").getString("route")=="reuse_or_skill")
    check(assess("answer","worse").getString("route")=="direct")
    check(runCatching{assess("interaction","inferred")}.isFailure)
    val sign=assess("document","helped")
    check(sign.getString("proof")=="matsu_proof.readback")
    val file=java.io.File.createTempFile("return-sign",".txt")
    try {
        val rule=JSONObject().put("include","Return at desk B").put("exclude","desk A")
        fun verify():Boolean{
            val bytes=file.readBytes()
            val id=java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString(""){"%02x".format(it)}
            return Readback.inspect(bytes,rule,id).getBoolean("literalMatch")
        }
        file.writeText("Return at desk A")
        check(!verify())
        file.writeText("Return at desk B")
        check(verify())
    } finally { file.delete() }
    println("PASS scope, opt-in boundary, uncertainty, literal regression, invalid text and revision")
}
