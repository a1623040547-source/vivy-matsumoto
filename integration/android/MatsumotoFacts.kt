package app.vivy.android

/** Closed, offline check of explicitly grouped additive decisions. No draft or critic supplies operands. */
internal object MatsumotoFacts {
    private val group=Regex("""\b([A-Za-z][A-Za-z0-9_-]{0,23})(?:\s*:\s*|\s+)([0-9]+(?:\s*,\s*[0-9]+)+)""")
    private val additive=Regex("""(?i)\b(sum|total|add|combined)\b""")
    // Recognize a bare quantity per unit, never interpret arbitrary modifiers as an instruction to sum all values.
    private val scope=Regex("""(?i)^(?:sum|total|add)(?: (?:[a-z-]+ )?[a-z-]+s)? per [a-z-]+$""")
    private val ambiguous=Regex("""(?i)\b(unique|distinct|deduplicate|weighted|positive|negative|not|never|except|unless|average|minus|subtract|ignore|instead|only|without|maximum|minimum|multiply|double|each time|prior|before|after)\b""")
    private const val word="([A-Za-z][A-Za-z-]{0,23})"
    private val branch=Regex("""(?i)\b$word\s+(?:if\s+(?:the\s+)?(?:sum|total)\s+(?:is\s+)?)?(?:(at least|at most|above|below|more than|less than|over|under|>=|<=|>|<)\s*([0-9]+)|(?:at\s+)?([0-9]+)\s+or\s+(more|fewer|less|higher|lower|above|below))\s*[,.;]?\s*(?:else|otherwise)\s+$word\b""")
    private val priority=Regex("""(?i)\b(?:any\s+)?$word(?:\s+[a-z-]+)?\s+overrides?\s+(?:(?:both|all|everything)\s+)?(?:with|to)\s+$word\b""")
    data class Row(val id:String,val values:List<Int>,val flag:String,val decision:String){
        val line get()=id+" · "+values.joinToString(" + ")+" = "+values.sum()+
            (if(flag.isBlank())"" else " · $flag")+" → "+decision
    }
    class Check(val rule:String,val rows:List<Row>,private val unit:String?){
        val table get()=if(unit==null)rows.joinToString("\n"){it.line} else buildString {
            append("| $unit | Calculation | Decision |\n|---|---|---|")
            for(row in rows){
                val calculation=row.values.joinToString(" + ")+" = "+row.values.sum()
                val flag=row.flag.takeIf{it.isNotEmpty()}?.let{" · $it"}.orEmpty()
                append("\n| ${row.id} | $calculation | ${row.decision}$flag |")
            }
        }
        val note get()="$rule\n\n$table"
        // Exact complete reconstruction only. A matching fragment cannot absolve contradictory prose.
        fun matches(body:String)=body.trim()==note
    }
    class Result(val check:Check?)
    fun inspect(source:String):Result? {
        if(source.length !in 1..4000 || !additive.containsMatchIn(source))return null
        val groups=group.findAll(source).toList()
        if(groups.size<2)return null
        return Result(parse(source,groups))
    }
    private fun parse(source:String,groups:List<MatchResult>):Check? {
        if(groups.size>12 || groups.distinctBy{it.groupValues[1].lowercase()}.size!=groups.size)return null
        val prefix=source.substring(0,groups.first().range.first).trim()
        if(ambiguous.containsMatchIn(prefix) || !additive.containsMatchIn(prefix))return null
        val terms=prefix.split(Regex("""[.!?;\n]+""")).map{it.trim()}.filter{it.isNotEmpty()}
        val operand=terms.singleOrNull{scope.matches(it)}?:return null
        if(terms.filterNot{it==operand}.any{term->
                !(branch.matches(term) || priority.matches(term) ||
                    Regex("""(?i)^(?:write|make|create) (?:a |an )?(?:[a-z-]+ ){0,4}(?:note|guide|table)$""").matches(term) ||
                    Regex("""(?i)^(?:classify|evaluate|calculate|show):?$""").matches(term))
            })return null
        val match=branch.findAll(prefix).singleOrNull()?:return null
        val v=match.groupValues
        val n=(v[3]+v[4]).toIntOrNull()?:return null
        val op=when((v[2]+v[5]).lowercase()){
            "at least",">=","more","higher" -> "≥"
            "at most","<=","less","fewer","lower" -> "≤"
            "above" -> if(v[4].isEmpty())">" else "≥"
            "below" -> if(v[4].isEmpty())"<" else "≤"
            "more than","over",">" -> ">"
            "less than","under","<" -> "<"
            else -> return null
        }
        val override=priority.findAll(prefix).toList()
        if(override.size>1)return null
        val flag=override.firstOrNull()?.groupValues?.get(1).orEmpty()
        val action=override.firstOrNull()?.groupValues?.get(2).orEmpty()
        val rest=priority.replace(branch.replace(prefix," ")," ")
        if(Regex("""(?i)[0-9<>%+*/=]|\b(or|and|if|override[s]?|else|otherwise|when|but|then|limit|until|above|below|unless)\b""").containsMatchIn(rest))return null
        if((listOf(v[1],v[6],action).distinctBy{it.lowercase()}.size!=3))return null
        val rows=groups.mapIndexed{i,g->
            val end=groups.getOrNull(i+1)?.range?.first?:source.length
            val tag=source.substring(g.range.last+1,end).trim(' ','.',',',';', '\n','\t')
            if(tag.isNotEmpty() && !tag.equals(flag,true))return null
            val values=g.groupValues[2].split(',').map{it.trim().toIntOrNull()?.takeIf{it<=1000000}?:return null}
            if(values.size>32)return null
            val total=values.sum()
            val hit=when(op){"≥"->total>=n; "≤"->total<=n; ">"->total>n; else->total<n}
            Row(g.groupValues[1],values,tag,if(tag.isNotEmpty())action else if(hit)v[1] else v[6])
        }
        val rule="Sum each group. Total $op $n → "+v[1]+". Otherwise → "+v[6]+"."+
            (if(flag.isEmpty())"" else " A group marked “$flag” always takes $action.")
        val format=terms.singleOrNull{it.endsWith(" table",true)}
        if(format!=null){
            val title=format.substringAfter(' ').replaceFirst(Regex("(?i)^an? (?:reusable )?"),"").replaceFirstChar{it.uppercase()}
            val unit=operand.substringAfterLast(' ').replaceFirstChar{it.uppercase()}
            val instructions=listOfNotNull(operand,match.value,override.firstOrNull()?.value)
                .joinToString("\n"){"- $it."}
            return Check("# $title\n\n$instructions",rows,unit)
        }
        return Check(rule,rows,null)
    }
}
