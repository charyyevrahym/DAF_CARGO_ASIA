package tm.dafcargo.asia.gps

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID
import kotlin.math.max

internal data class Session(val ownerUid:String,val generation:String,val sample:GpsSample,val tracking:Boolean)
internal data class Queued(val id:Long,val ownerUid:String,val generation:String,val sample:GpsSample)
internal data class QueueCounts(val pending:Int,val dropped:Int)

/** Separate private SQLite DB. No destructive changes to the existing company freight database. */
internal class GpsStore internal constructor(context:Context,dbName:String="cargo-gps.db"):SQLiteOpenHelper(context.applicationContext,dbName,null,1) {
    companion object {
        const val MAX_OUTBOX=4096
        const val RETENTION_MS=30L*24*60*60*1000
        @Volatile private var instance:GpsStore?=null
        fun get(context:Context)=instance?:synchronized(this) {
            instance?:GpsStore(context.applicationContext).also{it.setWriteAheadLoggingEnabled(true);instance=it}
        }
        private const val COLS="""
            owner_uid TEXT NOT NULL, generation TEXT NOT NULL, trip_id TEXT NOT NULL, seq INTEGER NOT NULL,
            measured_at INTEGER NOT NULL, changed_at INTEGER NOT NULL, lat REAL, lon REAL, speed REAL, accuracy REAL,
            distance REAL NOT NULL, stopped_since INTEGER, active INTEGER NOT NULL, reason TEXT
        """
    }
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE session(id INTEGER PRIMARY KEY CHECK(id=1), tracking INTEGER NOT NULL, $COLS)")
        db.execSQL("CREATE TABLE outbox(id INTEGER PRIMARY KEY AUTOINCREMENT, $COLS, UNIQUE(owner_uid,generation,trip_id,seq))")
        db.execSQL("CREATE INDEX queued_pair ON outbox(owner_uid,generation,trip_id,seq)")
        db.execSQL("CREATE TABLE metrics(id INTEGER PRIMARY KEY CHECK(id=1), dropped INTEGER NOT NULL)")
        db.execSQL("INSERT INTO metrics(id,dropped) VALUES(1,0)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        throw IllegalStateException("GPS DB migration required: $oldVersion → $newVersion")
    }
    private inline fun <T> tx(block:(SQLiteDatabase)->T):T {
        val db=writableDatabase
        db.beginTransaction()
        return try{block(db).also{db.setTransactionSuccessful()}}finally{db.endTransaction()}
    }
    private fun Cursor.s(name:String)=getString(getColumnIndexOrThrow(name))
    private fun Cursor.l(name:String)=getLong(getColumnIndexOrThrow(name))
    private fun Cursor.d(name:String)=getDouble(getColumnIndexOrThrow(name))
    private fun Cursor.nLong(name:String):Long?=getColumnIndexOrThrow(name).let{if(isNull(it))null else getLong(it)}
    private fun Cursor.nDouble(name:String):Double?=getColumnIndexOrThrow(name).let{if(isNull(it))null else getDouble(it)}
    private fun Cursor.nString(name:String):String?=getColumnIndexOrThrow(name).let{if(isNull(it))null else getString(it)}
    private fun Cursor.sample()=GpsSample(s("trip_id"),l("seq"),l("measured_at"),l("changed_at"),
        nDouble("lat"),nDouble("lon"),nDouble("speed"),nDouble("accuracy"),d("distance"),nLong("stopped_since"),
        l("active")!=0L,nString("reason"))
    private fun session(db:SQLiteDatabase):Session?=db.query("session",null,"id=1",null,null,null,null).use{
        if(it.moveToFirst())Session(it.s("owner_uid"),it.s("generation"),it.sample(),it.l("tracking")!=0L)else null
    }
    fun session():Session?=session(readableDatabase)
    private fun values(owner:String,generation:String,s:GpsSample)=ContentValues().apply{
        put("owner_uid",owner);put("generation",generation);put("trip_id",s.tripId);put("seq",s.seq)
        put("measured_at",s.measuredAtMillis);put("changed_at",s.stateChangedAtMillis)
        put("lat",s.lat);put("lon",s.lon);put("speed",s.speedKmh);put("accuracy",s.accuracyMeters)
        put("distance",s.distanceMeters);put("stopped_since",s.stoppedSinceMillis)
        put("active",if(s.active)1 else 0);put("reason",s.terminalReason)
    }
    private fun storeSession(db:SQLiteDatabase,owner:String,generation:String,s:GpsSample,tracking:Boolean){
        val v=values(owner,generation,s).apply{put("id",1);put("tracking",if(tracking)1 else 0)}
        check(db.insertWithOnConflict("session",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
    }
    private fun enqueue(db:SQLiteDatabase,owner:String,generation:String,s:GpsSample,now:Long){
        check(db.insertOrThrow("outbox",null,values(owner,generation,s))!=-1L)
        prune(db,now,s.tripId)
    }
    private fun count(db:SQLiteDatabase,sql:String,args:Array<String>?=null):Int=db.rawQuery(sql,args).use{it.moveToFirst();it.getInt(0)}
    private fun prune(db:SQLiteDatabase,now:Long,currentTrip:String?){
        // Delete long-expired samples only, never silently send them after the backend's retention window.
        val cutoff=(now-RETENTION_MS+60_000).toString()
        // If a first unacknowledged sample ages out, remove the entire queued trip;
        // a seq > 1 is not a valid new trip on the server. No synthetic first fix.
        val expiredFirst=db.rawQuery("SELECT owner_uid,generation,trip_id FROM outbox WHERE seq=1 AND (changed_at < ? OR measured_at < ?)",arrayOf(cutoff,cutoff)).use{c->
            buildList{while(c.moveToNext())add(arrayOf(c.getString(0),c.getString(1),c.getString(2)))}
        }
        var dropped=expiredFirst.sumOf{db.delete("outbox","owner_uid=? AND generation=? AND trip_id=?",it)}
        dropped+=db.delete("outbox","changed_at < ? OR measured_at < ?",arrayOf(cutoff,cutoff))
        var excess=count(db,"SELECT COUNT(*) FROM outbox")-MAX_OUTBOX
        while(excess>0){
            val deleted=db.delete("outbox","id IN (SELECT id FROM outbox WHERE seq>1 AND active=1 ORDER BY id LIMIT $excess)",null)
            dropped+=deleted;excess-=deleted
            if(excess<=0)break
            // Preserve first/terminal samples of the most recent trip. Evict an entire old trip if required.
            val old=db.rawQuery("SELECT owner_uid,generation,trip_id FROM outbox WHERE trip_id != ? ORDER BY id LIMIT 1",arrayOf(currentTrip?:"")).use{
                if(it.moveToFirst())arrayOf(it.getString(0),it.getString(1),it.getString(2))else null
            }
            if(old!=null){
                val n=db.delete("outbox","owner_uid=? AND generation=? AND trip_id=?",old)
                if(n<=0)break
                dropped+=n;excess-=n
            }else{
                // Extreme repeated pause/resume cycles in one trip: keep its first and newest rows.
                val n=db.delete("outbox","id IN (SELECT id FROM outbox WHERE seq>1 AND id!=(SELECT MAX(id) FROM outbox) ORDER BY id LIMIT $excess)",null)
                if(n<=0)break
                dropped+=n;excess-=n
            }
        }
        if(dropped>0)db.execSQL("UPDATE metrics SET dropped=MIN(2147483647,dropped+?) WHERE id=1",arrayOf(dropped))
    }
    fun start(owner:String,generation:String,now:Long):Session=tx{db->
        val old=session(db)
        check(old==null || (!old.tracking && old.sample.terminalReason!="PAUSED")){"Finish or revoke the previous trip first"}
        val sample=GpsSample(UUID.randomUUID().toString(),0,now,now,null,null,null,null,0.0,null,false,null)
        storeSession(db,owner,generation,sample,true)
        Session(owner,generation,sample,true)
    }
    fun resume(owner:String,generation:String):Session=tx{db->
        val old=session(db)?:error("No paused trip")
        check(!old.tracking && old.sample.terminalReason=="PAUSED" && old.ownerUid==owner && old.generation==generation)
        storeSession(db,owner,generation,old.sample,true)
        old.copy(tracking=true)
    }
    fun append(owner:String,generation:String,trip:String,a:Accumulated,now:Long):GpsSample?=tx{db->
        val old=session(db)?:return@tx null
        if(!old.tracking || old.ownerUid!=owner || old.generation!=generation || old.sample.tripId!=trip)return@tx null
        // The initial placeholder timestamp is not a GPS fix; only emitted samples constrain a new fix.
        if(old.sample.seq>0 && a.fix.measuredAtMillis<=old.sample.measuredAtMillis)return@tx null
        val s=GpsSample(trip,old.sample.seq+1,a.fix.measuredAtMillis,max(max(now,a.fix.measuredAtMillis),old.sample.stateChangedAtMillis),
            a.fix.lat,a.fix.lon,a.speedKmh,a.fix.accuracy,a.distanceMeters,a.stoppedSinceMillis,true,null)
        storeSession(db,owner,generation,s,true);enqueue(db,owner,generation,s,now)
        s
    }
    /**
     * Termination (including paused → finish) is serialized with fix inserts.
     * REVOKED removes every queued point for that exact pairing and creates a location-free status.
     */
    fun terminate(owner:String,generation:String,trip:String,reason:String,now:Long,latest:Accumulated?=null):GpsSample?=tx{db->
        val old=session(db)?:return@tx null
        if(old.ownerUid!=owner || old.generation!=generation || old.sample.tripId!=trip)return@tx null
        val revoke=reason=="REVOKED"
        if(revoke)db.delete("outbox","owner_uid=? AND generation=?",arrayOf(owner,generation))
        if(!old.tracking && old.sample.terminalReason!="PAUSED"){
            // Do not reopen an already finished/withdrawn sharing session.
            return@tx null
        }
        if(!old.tracking && reason=="PAUSED")return@tx null
        val a=latest?.takeIf{it.fix.measuredAtMillis>=old.sample.measuredAtMillis && !revoke}
        val lastMeasured=if(old.sample.seq>0)max(old.sample.measuredAtMillis,a?.fix?.measuredAtMillis?:0L)
            else (a?.fix?.measuredAtMillis?:now)
        val oldExpired=lastMeasured < now-RETENTION_MS+60_000
        val hide=revoke||oldExpired
        // A terminal without a retained fix reports the status event time, never an old position as fresh.
        val measured=if(oldExpired)now else lastMeasured
        val s=GpsSample(trip,old.sample.seq+1,measured,max(max(now,measured),old.sample.stateChangedAtMillis),
            if(hide)null else a?.fix?.lat?:old.sample.lat,if(hide)null else a?.fix?.lon?:old.sample.lon,
            if(hide)null else if(a!=null)a.speedKmh else old.sample.speedKmh,
            if(hide)null else a?.fix?.accuracy?:old.sample.accuracyMeters,
            if(revoke)0.0 else a?.distanceMeters?:old.sample.distanceMeters,
            if(hide)null else if(a!=null)a.stoppedSinceMillis else old.sample.stoppedSinceMillis,false,reason)
        storeSession(db,owner,generation,s,false)
        enqueue(db,owner,generation,s,now)
        s
    }
    /** Remote revocation or generation mismatch: no pending coordinates survive for that pair. */
    fun forget(owner:String,generation:String,now:Long)=tx{db->
        db.delete("outbox","owner_uid=? AND generation=?",arrayOf(owner,generation))
        val old=session(db)
        if(old!=null && old.ownerUid==owner && old.generation==generation){
            val s=old.sample.copy(lat=null,lon=null,speedKmh=null,accuracyMeters=null,distanceMeters=0.0,stoppedSinceMillis=null,
                active=false,terminalReason="REVOKED",stateChangedAtMillis=max(now,old.sample.measuredAtMillis))
            storeSession(db,owner,generation,s,false)
        }
    }
    fun next(now:Long):Queued? {
        return tx {db->
            prune(db,now,session(db)?.sample?.tripId)
            db.query("outbox",null,null,null,null,null,"id","1").use {
                if(it.moveToFirst())Queued(it.l("id"),it.s("owner_uid"),it.s("generation"),it.sample())else null
            }
        }
    }
    fun discardLocations(owner:String,generation:String)=writableDatabase.delete("outbox","owner_uid=? AND generation=? AND (reason IS NULL OR reason != 'REVOKED')",arrayOf(owner,generation))
    fun remove(id:Long)=writableDatabase.delete("outbox","id=?",arrayOf(id.toString()))
    fun counts():QueueCounts {
        val db=readableDatabase
        return QueueCounts(count(db,"SELECT COUNT(*) FROM outbox"),count(db,"SELECT dropped FROM metrics WHERE id=1"))
    }
}
