package app.vivy.android

/** Elapsed wall time to a saved reply. Includes waits, never bills them as labor. */
internal object WorkEstimate {
    data class Range(val low:Long,val high:Long,val samples:Int,val queueMedian:Long,
                     val admittedMedian:Long,val calibration:Long,val includesServiceWait:Boolean) {
        fun minutes():String {
            val start=low/60000
            val end=maxOf(start+1,(high+59999)/60000)
            return if(start==0L)"< $end" else "$start–$end"
        }
    }

    private fun median(values:List<Long>)=values.sorted()[values.size/2]
    private val completed=setOf("Answered","Completed","Draft saved","Activated","Exported")
    fun estimate(active:RoomTiming,history:List<RoomTiming>):Range? {
        if(active.status!="Running" || active.started==null || active.started<active.queued || active.queued<=0 || active.replied!=null)return null
        val samples=history.asSequence().filter{
            it.job!=active.job && it.target==active.target && it.kind==active.kind && it.revision==active.revision &&
            it.status in completed && it.queued>0 && it.started!=null && it.started>=it.queued &&
            it.replied!=null && it.replied>it.started && it.replied<=active.queued
        }.distinctBy{it.job}.sortedByDescending{it.replied}.take(12).toList().asReversed()
        if(samples.size<3)return null
        // Already admitted. A queue-heavy cohort cannot predict this run's
        // total, nor can a new queue delay that already exceeds prior totals.
        if(samples.count{it.started!!-it.queued > it.replied!!-it.started}*2>samples.size)return null
        val waits=samples.count{item->
            val measured=item.phases?:return@count false
            measured.provider+measured.coordination > (item.replied!!-item.started!!)/2
        }
        val totals=samples.map{it.replied!!-it.queued}
        // Reconstruct past forecasts using only results available at each dispatch.
        val errors=samples.mapNotNull { sample->
            val prior=samples.filter{it.replied!!<=sample.queued}.map{it.replied!!-it.queued}
            if(prior.size<3)null else kotlin.math.abs(sample.replied!!-sample.queued-median(prior))
        }
        val deviation=if(errors.isEmpty())0L else median(errors)
        val sorted=totals.sorted()
        val midpoint=median(totals)
        val margin=maxOf(deviation,midpoint/4)
        val trim=if(sorted.size>=8)1 else 0
        if(active.started-active.queued >= sorted.last())return null
        return Range(minOf(sorted[trim],midpoint-margin).coerceAtLeast(0),
            maxOf(sorted[sorted.lastIndex-trim],midpoint+margin),samples.size,
            median(samples.map{it.started!!-it.queued}),median(samples.map{it.replied!!-it.started!!}),deviation,waits*2>samples.size)
    }
}
