package app.vivy.android

import android.database.sqlite.SQLiteDatabase
import java.time.Instant
import org.json.JSONObject

/** Run twice with the same private test path, first write, then reopen. */
fun main(args:Array<String>){
    val db=SQLiteDatabase.openOrCreateDatabase(args[1],null)
    val mount=JSONObject().put("id","one").put("path","/one")
    val owner="room/test"
    val day=1700000000000L
    fun stamp(ms:Long)=Instant.ofEpochMilli(ms).toString()
    if(args[0]=="write"){
        RoomOrders(db)
        db.execSQL("CREATE TABLE turns(thread,seq INTEGER,role,body,recordedAt,replyJob,startJob)")
        db.execSQL("CREATE TABLE turn_runs(thread,seq INTEGER,job,status,activity)")
        db.execSQL("CREATE TABLE room_turns(scope,origin,thread,job,seq INTEGER)")
        db.execSQL("CREATE TABLE room_agents(scope,thread)")
        db.execSQL("INSERT INTO room_agents VALUES('$owner/concurrent','front')")
        for((i,seconds) in listOf(60,60,60,90,120,120,0).withIndex()){
            val start=day+i*600000
            val source=JSONObject().put("thread","front").put("sourceUid","m$i").put("slot","s")
                .put("sourceMount",mount).put("queuedAtMs",start)
            db.execSQL("INSERT INTO room_orders VALUES(?,?,?,?,?,?,?,'accepted')",
                arrayOf(owner,"m$i/s",source.toString(),mount.toString(),"goal","t$i","j$i"))
            db.execSQL("INSERT INTO room_turns VALUES('$owner','m$i','front','f$i',$i)")
            db.execSQL("INSERT INTO turns VALUES('front',$i,'user','original',?,null,'f$i')",arrayOf(stamp(start)))
            db.execSQL("INSERT INTO turns VALUES('t$i',1,'user','goal',?,null,null)",arrayOf(stamp(start+5000)))
            db.execSQL("INSERT INTO turn_runs VALUES('t$i',1,'j$i',?,null)",arrayOf(if(seconds==0)"Running" else "Completed"))
            if(seconds>0)db.execSQL("INSERT INTO turns VALUES('t$i',2,'assistant','result',?,'j$i',null)",arrayOf(stamp(start+seconds*1000)))
        }
    }
    fun rows()=RoomTiming.read(db,owner,mount)
    val all=rows()
    check(all.size==7)
    check(RoomTiming.read(db,owner,JSONObject(mount.toString()).put("path","/two")).isEmpty())
    val active=all.first()
    fun forecast(history:List<RoomTiming>)=WorkEstimate.estimate(active,history)
    check(forecast(all.takeLast(2))==null)
    check(forecast(all.map{it.copy(revision=true)})==null)
    check(forecast(all.map{it.copy(status="Failed")})==null)
    check(forecast(all.map{it.copy(target="another")})==null)
    check(forecast(all.map{it.copy(replied=active.queued+1)})==null)
    val range=checkNotNull(forecast(all+all))
    check(range.samples==6 && range.queueMedian==5000L && range.admittedMedian==85000L)
    check(range.calibration==60000L && range.low<=135000L && range.high>=135000L)
    check(forecast(all.takeLast(3))!!.high<135000)
    check(!range.includesServiceWait)
    check(forecast(all.map{if(it.replied!=null)it.copy(started=it.replied-1000) else it})==null)
    check(WorkEstimate.estimate(active.copy(started=active.queued+180000),all)==null)
    check(RoomTiming.phases("[]",0,1000)==null)
    val task=JSONObject()
    TaskTrace.append(task,1,"model",JSONObject().put("providerMs",32000).put("coordinationMs",4000),0)
    TaskTrace.append(task,2,"build",JSONObject(),38000)
    TaskTrace.append(task,3,"handoff",JSONObject(),47000)
    TaskTrace.append(task,4,"end",JSONObject(),55000)
    val log=task.getJSONArray("activity").toString()
    check(RoomTiming.phases(log,0,55000)==RoomTiming.Phases(9000,32000,4000,10000))
    check(RoomTiming.phases(log,0,13000)==null)
    check(forecast(all.map{it.copy(phases=RoomTiming.Phases(0,50000,1000,0))})!!.includesServiceWait)
    if(args[0]=="reopen"){
        db.execSQL("UPDATE turn_runs SET activity=? WHERE job='j0'",arrayOf(log))
        check(rows().last().phases==RoomTiming.Phases(9000,32000,4000,10000))
        db.execSQL("UPDATE turns SET startJob='foreign' WHERE thread='front' AND seq=0")
        check(rows().size==6)
        db.execSQL("UPDATE room_orders SET state='pending' WHERE job='j6'")
        check(rows().isEmpty())
    }
    println("PASS ${args[0]} $range")
    db.close()
}
