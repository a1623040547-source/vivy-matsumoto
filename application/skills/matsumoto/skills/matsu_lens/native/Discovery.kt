package app.vivy.android

import org.json.JSONObject

/** Decide the smallest testable step from observed needs, never grant authority. */
internal object Discovery {
    fun plan(input:JSONObject):JSONObject {
        val need=input.getString("need")
        val basis=input.getString("basis")
        val impact=input.getString("impact")
        require(need in setOf("answer","document","interaction","automation","integration"))
        require(basis in setOf("unknown","once","repeated","explicit"))
        require(impact in setOf("ordinary","consequential","external"))
        // Evidence describes this candidate only. Silence is not an outcome.
        val trial=input.optString("trial","unknown")
        require(trial in setOf("unknown","skipped","helped","unchanged","worse","declined"))
        val rejected=trial=="declined" || trial=="worse"
        val sustained=basis=="repeated" || basis=="explicit"
        val route=when {
            need=="answer" -> "direct"
            rejected -> "retain_current"
            trial=="unchanged" -> "revisit_need"
            need=="document" -> "reusable_document"
            !sustained -> "reversible_sample"
            need=="automation" -> "reuse_or_skill"
            need=="interaction" -> "local_application"
            else -> "inspect_host_gap"
        }
        val check=when(route){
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
        val plan=JSONObject().put("route",route).put("acceptance",check)
            .put("reviewerLimit",if(impact=="ordinary")0 else 1)
            .put("needsAuthorization",impact=="external")
            .put("repairLimit",if(route=="retain_current" || route=="revisit_need")0 else 2).put("basis","caller_supplied").put("autoPromote",false)
        when(route){
            "reuse_or_skill" -> plan.put("experiment","Replay existing inputs without re-entry. Compare effort and failures against today's workflow. Try an existing Routine before building a Skill.")
            "reversible_sample" -> plan.put("experiment","Test the obstacle in the current setting with a disposable alternative. Do not assume the proposed format solves it.")
            "local_application" -> plan.put("experiment","Prototype the repeated interaction. Check whether a reusable action already covers it before adding a persistent screen.")
            "inspect_host_gap" -> plan.put("experiment","Probe the smallest missing capability and its failure case before proposing a host change.")
        }
        if(route=="reusable_document" && impact!="ordinary")plan.put("proof","matsu_proof.readback")
        if(trial=="skipped")plan.put("feedback","No conclusion. Continue without asking again.")
        return plan
    }
}
