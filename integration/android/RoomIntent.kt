package app.vivy.android

import org.json.JSONObject
import java.util.UUID

/** Immutable source and explicitly selected project for one Core job. */
internal class RoomIntent private constructor(
    val room:String, val source:String, val goal:String,
    val correctionUid:String, val correction:String,
    val path:String, val id:String, val revision:String
) {
    companion object {
        // Private rollout: only one literal local root in the original user turn.
        // Never resolve a target from generated text, a quoted path fragment or a previous chat.
        private val address=Regex("""/local/[A-Za-z][A-Za-z0-9_]*(?:[.][A-Za-z][A-Za-z0-9_]*)+""")
        fun explicit(body:String):String? {
            // A standalone addressee line is unambiguous. A path inside prose may be
            // a negative example or an exclusion, even when it is the only mention.
            if(body.length !in 1..1600 || body.substringAfter('\n',"").isBlank())return null
            val path=body.substringBefore('\n').trim()
            if(!address.matches(path) || listOf("/shared/","/vivy","/local/").any{it in body.substringAfter('\n')})return null
            return path
        }

        // The model nominates a literal name. Require a direct address in the
        // current message, never a substring of another project or a past turn.
        private val exclusion=Regex("""[？?]|(?:不要|不必|不能|不准|不可|不需要|不用|先别|别动|请勿|禁止|无需|暂缓|取消|仅供|举例|示例|假设|只读|能否|是否|不写|不改|不动|不做|不执行|不允许|不希望)|\b(?:not|never|don't|example|except|leave|ignore|avoid|without|unless)\b""",RegexOption.IGNORE_CASE)
        private val competing=Regex("""(?:项目|工程)[\s\S]*(?:项目|工程)|^\s*(?:和|与|或)|(?:和|与|或)[a-zA-Z0-9]+\s*(?:项目|工程)""")
        private val suffix=Regex("""^\s*(?:项目|工程|应用)(?![\s的中里内，。；、：,:])|^\s*(?:和|与|或)""")
        private val reference=Regex("""(?:参考|参照|借鉴|模仿|类似|仿照|照着|沿用|来自|比如|例如|对比|从|排除|除了|像)\s*$""")
        private val destination=Regex("""(?:在|给|为|把|到|进|至|对|将|交由|目标|项目|工程)\s*$""")
        // A transfer with a second destination has two different roles.
        // Do not guess ownership from the first name, even with no second
        // installed title (for example a reference to the open application).
        private val otherDestination=Regex("""(?:到|给|至|在|进|向)\s*[^，。！？；,\n]{0,32}(?:项目|工程|应用|软件|客户端|程序)""")
        private val possession=Regex("""^\s*(?:项目|工程|应用)?的""")
        private val transfer=Regex("""(?:到|给|至|在|进|向)\s*\S""")
        private val boundary=Regex("""^\s*(?:项目|工程|应用)?(?:[的中里内，。；、：,:]|$)""")
        // Preserve the old compact form only for adjacent Han runs where
        // even a dictionary word break cannot disambiguate title extensions.
        private val compactBoundary=Regex("""^(?:添加|新增|保存|写入|加上|生成|修改|更新|翻译|修复|创建|改成|增加)\s*\S""")
        private val englishScope=Regex("""(?:please\s+)?(?:in|for)\s+""",RegexOption.IGNORE_CASE)
        private val englishTail=Regex("""^(?:,\s*|\s+)(?!(?:and|or)\b)(?:please\s+)?[a-z]+\s+\S""")
        fun addressFor(body:String,answer:String):String? {
            val text=answer.trim()
            if(!text.startsWith("[做] ") || body.length !in 1..1600)return null
            val name=text.removePrefix("[做] ")
            explicit(body)?.let{return it.takeIf{it==name && !exclusion.containsMatchIn(body.substringAfter('\n'))}}
            if(exclusion.containsMatchIn(body))return null
            if(!Regex("""[\p{L}\p{N}][\p{L}\p{N} ._-]{0,79}""").matches(name) ||
                name!=name.trim() || listOf("/local/","/shared/","/vivy").any{it in body})return null
            // Intent and operation are chosen in the existing foreground turn.
            // Validate a verbatim user span, not an operation vocabulary. The
            // host also checks every competing installed label in this turn.
            val request=body.trim()
            val at=request.indexOf(name,ignoreCase=true)
            if(at<0 || request.length==name.length)return null
            val before=request.take(at)
            val after=request.drop(at+name.length)
            fun joined(c:Char?)=c!=null && (c=='_' || c.isDigit() || c.isLetter() && c.code !in 0x3400..0x9fff)
            if(joined(before.lastOrNull()) || joined(after.firstOrNull()))return null
            if(before.lastOrNull() in listOf('/','@','#','"','“','\u0060') ||
                after.startsWith("/") || after.startsWith(".") && after.getOrNull(1)?.isLetterOrDigit()==true)return null
            if(request.any{it.code in 0x3400..0x9fff}){
                if(competing.containsMatchIn(request) || suffix.containsMatchIn(after))return null
                if(reference.containsMatchIn(before))return null
                val directed=destination.containsMatchIn(before)
                val scoped=boundary.containsMatchIn(after)
                // A possessive inside a clause describes ownership, not a
                // destination. It is safe only as a topic or a direct address.
                if(!directed && (!scoped || before.isNotBlank() || after.isBlank()))return null
                if(otherDestination.containsMatchIn(after) ||
                    possession.containsMatchIn(after) && transfer.containsMatchIn(after))return null
                // Contiguous Han characters do not prove where a title ends.
                // For compact requests require an independently delimited title.
                if(name.last().code in 0x3400..0x9fff && after.firstOrNull()?.code in 0x3400..0x9fff &&
                    !scoped && !compactBoundary.containsMatchIn(after))return null
                if(name.first().code in 0x3400..0x9fff && before.lastOrNull()?.code in 0x3400..0x9fff && !directed)return null
                if((before+after).none{it.code in 0x3400..0x9fff})return null
            }else{
                // Preserve an explicit addressee boundary for multi-word names.
                if(!englishScope.matches(before) || !englishTail.containsMatchIn(after))return null
            }
            return name
        }
        fun selected(body:String,answer:String)=addressFor(body,answer)!=null

        // Caller must resolve user intent first. Never pass the ambient mount or a model summary.
        fun bind(room:String,origin:JSONObject,clarification:JSONObject?,explicitPath:String,target:JSONObject):RoomIntent {
            require(UUID.fromString(room).toString()==room)
            val uid=origin.getString("uid")
            val goal=origin.getString("input")
            val follow=clarification?.getString("uid").orEmpty()
            val text=clarification?.getString("input").orEmpty()
            require(uid.isNotBlank() && uid.length<=128 && goal.isNotBlank() && goal.length<=1600)
            require(clarification==null || follow!=uid && follow.isNotBlank() && follow.length<=128 && text.isNotBlank() && text.length<=1600)
            require(!origin.has("queued") && !origin.has("continuedBy") && !origin.has("work") && !origin.has("cancelled") && !origin.has("submissionUnknown"))
            require(explicitPath.startsWith("/") && target.getString("path")==explicitPath)
            require(!target.optBoolean("unavailable") && target.getString("id").isNotBlank() && target.getString("revision").isNotBlank())
            return RoomIntent(room,uid,goal,follow,text,explicitPath,target.getString("id"),target.getString("revision"))
        }
    }
    fun checked(doc:JSONObject):JSONObject? {
        val path=doc.optString("path")
        val text=doc.opt("content") as? String ?: return null
        val rev=doc.optString("revision")
        if(doc.optString("project")!=id || rev.isBlank() || rev==revision ||
            !path.startsWith("files/") || path.any{it.isISOControl()} || ".." in path ||
            !(path.endsWith(".md") || path.endsWith(".txt")) || text.isBlank() || text.length>12000)return null
        val hash=java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString(""){"%02x".format(it)}
        if(hash!=doc.optString("sha256"))return null
        return JSONObject().put("path",path).put("revision",rev).put("sha256",hash)
            .put("excerpt",text.trim().take(240).trimEnd{it.isHighSurrogate()}+if(text.trim().length>240)"…" else "")
    }
    fun target()=JSONObject().put("id",id).put("path",path).put("revision",revision)
    data class Receipt(val thread:String,val job:String,val status:String)
    enum class Phase(val fact:String,val en:String,val zh:String,val terminal:Boolean=false){
        CHECKING("Not yet confirmed.","I’m checking the project.","我在核对要改的项目。"),
        UNRESOLVED("No project was submitted.","I couldn’t submit that request. Nothing started.","这次没能提交，任务还没开始。",true),
        WAITING("Reserved, not yet started.","The project is waiting to start.","已登记，还没开始执行。"),
        RUNNING("Execution confirmed. No result yet.","Work has started.","已经开始处理了。"),
        FINISHED("Run ended. Changes not verified.","The run ended. I haven’t verified the changes.","执行结束了，文件改动还没核实。",true),
        RECOVERING("Interrupted. Outcome unconfirmed. Do not restart.","I’m checking where this left off.","我在核对上次处理到了哪一步。"),
        FAILED("Failed. Do not replay.","Work stopped before I could verify the result.","任务中断了，结果还没核实。",true),
        STOPPED("Cancelled. Do not replay.","Stopped. Earlier changes may remain.","已停止，之前的修改可能仍会保留。",true),
        UNKNOWN("Unknown. Never repeat.","I can’t confirm the outcome yet.","我暂时还不能确认结果。")
    }

    // Host lookup binds runStatus to turn 1, the original goal and the execution job.
    // A lease, a missing turn and a completed run without output prove no file changes.
    data class Observation(val receipt:Receipt,val runStatus:String?){
        fun phase()=when(receipt.status){
            "pending"->Phase.WAITING
            "cancelled"->Phase.STOPPED
            else->when(runStatus){
                "Running"->Phase.RUNNING
                "Completed"->Phase.FINISHED
                "Cancelled"->Phase.STOPPED
                "Interrupted","Paused"->Phase.RECOVERING
                "Failed","Provider failed"->Phase.FAILED
                else->Phase.UNKNOWN
            }
        }
    }
    fun observe(response:JSONObject,mounted:String,previous:Receipt):Observation {
        val receipt=verify(response,mounted,previous)
        val status=(response.opt("runStatus") as? String)?.takeIf{
            receipt.status=="accepted" && it.isNotBlank() && it!="unavailable"
        }
        return Observation(receipt,status)
    }

    fun verify(response:JSONObject,mounted:String,previous:Receipt?=null):Receipt {
        require(response.getString("sourceUid")==source)
        // Cancellation can win before the reserve transaction has stored a target.
        if(response.optString("status")=="cancelled" && response.isNull("target")){
            require(response.isNull("thread") && response.isNull("job") && response.isNull("goal"))
            val fenced=Receipt("","","cancelled")
            require(previous==null || previous==fenced)
            return fenced
        }
        require(response.getString("goal")==goal)
        val observed=response.getJSONObject("target")
        require(observed.getString("path")==path &&
            observed.getString("revision")==revision && observed.getString("id")==id)
        val next=Receipt(response.getString("thread"),response.getString("job"),response.getString("status"))
        require(next.thread.isNotBlank() && (previous!=null || next.thread!=mounted) && next.job.isNotBlank())
        require(next.status in setOf("pending","cancelled","accepted"))
        if(previous!=null)require(next.thread==previous.thread && next.job==previous.job &&
            (previous.status=="pending" || previous.status==next.status))
        return next
    }
}
