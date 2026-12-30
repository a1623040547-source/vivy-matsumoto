package app.vivy.android

internal data class MatsuItem(val kind:String,val fields:List<String>)

internal fun parseItems(text:String):List<MatsuItem> {
    val fallback=listOf(MatsuItem("text",listOf(text)))
    if(text.length>4000 || text.contains("```") || text.contains("~~~"))return fallback
    val items=mutableListOf<MatsuItem>()
    var count=0
    for(raw in text.lines()){
        val line=raw.trim()
        if(line.isEmpty())continue
        val item=when {
            line.length>240 || raw.startsWith("    ") || raw.startsWith("\t")->null
            line.startsWith("- [ ] ") -> MatsuItem("check",listOf(line.drop(6).trim()))
            line.startsWith("? ") -> MatsuItem("poll",line.drop(2).split(" | ").map{it.trim()}).takeIf{it.fields.size in 3..4}
            line.contains(" :: ") && !line.startsWith("- ") && !line.startsWith("* ") &&
                !line.startsWith(">") && !line.startsWith("#") && !line.contains('`') -> MatsuItem("flip",line.split(" :: ").map{it.trim()}).takeIf{it.fields.size==2}
            else -> null
        }
        if(item!=null && item.fields.none {it.isEmpty() || (item.kind!="check" && (it.contains(" :: ") || it.contains(" | ")))}){
            if(++count>12)return fallback
            items.add(item)
        }else if(items.lastOrNull()?.kind=="text"){
            val previous=items.removeAt(items.lastIndex)
            items.add(MatsuItem("text",listOf(previous.fields.first()+"\n"+raw)))
        }else items.add(MatsuItem("text",listOf(raw)))
    }
    return if(count==0)fallback else items
}

// Restore interaction state by line and content. Never move a former choice
// to a different item after a grammar change.
internal fun itemKey(item:MatsuItem,index:Int):String {
    val tag=item.kind+"|"+item.fields.joinToString("\u0000")
    return "v2.$index."+java.util.UUID.nameUUIDFromBytes(tag.toByteArray())
}

// Parse only complete, regular pipe tables. Keep unknown markup verbatim.
internal data class NoteBlock(val text:String="",val rows:List<List<String>> = emptyList())
internal fun noteBlocks(body:String):List<NoteBlock>{
    if('|' !in body || "```" in body || "~~~" in body)return listOf(NoteBlock(body))
    val lines=body.lines()
    fun cells(line:String):List<String>? {
        val s=line.trim()
        if(!s.startsWith('|') || !s.endsWith('|') || "\\|" in s || '`' in s)return null
        return s.drop(1).dropLast(1).split('|').map{it.trim()}.takeIf{it.size in 2..10}
    }
    val out=mutableListOf<NoteBlock>()
    var start=0
    var i=0
    fun text(end:Int){
        val raw=lines.subList(start,end).joinToString("\n").trim('\n')
        if(raw.isNotEmpty())out.add(NoteBlock(raw))
    }
    while(i<lines.size){
        if(!lines[i].trimStart().startsWith('|')){i++;continue}
        val top=i
        while(i<lines.size && lines[i].trimStart().startsWith('|'))i++
        val grid=lines.subList(top,i).mapNotNull{cells(it)}
        if(grid.size!=i-top || grid.size !in 3..52 || grid.first().any{it.isBlank()} ||
            grid.any{it.size!=grid.first().size} || grid[1].any{!it.matches(Regex(":?-{3,}:?"))})continue
        text(top)
        out.add(NoteBlock(rows=listOf(grid.first())+grid.drop(2)))
        start=i
    }
    if(out.isEmpty())return listOf(NoteBlock(body))
    text(lines.size)
    return out
}

// Only a terminal, typed record can publish a control. Neither Markdown nor a
// partially streamed payload can change the meaning of a conversation.
internal object RoomInteraction {
    private const val prefix="@interaction"
    // One boundary for streaming, termination and replay. Keep literal code examples intact.
    private fun boundary(text:String):Int?{
        if('@' !in text)return null
        var fence=""
        var start=0
        while(start<text.length){
            val end=text.indexOf('\n',start).takeIf{it>=0}?:text.length
            val line=text.substring(start,end).trimStart()
            if(fence.isNotEmpty()){
                if(line.startsWith(fence) && line.drop(fence.length).isBlank())fence=""
            }else if(line.startsWith("```") || line.startsWith("~~~")){
                fence=line.takeWhile{it==line.first()}
            }else if(line.startsWith(prefix) && (line.length==prefix.length ||
                    line[prefix.length].isWhitespace() || line[prefix.length]=='['))return start
            start=end+1
        }
        return null
    }
    fun visible(stream:String):String {
        boundary(stream)?.let{return stream.take(it).trimEnd()}
        val tail=stream.substringAfterLast('\n')
        return if(tail.trimStart().startsWith("@") && prefix.startsWith(tail.trimStart()))
            stream.dropLast(tail.length).trimEnd() else stream
    }

    // Restore actual saved values only. A Markdown checkbox never becomes a submitted answer.
    fun legacy(row:org.json.JSONObject):List<String>{
        val events=row.optJSONObject("events")?:return emptyList()
        return parseItems(row.optString("reply")).mapIndexedNotNull{i,item->
            val n=events.optInt(itemKey(item,i),events.optInt("i$i"))
            when{
                item.kind=="check" && n==1 -> "✓ "+item.fields.first()
                item.kind=="poll" && n in 1 until item.fields.size -> item.fields[n]
                item.kind=="flip" && n==1 -> item.fields.last()
                else -> null
            }
        }
    }

    fun finish(row:org.json.JSONObject){
        if(row.has("interaction"))return
        if(row.optString("core")!="done"){
            if(row.optString("core") in setOf("interrupted","cancelled") && row.has("reply"))
                row.put("reply",visible(row.getString("reply")))
            return
        }
        val raw=row.optString("reply").trimEnd()
        val start=boundary(raw)?:return
        val body=raw.take(start).trimEnd()
        val data=runCatching{
            val token=org.json.JSONTokener(raw.substring(start).trimStart().removePrefix(prefix).trimStart())
            val list=token.nextValue() as org.json.JSONArray
            require(token.nextClean()=='\u0000')
            require(list.length() in 3..13)
            val fields=(1 until list.length()).map{(list.get(it) as String).trim()}
            require(fields.all{it.isNotBlank()})
            if(list.getString(0)=="detail"){
                require(fields.size==2 && fields.first().length<=100 && fields.last().length<=12000)
            }else require(fields.all{it.length<=240 && it.none(Char::isISOControl)})
            val type=list.getString(0)
            when(type){
                "choice","multiple"->require(fields.size in 3..9 && fields.drop(1).distinct().size==fields.size-1)
                "checklist"->require(fields.distinct().size==fields.size)
                "flip","detail"->require(fields.size==2)
                else->error("Unknown interaction")
            }
            org.json.JSONObject().put("type",type).put("fields",org.json.JSONArray(fields))
                .put("id",java.util.UUID.randomUUID().toString()).put("events",org.json.JSONObject())
                .put("optionIds",org.json.JSONArray(fields.map{java.util.UUID.randomUUID().toString()}))
        }.getOrNull()?:run{
            // Preserve readable content on malformed output without exposing framing.
            row.put("reply",body).put("interactionError",true)
            return
        }
        row.put("reply",body).put("interaction",data)
    }

    fun secondary(card:org.json.JSONObject):Boolean{
        val labels=card.getJSONArray("fields")
        val type=card.getString("type")
        return type=="detail" || type!="flip" && (labels.length()>5 ||
            (0 until labels.length()).sumOf{labels.getString(it).length}>260)
    }

    fun items(card:org.json.JSONObject):List<MatsuItem>{
        val data=card.getJSONArray("fields")
        val labels=(0 until data.length()).map{data.getString(it)}
        return when(card.getString("type")){
            "multiple"->listOf(MatsuItem("multiple",labels))
            "choice"->listOf(MatsuItem("poll",labels))
            "checklist"->labels.map{MatsuItem("check",listOf(it))}
            "flip"->listOf(MatsuItem("flip",labels))
            else->emptyList()
        }
    }
}

// The source is an immutable detail object. Disclosure never submits a choice.
internal data class ReadingSection(val title:String,val body:String)
internal data class ReadingOutline(val lead:String,val sections:List<ReadingSection>){
    fun expanded(index:Int,style:String,events:org.json.JSONObject):Boolean =
        events.optInt("open.$index",if(style=="brief" && index>0)0 else 1)==1

    companion object {
        fun parse(text:String):ReadingOutline? {
            // Keep uncertain block boundaries and document-wide Markdown intact.
            if(text.length<360 || text.contains('\r') || text.contains("```") || text.contains("~~~") ||
                text.contains("]:") || text.contains("\n# "))return null
            val marks=Regex("(?m)^## +([^\n]+)").findAll(text).toList()
            if(marks.size !in 2..16)return null
            val parts=marks.mapIndexed{i,m->
                val title=m.groupValues[1].trim()
                val body=text.substring(m.range.last+1,marks.getOrNull(i+1)?.range?.first?:text.length).trim('\n')
                if(title.isBlank() || title.length>100 || body.isBlank())return null
                ReadingSection(title,body)
            }
            return ReadingOutline(text.take(marks.first().range.first).trimEnd('\n'),parts)
        }
    }
}
