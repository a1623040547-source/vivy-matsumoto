package app.vivy.android

import org.json.JSONObject

fun main() {
    val event = JSONObject().put("sourceUid","turn").put("slot","review").put("thread","room").put("job","job")
    val order = JSONObject().put("sourceUid","turn/review").put("thread","room").put("job","job")
    fun changed(obj: JSONObject, field: String) = JSONObject(obj.toString()).put(field,"another")
    for ((status,label) in mapOf("Completed" to MatsuText.check_ended,"Running" to MatsuText.check_running,
        "Cancelled" to MatsuText.check_cancelled,"Failed" to MatsuText.check_failed,"Interrupted" to MatsuText.unknown_result)) {
        order.put("runStatus",status)
        check(MatsuRecovery.progress(event,order)==label)
        for (field in listOf("sourceUid","job","thread"))
            check(MatsuRecovery.progress(event,changed(order,field))==MatsuText.missing_result)
    }
    check(MatsuRecovery.progress(event,null)==MatsuText.missing_result)
    check(MatsuRecovery.origin(event.put("slot",""))==null)
    val row = JSONObject().put("uid","turn").put("core","interrupted").put("input","Review")
        .put("thread","room").put("job","job")
    val receipt = JSONObject().put("sourceUid","turn").put("goal","Review").put("status","Paused")
        .put("thread","room").put("job","job")
    check(MatsuRecovery.canResume(row,receipt))
    for (field in listOf("sourceUid","job","thread","goal"))
        check(!MatsuRecovery.canResume(row,changed(receipt,field)))
    for (field in listOf("core","event","supersededBy"))
        check(!MatsuRecovery.canResume(changed(row,field),receipt))
    for (status in listOf("Failed","Interrupted","Running","Cancelled","Completed",""))
        check(!MatsuRecovery.canResume(row,receipt.put("status",status)))
    check(!MatsuRecovery.canResume(row.put("input",""),receipt.put("status","Paused").put("goal","")))
    println("Receipt identity, task status and resume checks passed")
}
