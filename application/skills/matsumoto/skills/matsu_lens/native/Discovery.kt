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
        val sustained=basis=="repeated" || basis=="explicit"
        val route=when {
            need=="answer" -> "direct"
            need=="document" -> "reusable_document"
            !sustained -> "reversible_sample"
            need=="automation" -> "reuse_or_skill"
            need=="interaction" -> "local_application"
            else -> "inspect_host_gap"
        }
        val check=when(need){
            "document" -> "Read the final file as its intended audience. Test a changed or removed detail."
            "interaction" -> "Exercise the first action, undo, reopen and compare the saved result."
            "automation" -> "Dry run once, replay a duplicate, verify cancellation. No automatic schedule."
            "integration" -> "Verify the existing API and test absence of the optional module."
            else -> "Check the explicit constraint directly."
        }
        return JSONObject().put("route",route).put("acceptance",check)
            .put("reviewerLimit",if(impact=="ordinary")0 else 1)
            .put("needsAuthorization",impact=="external")
            .put("repairLimit",2).put("basis","caller_supplied").put("autoPromote",false)
    }
}
