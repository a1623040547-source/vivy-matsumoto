package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

fun main(args:Array<String>){
    val data=JSONObject(File("evidence/team/blind676.json").readText())
    val goal=data.getString("goal")
    val scope=ProjectRules.Scope("a","s",mapOf("rule" to "live","supplies" to "live"))
    fun digest(key:String)=java.security.MessageDigest.getInstance("SHA-256").digest(data.getString(key).toByteArray()).joinToString(""){"%02x".format(it)}
    val live=ProjectRules.Metadata("a","s","rule","live",5,10,data.getString("topic"),digest("current"))
    val old=live.copy(revision="old",until=5,digest=digest("expired"))
    val other=live.copy(project="b",digest=digest("other"))
    val unrelated=live.copy(key="supplies",topic="supplies clay retail materials inventory",digest=digest("unrelated"))
    val rows=listOf(old,other,unrelated,live)
    var valid=true
    val reads=mutableListOf<ProjectRules.Metadata>()
    fun lookup(all:List<ProjectRules.Metadata>,day:Long=6)=ProjectRules.lookup(goal,scope,day,all,{valid}){
        reads.add(it)
        data.getString(when(it){live->"current";old->"expired";other->"other";else->"unrelated"})
    }
    check(lookup(rows.dropLast(1))==null && lookup(rows,10)==null && lookup(rows,4)==null)
    check(lookup(rows+live)==null && lookup(rows+unrelated.copy(topic=live.topic))==null)
    check(lookup(listOf(live.copy(snapshot="earlier")))==null && reads.isEmpty())
    check(ProjectRules.lookup(goal,scope,6,rows,{true}){"tampered"}==null)
    check(ProjectRules.lookup(goal,scope,6,rows,{valid}){valid=false;data.getString("current")}==null)
    valid=true
    val found=checkNotNull(lookup(rows))
    check(reads==listOf(live))
    val manual=ProjectRules.Evidence(live,data.getString("current")){true}
    val messages=MatsumotoDialogue.history(JSONArray(),goal).getJSONObject(0).also{it.remove("type")}
    for((i,e) in listOf(found,manual,null).withIndex()){
        val prompt=MatsumotoDialogue.instructions(false,"",goal,"",e)
        check((data.getString("current") in prompt)==(i<2))
        check(listOf("expired","other","unrelated").none{data.getString(it) in prompt})
        val array=JSONArray().put(JSONObject().put("role","system").put("content",prompt)).put(messages)
        if(args.isNotEmpty())File(args.single(),"arm$i.json").writeText(JSONObject().put("messages",array).toString())
    }
    val results=JSONObject(File("evidence/team/policy676.json").readText())
    val review=MatsumotoReview
    val w=JSONObject().put("procedure",true)
    val entry=JSONObject().put("input",goal).put("uid","blind").put("work",w)
    review.enqueue(w,results.getJSONObject("missing").getString("text").removePrefix("[稿]").trim())
    w.put("review","checking")
    review.accept("lab",entry,review.binding("lab",entry),results.getJSONObject("audit").getString("text"))
    check(w.optBoolean("unsupportedFigures") && w.getString("review")=="held" && !w.has("reply"))
    check(MatsumotoDelivery.unsupported("within 48 hours","After 48 hours").isEmpty())
    check(MatsumotoDelivery.unsupported("within 48 hours","After 48 days").isNotEmpty())
    val literal="Present the original paper claim ticket."
    val opposite="Do not present the original paper claim ticket."
    fun gaps(source:String,doc:String)=MatsumotoDelivery.unmatchedClauses(source,doc){false}
    check(gaps(opposite.lowercase(),literal.lowercase())==1)
    check(gaps(literal+" Extra conditions apply.",literal)==1)
    check(gaps("- "+literal,literal)==0)
    check(gaps(literal,literal)==0 && gaps(literal,"Present a photo ID.")==1)
    check(gaps("不得从侧门领取。","从侧门领取。")==1)
    check(gaps("从正门领取。","从正门领取。另需身份证。")==1)
    check(MatsumotoDelivery.unmatchedClauses("",literal){it==literal.dropLast(1)}==0)
    check(MatsumotoFacts.inspect("Sum unique values per group. Stop above 2, otherwise Go. Red:1,1,1; Blue:2,1")?.check==null)
    valid=false
    check(!found.current() && found.text !in ProjectRules.guidance(found))
    println("PASS one active read, expired, superseded, other, unrelated, duplicate, ambiguous, tampered, revoked")
}
