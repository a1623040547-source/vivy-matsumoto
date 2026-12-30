package app.vivy.android

import org.json.JSONObject

/** Decide the smallest testable step from observed needs, never grant authority. */
internal object Discovery {
    private val needs=setOf("answer","document","interaction","automation","integration")
    private val bases=setOf("unknown","once","repeated","explicit")
    private val impacts=setOf("ordinary","consequential","external")
    private val gaps=setOf("direction","access","none")
    private val outcomes=setOf("act","reuse","explore")
    private val trials=setOf("unknown","skipped","helped","unchanged","worse","declined")
    fun entryAction():JSONObject {
        fun options(values:Set<String>)=JSONObject().put("type","string").put("enum",org.json.JSONArray(values.toList()))
        val fields=JSONObject().put("need",options(needs)).put("basis",options(bases))
            .put("impact",options(impacts)).put("trial",options(trials))
            .put("gap",options(gaps).put("description","Unresolved design choice (direction) or missing permission/data (access)."))
            .put("outcome",options(outcomes).put("description","act for one result even if repeated, reuse for a lasting capability, explore to compare."))
        return JSONObject().put("name","assess_product_scope").put("member","matsu_lens").put("action","scope")
            .put("description","Compare delivery options and separate safe progress from open decisions. Advice only.")
            .put("inputSchema",JSONObject().put("type","object").put("properties",fields)
                .put("required",org.json.JSONArray(listOf("need","basis","impact"))).put("additionalProperties",false))
    }
    fun plan(input:JSONObject):JSONObject {
        val need=input.getString("need")
        val basis=input.getString("basis")
        val impact=input.getString("impact")
        require(need in needs)
        require(basis in bases)
        require(impact in impacts)
        // Evidence describes this candidate only. Silence is not an outcome.
        val trial=input.optString("trial","unknown")
        require(trial in trials)
        val gap=input.optString("gap","none")
        require(gap in gaps)
        val outcome=if(input.has("outcome"))input.getString("outcome").also{require(it in outcomes)} else null
        val rejected=trial=="declined" || trial=="worse"
        val sustained=outcome=="reuse" || (outcome==null && (basis=="repeated" || basis=="explicit"))
        val route=when {
            need=="answer" -> "direct"
            rejected -> "retain_current"
            trial=="unchanged" -> "revisit_need"
            gap=="direction" || outcome=="explore" -> "compare_options"
            outcome=="act" -> "single_action"
            need=="document" -> if(sustained)"reusable_document" else "single_document"
            !sustained -> "reversible_sample"
            need=="automation" -> "reuse_or_skill"
            need=="interaction" -> "local_application"
            else -> "inspect_host_gap"
        }
        val check=when(route){
            "single_action" -> "Verify the requested effect on the original target. Starting an action is not proof. Do not replay an unknown result."
            "compare_options" -> "Compare feasible options against the goal. Leave the decision open."
            "retain_current" -> "Keep the working version. Exclude the rejected change, not the original goal."
            "revisit_need" -> "Compare the observed friction with the original goal before another trial."
            else -> when(need){
                "document" -> "Read the final file as its intended audience. Test a changed or removed detail."
                "interaction" -> "Exercise the first action, undo, reopen and compare the saved result."
                "automation" -> "Dry run once, replay a duplicate, verify cancellation. No automatic schedule."
                "integration" -> "Verify the existing API and test absence of the optional module."
                else -> "Check the explicit constraint directly."
            }
        }
        val deliverable=route !in setOf("direct","single_action","compare_options","retain_current","revisit_need")
        val review=deliverable && impact!="ordinary"
        val plan=JSONObject().put("route",route).put("acceptance",check)
            .put("reviewerLimit",if(review)1 else 0)
            .put("needsAuthorization",impact=="external")
            .put("repairLimit",if(deliverable)2 else 0).put("basis","caller_supplied").put("autoPromote",false)
        when(route){
            "reuse_or_skill" -> plan.put("experiment","Replay existing inputs without re-entry. Compare effort and failures against today's workflow. Try an existing Routine before building a Skill.")
            "reversible_sample" -> plan.put("experiment","Test the obstacle in the current setting with a disposable alternative. Do not assume the proposed format solves it.")
            "local_application" -> plan.put("experiment","Prototype the repeated interaction. Check whether a reusable action already covers it before adding a persistent screen.")
            "inspect_host_gap" -> plan.put("experiment","Probe the smallest missing capability and its failure case before proposing a host change.")
        }
        if(gap!="none" && !rejected && trial!="unchanged" && need!="answer"){
            val independent=if(outcome=="act")"Check the current target and available actions without changing it." else when(need){
                "document" -> "Draft a short excerpt using confirmed facts and placeholders."
                "interaction" -> "Sketch the common first action and how to undo it."
                "automation" -> "Walk a synthetic input through the common steps and check for duplicates."
                else -> "Compare documented interfaces and identify a read-only compatibility check."
            }
            val hold=buildList {
                if(gap=="direction")add("Choice-dependent changes")
                if(gap=="access" || impact!="ordinary")add("Restricted data, commitments and external actions")
            }
            val split=JSONObject().put("independent",independent).put("hold",hold.joinToString(". "))
            if(trial!="skipped" && gap=="direction")split.put("clarify","Ask only what would change the result.")
            if(outcome!="act" && (sustained || need=="integration"))split.put("background","task_delegate research for independent checks, handoff for the immediate reply")
            plan.put("split",split)
        }
        // Scope is read-only. The host owns admission, identity, retries and authority.
        if(review){
            val recommendation=JSONObject().put("member","matsu_proof")
                .put("state","suggested")
                .put("authorTool","task_review")
                .put("when","If offered to the delegated developer, supply only path after saving a local file. A request is not a verdict.")
                .put("evidence",when(need){
                    "document" -> "Compare the saved revision with the original constraints. Report a retained detail and any discrepancy."
                    "interaction" -> "Report the observed state before and after undo and reopen."
                    "automation" -> "Compare side effects on first run, replay and cancellation."
                    else -> "Compare observed behavior with and without the dependency."
                })
            if(need=="document")plan.put("proof","matsu_proof.readback")
            val method=when(need){
                "document" -> "@revision:"
                "interaction" -> "@controls:"
                else -> null
            }
            if(method!=null)recommendation.put("skill_call",JSONObject()
                .put("namespace","matsu_proof").put("action","resource")
                .put("args",JSONObject().put("name","method").put("query",method).put("limit",1)))
            plan.put("review",recommendation)
        }
        if(trial=="skipped")plan.put("feedback","No conclusion. Continue without asking again.")
        return plan
    }
}
