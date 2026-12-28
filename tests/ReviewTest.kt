package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

fun main(){
    val r=MatsumotoReview
    val requestTable="Make a reusable delivery table. Sum cartons per depot. Inspect above 6, otherwise Send. Classify West 4,3 East 2,4."
    val grid=checkNotNull(MatsumotoFacts.inspect(requestTable)?.check).note
    check("Delivery table" in grid && "Sum cartons per depot" in grid)
    check(noteBlocks(grid).last().rows==listOf(listOf("Depot","Calculation","Decision"),
        listOf("West","4 + 3 = 7","Inspect"),listOf("East","2 + 4 = 6","Send")))
    val prompts=JSONArray(java.io.File("evidence/team/holdout679.json").readText())
    val judgments=JSONArray(java.io.File("evidence/team/judgments679.json").readText())
    for(i in 0 until prompts.length()){
        val sample=prompts.getJSONObject(i)
        val state=JSONObject().put("procedure",true)
        val request=JSONObject().put("input",sample.getString("brief")).put("uid","holdout").put("work",state)
        r.enqueue(state,sample.getString("draft"))
        state.put("review","checking")
        r.accept("lab",request,r.binding("lab",request),judgments.getJSONObject(i).getString("text"))
        check(state.has("reply")==(sample.getString("expected")=="accept"))
        if(!state.has("reply"))check(state.getBoolean("repair") && state.getString("review")=="queued")
    }
    val path="/data/data/dev.example/no_backup/private-id/project/note.md"
    check(r.publicReport("已写入 [note.md]($path)，待核实。")=="已写入 note.md，待核实。")
    check(r.publicReport("Open file://$path or /data/user/0/private-id")=="Open note.md or …")
    check(r.publicReport("See [Help](https://example.org/help)")=="See [Help](https://example.org/help)")
    check(r.publicReport("[$path]($path)")=="note.md")
    val note=JSONObject().put("job","private").put("localReview",true)
    r.enqueue(note,"- [ ] check locally")
    check(note.getString("review")=="summary" && !note.has("candidate"))
    check("check locally" !in note.toString())
    val prior=JSONObject(java.io.File("evidence/team/lab672.json").readText())
    val trials=JSONObject(java.io.File("evidence/team/repair673.json").readText())
    val task=JSONObject().put("procedure",true).put("inspectionOnly",true)
    val item=JSONObject().put("input",prior.getString("brief")).put("uid","lab").put("work",task)
    r.enqueue(task,prior.getString("project_edit_proposal"))
    fun submit(entry:JSONObject,output:String){
        val state=entry.getJSONObject("work")
        check(state.getString("review")=="queued")
        state.put("review","checking")
        check(r.instructions(state).length<=2000)
        r.accept("lab",entry,r.binding("lab",entry),output)
    }
    val reports=trials.getJSONObject("blind").getJSONArray("calls")
    submit(item,reports.getJSONObject(0).getString("raw"))
    val goalOnly=JSONObject(r.packet(item).getJSONObject(0).getString("content"))
    check(!goalOnly.has("rows") && !goalOnly.has("discrepancy"))
    submit(item,"""[{"input":"invented quota","expected":"fail"}]""")
    check(task.getString("review")=="held" && !task.has("reply"))
    val gate=JSONObject(java.io.File("evidence/team/context674.json").readText()).getJSONArray("trials").getJSONObject(2)
    val goal=gate.getString("goal")
    val wrong=gate.getJSONObject("review").getJSONArray("calls")
    val misleading=wrong.getJSONObject(1).getString("raw")
    val calc=checkNotNull(MatsumotoFacts.inspect(goal)?.check)
    check(calc.rows.map{it.decision.lowercase()}==listOf("block","pass","halt"))
    check(calc.rows.map{it.values.sum()}==listOf(3,2,1))
    check(!calc.matches(misleading) && !calc.matches(calc.note+" incorrect") && calc.matches(calc.note))
    val attempt=JSONObject().put("input",goal)
    check(r.reconcile(attempt,goal,misleading))
    check(attempt.getJSONObject("work").getString("reply")==calc.note)
    val old=JSONObject().put("procedure",true).put("review","checking").put("candidate",misleading)
    r.apply(old,wrong.getJSONObject(2).getString("raw"),listOf(goal))
    check(!old.has("reply") && old.getString("review")=="held")
    val garden=JSONObject(java.io.File("evidence/team/holdout675.json").readText()).getString("brief")
    val pending=JSONObject().put("input",garden)
    check(r.reconcile(pending,garden,"proposed"))
    check(pending.getJSONObject("work").getString("review")=="held")
    for((cutoff,expect) in listOf("above" to "Go","at least" to "Stop","below" to "Go","at most" to "Stop")){
        val request="Add per team. Stop $cutoff 9, otherwise Go. Red:4,5; Blue:6,6"
        check(MatsumotoFacts.inspect(request)?.check?.rows?.first()?.decision==expect)
    }
    for(unsupported in listOf(goal+" Except Mondays.",goal.replace("1,2","1,2000000"),goal.replace("B 0","A 0"),goal.replace("security.","mystery."))){
        check(MatsumotoFacts.inspect(unsupported)?.check==null)
    }
    check(MatsumotoFacts.inspect("Hello")==null)
    val restricted="Sum the highest two values per group. Block at 3 or more, else pass. A 1,1,1 B 0,2,0."
    check(MatsumotoFacts.inspect(restricted)?.check==null)
    for(control in listOf("- [ ] Entry","one :: two","? vote | first | second")){
        val row=JSONObject().put("input",goal)
        check(!r.reconcile(row,goal,control) && !row.has("work"))
    }
    // The generic model review remains available outside the explicit sum grammar.
    val testState=JSONObject().put("procedure",true).put("inspectionOnly",true)
    val entry=JSONObject().put("input",goal.replace("Sum","Count")).put("uid","draft").put("work",testState)
    r.enqueue(testState,gate.getString("saved"))
    val bad=gate.getJSONObject("caseTrial").getJSONArray("calls")
    submit(entry,bad.getJSONObject(0).getString("raw"))
    val original=entry.toString()
    submit(entry,bad.getJSONObject(1).getString("raw"))
    check(testState.getString("review")=="held" && !testState.has("reply"))
    for(pass in listOf(false,true)){
        val replay=JSONObject(original)
        val repair=replay.getJSONObject("work")
        submit(replay,"""[{"input":"A 1,2","expected":"3 Block"},{"input":"B 0,2","expected":"Pass"},{"input":"C 0,1 security","expected":"Halt"}]""")
        val payload=r.packet(replay).getJSONObject(0).getString("content")
        check("discrepancy" !in payload && "rows" !in payload && "cases" in payload)
        submit(replay,gate.getString("manual_reference"))
        submit(replay,if(pass)"""["A 1+2=3 → Block","B 0+2=2 → Pass","C 0+1=1, security failure → Halt"]""" else """["A 1+2=3 → Block","B 0+2=2 → Pass","C 0+1=1 → Pass"]""")
        check(repair.has("reply")==pass)
    }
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
    val source=JSONObject().put("uid","owner").put("input","check x").put("author","bias")
        .put("work",JSONObject().put("job","job-1").put("candidate","- [ ] x").put("review","checking"))
    val expected=r.binding("project1/thread1",source)
    val verdict="PASS|1,0,0|one item"
    for(i in 0..6){
        val copy=JSONObject(source.toString())
        val call=copy.getJSONObject("work")
        val room=when(i){0->"project2/thread1";1->"project1/thread2";else->"project1/thread1"}
        when(i){
            2->call.put("job","job-2")
            3->call.put("changes",JSONArray().put("replace x"))
            4->call.put("candidate","- [ ] y")
            5->call.put("awaitingChange",true)
            6->copy.put("uid","other")
        }
        r.accept(room,copy,expected,verdict)
        check(!call.has("reply") && call.getString("review")=="paused")
    }
    check(!r.packet(source).toString().contains("bias"))
    r.accept("project1/thread1",source,expected,verdict)
    check(source.getJSONObject("work").getString("reply")=="- [ ] x")
    val vote=JSONObject().put("candidate","? Direction | A | B").put("review","checking").put("repair",true)
    r.apply(vote,"- [ ] A :: B")
    check(vote.getString("review")=="held" && !vote.has("reply"))
    val large=JSONObject()
    r.enqueue(large,"x".repeat(4001))
    check(!large.has("reply") && large.getString("review")=="large")
    println("PASS visible rows, context isolation, interrupted check, bounded repair and withheld output")
}
