package app.vivy.android

import org.json.JSONObject

/** An interrupted notification and the original worker are separate jobs. */
internal object MatsuRecovery {
    fun origin(event:JSONObject):String? {
        if(listOf("sourceUid","slot","thread","job").any{event.optString(it).isBlank()})return null
        return event.getString("sourceUid")+"/"+event.getString("slot")
    }
    fun progress(event:JSONObject,order:JSONObject?):MatsuText {
        val key=origin(event)?:return MatsuText.missing_result
        if(order==null || key!=order.optString("sourceUid") || event.getString("job")!=order.optString("job") ||
            event.getString("thread")!=order.optString("thread"))return MatsuText.missing_result
        return when(order.optString("runStatus")){
            "Completed","Answered","Activated","Draft saved","Exported" -> MatsuText.check_ended
            "Running" -> MatsuText.check_running
            "Cancelled" -> MatsuText.check_cancelled
            "Failed","Provider failed" -> MatsuText.check_failed
            else -> MatsuText.unknown_result
        }
    }

    fun canResume(row:JSONObject,receipt:JSONObject):Boolean =
        row.optString("core")=="interrupted" && !row.has("event") && !row.has("supersededBy") &&
            receipt.optString("status")=="Paused" &&
            listOf("job","thread").all{row.optString(it).isNotBlank() && row.optString(it)==receipt.optString(it)} &&
            row.optString("uid").isNotBlank() && row.optString("uid")==receipt.optString("sourceUid") &&
            row.optString("input").isNotBlank() && row.optString("input")==receipt.optString("goal")
}
