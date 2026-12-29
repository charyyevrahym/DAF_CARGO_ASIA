package tm.dafcargo.asia.cost

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import tm.dafcargo.asia.gps.cloud.CostShare
import tm.dafcargo.asia.gps.cloud.CostValidation
import tm.dafcargo.asia.positiveDecimal
import tm.dafcargo.asia.nonnegativeDecimal
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CostDraft(val freightId:String="",val distance:String="",val consumption:String="",val fuelPrice:String="",
                     val road:String="",val gross:String="",val currency:String="USD",val confirmed:Boolean=true)
data class CostCounts(val pending:Int=0,val sent:Int=0,val rejected:Int=0)
internal data class PendingCost(val ownerUid:String,val share:CostShare)
internal enum class CostEnqueue { QUEUED, DUPLICATE, FULL, INVALID }

/** Device-local draft plus explicit shares. Freight/GPS DBs remain unchanged. */
class CostStore internal constructor(context:Context,dbName:String="cargo-cost.db"):SQLiteOpenHelper(context.applicationContext,dbName,null,1) {
    companion object{
        @Volatile private var instance:CostStore?=null
        fun get(context:Context):CostStore=instance?:synchronized(this){
            instance?:CostStore(context.applicationContext).also{it.setWriteAheadLoggingEnabled(true);instance=it}
        }
        private const val MAX_PENDING=100
        private const val RETENTION=30L*86_400_000L
    }
    private val _counts=MutableStateFlow(CostCounts())
    val counts:StateFlow<CostCounts> get()=_counts
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE draft(id INTEGER PRIMARY KEY CHECK(id=1),freight_id TEXT NOT NULL,distance TEXT NOT NULL,consumption TEXT NOT NULL,fuel TEXT NOT NULL,road TEXT NOT NULL,gross TEXT NOT NULL,currency TEXT NOT NULL,confirmed INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE cost_share(id TEXT PRIMARY KEY,owner TEXT NOT NULL,generation TEXT NOT NULL,trip TEXT,saved INTEGER NOT NULL,distance TEXT NOT NULL,consumption TEXT NOT NULL,fuel TEXT NOT NULL,road TEXT NOT NULL,gross TEXT,currency TEXT NOT NULL,status TEXT NOT NULL)")
        db.execSQL("CREATE INDEX cost_pending ON cost_share(status,saved)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){error("Cost DB migration required")}
    private fun Cursor.s(name:String)=getString(getColumnIndexOrThrow(name))
    private fun Cursor.n(name:String):String?=getColumnIndexOrThrow(name).let{if(isNull(it)) null else getString(it)}
    private fun Cursor.l(name:String)=getLong(getColumnIndexOrThrow(name))
    @Synchronized fun load():CostDraft?=readableDatabase.query("draft",null,"id=1",null,null,null,null).use{
        if(!it.moveToFirst())null else CostDraft(it.s("freight_id"),it.s("distance"),it.s("consumption"),it.s("fuel"),it.s("road"),it.s("gross"),it.s("currency"),it.l("confirmed")!=0L)
    }
    @Synchronized fun save(d:CostDraft){
        val v=ContentValues().apply{
            put("id",1);put("freight_id",d.freightId.take(128));put("distance",d.distance.take(48));put("consumption",d.consumption.take(48))
            put("fuel",d.fuelPrice.take(48));put("road",d.road.take(48));put("gross",d.gross.take(48));put("currency",d.currency.take(8));put("confirmed",if(d.confirmed)1 else 0)
        }
        check(writableDatabase.insertWithOnConflict("draft",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
    }
    private fun refresh(db:SQLiteDatabase=readableDatabase){
        fun count(status:String)=db.rawQuery("SELECT COUNT(*) FROM cost_share WHERE status=?",arrayOf(status)).use{it.moveToFirst();it.getInt(0)}
        _counts.value=CostCounts(count("PENDING"),count("SENT"),count("REJECTED"))
    }
    @Synchronized fun refreshCounts(){refresh()}
    @Synchronized internal fun enqueue(owner:String,generation:String,trip:String?,draft:CostDraft,now:Long):CostEnqueue{
        if(!draft.confirmed)return CostEnqueue.INVALID
        fun pos(v:String)=positiveDecimal(v)?.stripTrailingZeros()?.toPlainString()
        fun nonneg(v:String)=nonnegativeDecimal(v)?.stripTrailingZeros()?.toPlainString()
        val distance=pos(draft.distance)?:return CostEnqueue.INVALID
        val cons=pos(draft.consumption)?:return CostEnqueue.INVALID
        val fuel=nonneg(draft.fuelPrice)?:return CostEnqueue.INVALID
        val road=nonneg(draft.road)?:return CostEnqueue.INVALID
        val gross=if(draft.gross.isBlank())null else nonneg(draft.gross)?:return CostEnqueue.INVALID
        val parts=listOf(owner,generation,trip.orEmpty(),distance,cons,fuel,road,gross.orEmpty(),draft.currency)
        val id=MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\u001f").toByteArray()).joinToString(""){"%02x".format(it)}
        val share=CostShare(id,generation,trip,now,distance,cons,fuel,road,gross,draft.currency)
        if(!CostValidation.valid(share))return CostEnqueue.INVALID
        val db=writableDatabase
        db.beginTransaction()
        return try{
            db.delete("cost_share","status!='PENDING' AND saved<?",arrayOf((now-RETENTION).toString()))
            val duplicate=db.rawQuery("SELECT id FROM cost_share WHERE id=?",arrayOf(id)).use{it.moveToFirst()}
            val pending=db.rawQuery("SELECT COUNT(*) FROM cost_share WHERE status='PENDING'",null).use{it.moveToFirst();it.getInt(0)}
            val result=when{
                duplicate->CostEnqueue.DUPLICATE
                pending>=MAX_PENDING->CostEnqueue.FULL
                else->{
                    val v=ContentValues().apply{
                        put("id",id);put("owner",owner);put("generation",generation);put("trip",trip);put("saved",now)
                        put("distance",distance);put("consumption",cons);put("fuel",fuel);put("road",road);put("gross",gross);put("currency",draft.currency);put("status","PENDING")
                    }
                    check(db.insertOrThrow("cost_share",null,v)!=-1L);CostEnqueue.QUEUED
                }
            }
            db.setTransactionSuccessful();result
        }finally{db.endTransaction();refresh(db)}
    }
    @Synchronized internal fun next():PendingCost?=readableDatabase.query("cost_share",null,"status='PENDING'",null,null,null,"saved ASC,id ASC","1").use{
        if(!it.moveToFirst())null else PendingCost(it.s("owner"),CostShare(it.s("id"),it.s("generation"),it.n("trip"),it.l("saved"),
            it.s("distance"),it.s("consumption"),it.s("fuel"),it.s("road"),it.n("gross"),it.s("currency")))
    }
    @Synchronized internal fun mark(id:String,status:String){
        require(status in listOf("SENT","REJECTED"))
        writableDatabase.update("cost_share",ContentValues().apply{put("status",status)},"id=? AND status='PENDING'",arrayOf(id))
        refresh()
    }
    /** Explicit unpair: unsent values for old generation are never transmitted. Draft remains local. */
    @Synchronized fun cancelPair(owner:String,generation:String){
        writableDatabase.delete("cost_share","owner=? AND generation=?",arrayOf(owner,generation));refresh()
    }
}
