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
