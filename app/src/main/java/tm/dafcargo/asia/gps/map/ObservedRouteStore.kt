package tm.dafcargo.asia.gps.map

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import tm.dafcargo.asia.gps.cloud.CloudGpsSample
import tm.dafcargo.asia.gps.cloud.PairLink

internal data class ObservedPoint(val trip:String,val seq:Long,val measured:Long,val lat:Double,val lon:Double,val distance:Double,val stop:Long?)
internal fun validObserved(pair:PairLink,s:CloudGpsSample,now:Long):Boolean{
    val lat=s.lat?:return false;val lon=s.lon?:return false
    val age=if(s.stoppedSinceMillis!=null)420_000L else 120_000L
    return pair.driverUid.isNotBlank()&&s.measuredAtMillis>0&&s.ownerUid==pair.ownerUid&&s.driverUid==pair.driverUid&&s.generation==pair.generation&&s.active&&
        s.seq>0&&s.tripId.isNotBlank()&&lat.isFinite()&&lon.isFinite()&&lat in -85.05112878..85.05112878&&lon in -180.0..180.0&&
        s.distanceMeters.isFinite()&&s.distanceMeters>=0&&s.measuredAtMillis in (now-age)..now
}
internal fun observedRouteJson(points:List<ObservedPoint>):String{
    val lines=mutableListOf<List<ObservedPoint>>()
    var run=mutableListOf<ObservedPoint>()
    points.filter{it.lat.isFinite()&&it.lon.isFinite()&&it.lat in -85.05112878..85.05112878&&it.lon in -180.0..180.0}.sortedWith(compareBy<ObservedPoint>{it.measured}.thenBy{it.seq}).forEach{p->
        val last=run.lastOrNull()
        if(last!=null&&(last.trip!=p.trip||p.seq!=last.seq+1||p.measured-last.measured !in 1..420_000L)){
            if(run.size>=2)lines.add(run.toList());run=mutableListOf()
        }
        run.add(p)
    }
    if(run.size>=2)lines.add(run)
    return """{"type":"FeatureCollection","features":["""+lines.joinToString(","){r->
        """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":["""+
            r.joinToString(","){"[${it.lon},${it.lat}]"}+"]}}"
    }+"]}"
}
/** Owner-only observed snapshots, never reconstructed missing ticks or roads.
 * Stored by verified generation with a bounded 30-day/5000-point retention. */
internal class ObservedRouteStore(context:Context, name:String="cargo-observed-route.db"):SQLiteOpenHelper(context.applicationContext,name,null,1){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE route(owner TEXT NOT NULL,generation TEXT NOT NULL,trip TEXT NOT NULL,seq INTEGER NOT NULL,measured INTEGER NOT NULL,lat REAL NOT NULL,lon REAL NOT NULL,distance REAL NOT NULL,stop INTEGER,PRIMARY KEY(owner,generation,trip,seq))")
        db.execSQL("CREATE INDEX route_time ON route(owner,generation,measured)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){error("Route migration required")}
    @Synchronized fun clearOther(owner:String,generation:String?){
        if(generation==null)writableDatabase.delete("route","owner=?",arrayOf(owner))
        else writableDatabase.delete("route","owner=? AND generation!=?",arrayOf(owner,generation))
    }
    @Synchronized fun record(pair:PairLink,s:CloudGpsSample,now:Long){
        if(!validObserved(pair,s,now))return
        val db=writableDatabase;db.beginTransaction()
        try{
            db.insertWithOnConflict("route",null,ContentValues().apply{
                put("owner",pair.ownerUid);put("generation",pair.generation);put("trip",s.tripId);put("seq",s.seq);put("measured",s.measuredAtMillis)
                put("lat",s.lat);put("lon",s.lon);put("distance",s.distanceMeters);put("stop",s.stoppedSinceMillis)
            },SQLiteDatabase.CONFLICT_IGNORE)
            db.delete("route","measured<?",arrayOf((now-30L*86_400_000L).toString()))
            db.execSQL("DELETE FROM route WHERE rowid IN (SELECT rowid FROM route ORDER BY measured DESC LIMIT -1 OFFSET 5000)")
            db.setTransactionSuccessful()
        }finally{db.endTransaction()}
    }
    @Synchronized fun history(pair:PairLink):List<ObservedPoint> = readableDatabase.query("route",arrayOf("trip","seq","measured","lat","lon","distance","stop"),
        "owner=? AND generation=?",arrayOf(pair.ownerUid,pair.generation),null,null,"measured DESC,seq DESC","5000").use{c->
        buildList{while(c.moveToNext())add(ObservedPoint(c.getString(0),c.getLong(1),c.getLong(2),c.getDouble(3),c.getDouble(4),c.getDouble(5),if(c.isNull(6))null else c.getLong(6)))}
    }
    companion object{
        @Volatile private var instance:ObservedRouteStore?=null
        fun get(context:Context)=instance?:synchronized(this){instance?:ObservedRouteStore(context).also{it.setWriteAheadLoggingEnabled(true);instance=it}}
    }
}

// A course can only be inferred between consecutive fixes of the same trip.
// At a stop, across a gap, or within typical GPS jitter use a neutral badge.
internal fun course(a:ObservedPoint?, b:ObservedPoint?):Double? {
    if(a==null || b==null || a.trip!=b.trip || b.seq!=a.seq+1 ||
        b.measured-a.measured !in 1..120_000 || b.stop!=null || b.distance-a.distance<10) return null
    val phi=Math.toRadians(a.lat)
    val next=Math.toRadians(b.lat)
    val delta=Math.toRadians(b.lon-a.lon)
    val x=Math.cos(phi)*Math.sin(next)-Math.sin(phi)*Math.cos(next)*Math.cos(delta)
    val y=Math.sin(delta)*Math.cos(next)
    if(!x.isFinite() || !y.isFinite() || Math.hypot(x,y)<10.0/6371000) return null
    return (Math.toDegrees(Math.atan2(y,x))+360)%360
}

internal fun freshFix(active:Boolean, trusted:Boolean, time:Long?, stopped:Boolean, now:Long):Boolean =
    active && trusted && time!=null && time>0 && now-time in 0..(if(stopped)420_000L else 120_000L)
