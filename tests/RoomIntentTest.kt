package app.vivy.android

import org.json.JSONObject
import java.util.UUID

fun main(){
    val addressed="/local/example.demo\nUpdate the label"
    check(RoomIntent.selected(addressed,"[做] /local/example.demo"))
    check(!RoomIntent.selected(addressed,"[做] /local/example.other"))
    check(!RoomIntent.selected("Leave /local/a.demo alone, change this one","[做] /local/a.demo"))
    check(!RoomIntent.selected(addressed,"[做] ok"))
    for(s in listOf("Use this","/local/demo","/local/a.b /local/b.c","/shared/a","/local/a/../b","/local/a /vivy","https://test/local/a"))check(RoomIntent.explicit(s)==null)
    check(RoomIntent.selected("In Atlas please add a legend","[做] Atlas"))
    check(RoomIntent.selected("请给星图添加图例","[做] 星图"))
    check(!RoomIntent.selected("请给星图项目添加图例","[做] 星图"))
    check(!RoomIntent.selected("In Atlas App add a legend","[做] Atlas"))
    check(!RoomIntent.selected("In The Atlas add a legend","[做] Atlas"))
    check(RoomIntent.selected("In Atlas App add a legend","[做] Atlas App"))
    for(msg in listOf("Leave Atlas alone","In Atlas Pro save a note","In Atlas and Ocean add a label","不要给星图添加说明","For Atlas do not edit this","In Atlas add this to /local/x.y"))
        check(!RoomIntent.selected(msg,if("星图" in msg)"[做] 星图" else "[做] Atlas"))
    check(RoomIntent.selected("在Amber工程的files/amber.txt写入东廊并复读核对","[做] Amber"))
    check(RoomIntent.selected("再到Maple工程的files/maple.txt写入南窗并检查","[做] Maple"))
    check(RoomIntent.selected("在Amber写入东廊到files/amber.txt并复读核对","[做] Amber"))
    check(RoomIntent.selected("请在星图项目里重新排列图例","[做] 星图"))
    for(msg in listOf("在Amber工程的文件里不要写入","在Amber工程内先别动文件","再到Amber工程里不需要修改",
        "在Amber工程的文件中写入，同时在Maple工程里更新","在Amber和Maple工程里修改",
        "在Amber工程与Maple工程里添加内容","在AmberPlus工程的文件中写入","在Amber工程的文件中能改吗？",
        "在Amber工程的文件里只读不写","在Amber工程的文件里写入 /local/org.demo"))
        check(!RoomIntent.selected(msg,"[做] Amber")){msg}
    for(msg in listOf("周报整理好以后，把预算表放到Atlas里","把界面标题的字号缩小一点，交给Atlas","Atlas 的结果页麻烦再精简些","能帮我把 Atlas 工程里的横幅挪一下吗"))
        check(RoomIntent.selected(msg,"[做] Atlas")){msg}
    for(msg in listOf("请勿处理Atlas里的照片","等一下，先别写入Atlas","给AtlasBeta调整字体","我举例说的是Atlas","把图片放到files/Atlas.png","给另一个项目增加图例"))
        check(!RoomIntent.selected(msg,"[做] Atlas")){msg}
    check(!RoomIntent.selected("给星图国际版添加图例","[做] 星图"))
    check(!RoomIntent.selected("参考星图的布局，给当前应用换个首页。","[做] 星图"))
    check(!RoomIntent.selected("/local/example.demo\\n不要修改文件","[做] /local/example.demo"))
    for(msg in listOf("把 Atlas 的配色用在本应用","将Atlas的样式迁到首页","复制 Atlas 的布局到当前应用","把Atlas的配色用在另一个项目","我很喜欢Atlas","拿Atlas的排版举个例子"))
        check(!RoomIntent.selected(msg,"[做] Atlas")){msg}
    val room=UUID.randomUUID().toString()
    val target=JSONObject().put("path","/local/gallery").put("id","gallery").put("revision","r8")
    val original=JSONObject().put("uid","first").put("input","Add text alternatives to the gallery")
    val later=JSONObject().put("uid","next").put("input","Please go ahead")
    val order=RoomIntent.bind(room,original,later,"/local/gallery",target)
    check(order.goal==original.getString("input") && order.correction==later.getString("input"))
    fun reject(f:()->Unit){check(runCatching(f).isFailure)}
    reject{RoomIntent.bind(room,original,later,"",target)}
    reject{RoomIntent.bind(room,original,later,"/local/unrelated",target)}
    reject{RoomIntent.bind(room,original,original,order.path,target)}
    fun response()=JSONObject().put("sourceUid","first").put("goal",order.goal).put("target",order.target())
        .put("thread","new").put("job","job1").put("status","pending")
    val doc=JSONObject().put("project","gallery").put("path","files/a.txt").put("revision","r9")
        .put("content","abc").put("sha256","ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    check(order.checked(doc)?.getString("excerpt")=="abc")
    for((field,value) in mapOf("project" to "other","content" to "modified","revision" to "r8","path" to "files/../abc.txt"))
        check(order.checked(JSONObject(doc.toString()).put(field,value))==null)
    val pending=order.verify(response(),"old")
    check(order.verify(response(),"new",pending)==pending)
    val cancelled=JSONObject().put("status","cancelled").put("sourceUid","first")
    val fence=order.verify(cancelled,"old")
    check(fence.job.isEmpty() && order.verify(cancelled,"old",fence)==fence)
    reject{order.verify(response(),"old",fence)}
    reject{order.verify(cancelled,"old",pending)}
    reject{order.verify(response().put("goal",later.getString("input")),"old")}
    reject{order.verify(JSONObject(cancelled.toString()).put("job","orphan"),"old")}
    reject{order.verify(JSONObject(cancelled.toString()).put("sourceUid","next"),"old")}
    reject{RoomIntent.bind(room,JSONObject(original.toString()).put("queued",true),later,order.path,target)}
    reject{order.verify(response(),"new")}
    reject{order.verify(response().put("sourceUid","next"),"old")}
    reject{order.verify(response().put("target",target.put("revision","r9")),"old")}
    reject{order.verify(response().put("job","job2"),"old",pending)}
    reject{order.verify(response().put("status","completed"),"old",pending)}
    check(order.observe(response().put("runStatus","Running"),"old",pending).runStatus==null)
    val accepted=response().put("status","accepted").put("runStatus","Running")
    val observed=order.observe(accepted,"old",pending)
    check(observed.receipt.job=="job1" && observed.runStatus=="Running")
    reject{order.observe(response(),"old",observed.receipt)}
    reject{order.observe(JSONObject(accepted.toString()).put("job","unrelated"),"old",pending)}
    check(order.observe(accepted.put("runStatus","unavailable"),"old",observed.receipt).runStatus==null)
    check(observed.phase()==RoomIntent.Phase.RUNNING)
    check(order.observe(response(),"old",pending).phase()==RoomIntent.Phase.WAITING)
    check(order.observe(accepted,"old",observed.receipt).phase()==RoomIntent.Phase.UNKNOWN)
    val interrupted=order.observe(accepted.put("runStatus","Interrupted"),"old",observed.receipt)
    check(interrupted.phase()==RoomIntent.Phase.RECOVERING)
    val restored=order.observe(accepted.put("runStatus","Completed"),"old",interrupted.receipt)
    check(restored.phase()==RoomIntent.Phase.FINISHED)
    reject {order.observe(accepted.put("thread","other"),"old",interrupted.receipt)}
    val stopped=order.verify(response().put("status","cancelled"),"old",pending)
    reject{order.verify(response().put("status","accepted"),"old",stopped)}
    check(order.verify(response(),"old",pending)==pending)
    println("PASS immutable request, distinct execution, target revision, stale receipt, cancellation and replay")
}
