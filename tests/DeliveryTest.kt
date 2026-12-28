package app.vivy.android

import java.io.File
import java.util.concurrent.CancellationException
import org.json.JSONObject
import app.vivy.android.MatsumotoDelivery.Decision.*

private data class Ref(val project:String,val thread:String,val job:String,val revision:String,val key:String)
suspend fun main(){
    val original=Ref("/local/demo","session","job","rev","files/note.txt")
    var live:Ref?=original
    var document="a".repeat(7999)+"🌙 end"
    var brief="Check an example"
    var inspected=0
    var calls=0
    var raw:String?=null
    var quote="🌙 end"
    fun digest()=java.security.MessageDigest.getInstance("SHA-256").digest(document.toByteArray()).joinToString(""){"%02x".format(it)}
    suspend fun capture(ref:Ref?=original,mutate:(JSONObject)->Unit={},after:()->Unit={})=
        MatsumotoDelivery.review(brief,ref,{r,offset->
            calls++
            require(r==live)
            val q=JSONObject().put("path",r.project).put("file",r.key).put("offset",offset).put("revision",r.revision)
            SourceReference.read(q,JSONObject().put(r.key,document),live!!.revision).put("sha256",digest()).also(mutate)
        },{r,h->r==live && digest()==h},{_,payload->
            inspected++
            val data=JSONObject(payload)
            check(data.length()==2 && data.getString("brief")==brief && data.getString("document")==document)
            after()
            raw?:JSONObject().put("quote",quote).toString()
        })
    suspend fun verify(ref:Ref?=original,mutate:(JSONObject)->Unit={},after:()->Unit={})=
        capture(ref,mutate,after).display()
    check(verify(null)==UNAVAILABLE && calls==0)
    check(verify()==EXCERPT && calls==2 && inspected==1)
    for(bad in listOf(original.copy(project="b"),original.copy(thread="b"),original.copy(job="b"),
        original.copy(revision="b"),original.copy(key="files/other.txt")))check(verify(bad)==UNAVAILABLE)
    check(verify(mutate={it.put("next",0)})==UNAVAILABLE)
    check(verify(mutate={it.put("content",it.getString("content").replace('a','b'))})==UNAVAILABLE)
    check(verify(mutate={live=null})==UNAVAILABLE)
    live=original
    check(inspected==1)
    check(verify(after={live=null})==UNAVAILABLE)
    live=original
    check(verify(after={document+="!"})==UNAVAILABLE)
    quote="fictional text"
    check(verify()==UNAVAILABLE)
    quote=""
    check(verify()==NO_FINDING)
    check(runCatching{verify(mutate={throw CancellationException()})}.exceptionOrNull() is CancellationException)
    document="e".repeat(12001)
    check(verify()==UNAVAILABLE)
    document="restore test"
    val saved=capture()
    check(saved.display()==NO_FINDING)
    live=null
    check(saved.display()==UNAVAILABLE)
    live=original
    val n=inspected
    document=File("evidence/team/handbook667.txt").readText()
    brief=File("evidence/team/brief667.txt").readText()
    quote="先还后借"
    check(verify()==BOTH && inspected==n+1)
    quote=""
    document="Válido por 2 semanas."
    check(verify()==UNTRACED_AMOUNT && inspected==n+2)
    document=File("evidence/team/handbook667.txt").readText()
    raw=JSONObject(File("evidence/team/finding.json").readText()).getString("response")
    check(verify()==BOTH)
    raw="""{"quote":""} invented"""
    check(verify()==UNAVAILABLE)
    val prior=inspected
    suspend fun local(goal:String)=MatsumotoDelivery.local(goal,original,{r,offset->
        val q=JSONObject().put("path",r.project).put("file",r.key).put("offset",offset).put("revision",r.revision)
        SourceReference.read(q,JSONObject().put(r.key,document),live!!.revision).put("sha256",digest())
    },{r,h->r==live && digest()==h})
    val note=local(brief)
    check(note.display()==UNTRACED_AMOUNT && "4周" in note.figures())
    check(note.document()==document)
    live=null
    check(note.document()==null)
    check(note.display()==UNAVAILABLE && note.figures().isEmpty())
    live=original
    document="10:00 • 24 本 • 4 周"
    check(local("10:00 24本").figures()==listOf("4周"))
    check(local("10:00 24本\n4周").display()==NO_FINDING && inspected==prior)
    val trial=JSONObject(File("evidence/team/lab672.json").readText())
    document=trial.getString("project_edit_proposal")
    val replay=local(trial.getString("brief"))
    check(replay.figures()==listOf("10:30") && inspected==prior)
    document=document.replace("10:30","16:30")
    check(replay.figures().isEmpty())
    // A policy can still be wrong even if all quantities match.
    check(local(trial.getString("brief")).display()==NO_FINDING)
    println("PASS local note, amended brief, no inspection and stale figure removal")
    println("PASS SourceReference paging, identity, revocation, drift, tampering, cancellation, quoted evidence, and quantity discrepancies")
}
