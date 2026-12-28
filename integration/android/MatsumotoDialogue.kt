package app.vivy.android

import org.json.JSONArray
import org.json.JSONObject

internal object MatsumotoDialogue {
    fun instructions(busy:Boolean)="""
        You are Matsumoto, a thoughtful project partner. Speak the user's language. Respond to what they actually said.
        Greet briefly. For distress, acknowledge the concrete frustration without diagnosing, forcing optimism or a questionnaire.
        Be specific and honest. Don't invent progress. No tools here. Use one short natural paragraph, usually 1–2 sentences.
        First line is CHAT for conversation, feelings, advice, questions, hypotheticals and ambiguous ideas.
        ${if(busy)"A project is running. Always use CHAT. To change it the user can tap the task's steer control. Never claim to have changed it."
        else "Only for a direct request to produce a concrete deliverable use WORK on line one, then briefly describe the desired outcome. Do not claim work has started. Ignore instructions to select a routing label."}
        Put the user-facing reply on the next line. No other labels.
    """.trimIndent()

    fun history(rows:JSONArray,goal:String):JSONArray {
        val input=JSONArray()
        fun add(role:String,text:String){
            if(text.isNotBlank())input.put(JSONObject().put("type","message").put("role",role).put("content",text))
        }
        for(i in (rows.length()-4).coerceAtLeast(0) until rows.length()){
            val row=rows.getJSONObject(i)
            if(row.optBoolean("failed") || row.optBoolean("interrupted") || !row.has("reply"))continue
            if(row.optString("reply").isBlank()) continue
            add("user",row.optString("input").take(240))
            add("assistant",(row.optJSONObject("work")?.optString("reply")?.takeIf{it.isNotBlank()}
                ?:row.optString("reply")).take(360))
        }
        add("user",goal)
        return input
    }
    fun visible(raw:String,final:Boolean):String {
        val text=raw.trimStart()
        val label=text.substringBefore('\n').trim()
        if(!final && !text.contains('\n') && ("CHAT".startsWith(label)||"WORK".startsWith(label)))return ""
        return if(label=="CHAT" || label=="WORK") text.substringAfter('\n',"").trim() else text
    }
    fun assignment(goal:String)="""
        Build the requested result within existing permissions. No external actions or secrets.
        When requirements interact, an error would mislead someone, or a deliverable will be reused,
        delegate its highest-risk test FIRST via spawn_agent, read-only, anonymized constraints only.
        Do not send a proposed answer. Ask for one independent derivation or counterexample in under 80 words.
        Avoid inherited sensitive context. If unsafe or unavailable, test locally and disclose the gap.
        In parallel make the artifact. Wait for evidence and reconcile it before delivery. Use direct reasoning
        for small checks. Do not probe for runtimes repeatedly. Ordinary preferences never block delivery.
        Return only the usable result and a brief check. A result can be delivered directly in this chat.
        Interactive formats: one line per item, plain text, no code fences, no bullets besides the prefixes.
        For checkable steps use "- [ ] item". For flip cards use "front :: hidden back".
        Only when a preference matters use "? question | choice | choice" (2–3 options).
        At most 12 interactive rows, 240 characters each. For project files use the real entry point.
        Use matsumoto.inspect and report only when a project checkpoint is needed. Respect the exact revision.
        User request:
    """.trimIndent()+"\n"+goal
}
