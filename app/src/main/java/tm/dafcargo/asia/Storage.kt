package tm.dafcargo.asia

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName="freight")
data class FreightRecord(
    @PrimaryKey val id:String, val fromCountry:String,val fromCity:String,val toCountry:String,val toCity:String,
    val cargo:String,val tons:String?,val trailer:String,val pickupDate:String?,val expiresDate:String?,
    val price:String?,val currency:String?,val distanceKm:String?,val contact:String?,val originalUrl:String?,
    val sourceLabel:String,val addedAt:Long,val favorite:Boolean=false
) {
    fun domain()=Freight(id,fromCountry,fromCity,toCountry,toCity,cargo,tons,
        Trailer.entries.firstOrNull { it.name==trailer }?:Trailer.OTHER,pickupDate,expiresDate,price,currency,distanceKm,
        contact,originalUrl,sourceLabel,addedAt)
    companion object { fun from(f:Freight)=FreightRecord(f.id,f.fromCountry,f.fromCity,f.toCountry,f.toCity,f.cargo,
        f.tons,f.trailer.name,f.pickupDate,f.expiresDate,f.price,f.currency,f.distanceKm,f.contact,f.originalUrl,f.sourceLabel,f.addedAt) }
}
@Entity(tableName="watch_route")
data class WatchRoute(@PrimaryKey val id:Int=1,val fromCountry:String="",val toCountry:String="",val fromCity:String="",
                      val toCity:String="",val pickupFrom:String="",val pickupTo:String="",val trailer:String="ANY",
                      val maxTons:String="",val query:String="",val enabled:Boolean=false,val createdAt:Long=0) {
    fun filter()=SearchFilter(fromCountry,toCountry,fromCity,toCity,pickupFrom,pickupTo,
        Trailer.entries.firstOrNull { it.name==trailer }?:Trailer.ANY,maxTons,query)
    companion object { fun from(f:SearchFilter,now:Long)=WatchRoute(1,f.fromCountry,f.toCountry,f.fromCity,f.toCity,
        f.pickupFrom,f.pickupTo,f.trailer.name,f.maxTons,f.query,true,now) }
}
@Entity(tableName="alerted",primaryKeys=["watchAt","freightId"])
data class Alerted(val watchAt:Long,val freightId:String)
@Dao
interface FreightDao {
    @Query("SELECT * FROM freight ORDER BY addedAt DESC") fun observe():Flow<List<FreightRecord>>
    @Query("SELECT * FROM freight WHERE addedAt > :after ORDER BY addedAt DESC") suspend fun since(after:Long):List<FreightRecord>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insert(record:FreightRecord):Long
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertBatch(records:List<FreightRecord>):List<Long>
    @Query("UPDATE freight SET favorite=:favorite WHERE id=:id") suspend fun favorite(id:String,favorite:Boolean)
    @Query("DELETE FROM freight WHERE id=:id") suspend fun delete(id:String)
    @Query("DELETE FROM freight WHERE (pickupDate IS NOT NULL AND pickupDate < :date) OR (expiresDate IS NOT NULL AND expiresDate < :date)") suspend fun purge(date:String):Int
    @Query("SELECT * FROM watch_route WHERE id=1") fun watchFlow():Flow<WatchRoute?>
    @Query("SELECT * FROM watch_route WHERE id=1") suspend fun watch():WatchRoute?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun setWatch(w:WatchRoute)
    @Query("SELECT freightId FROM alerted WHERE watchAt=:watchAt") suspend fun alerted(watchAt:Long):List<String>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun markAlerted(rows:List<Alerted>)
    @Query("DELETE FROM alerted WHERE watchAt!=:watchAt OR freightId NOT IN (SELECT id FROM freight)") suspend fun clearOldAlerts(watchAt:Long)
    @Transaction suspend fun changeWatch(w:WatchRoute){setWatch(w);clearOldAlerts(w.createdAt)}
}
@Database(entities=[FreightRecord::class,WatchRoute::class,Alerted::class],version=1,exportSchema=true)
abstract class CargoDb:RoomDatabase() {
    abstract fun freight():FreightDao
    companion object {
        @Volatile private var instance:CargoDb?=null
        fun get(context:Context):CargoDb=instance?:synchronized(this) {
            instance?:Room.databaseBuilder(context.applicationContext,CargoDb::class.java,"daf-cargo.db").build().also{instance=it}
        }
    }
}

data class DriverProfile(val truck:String="",val registration:String="",val trailer:Trailer=Trailer.ANY,val maxTons:String="",
                         val consumption:String="",val currency:String="USD",val fuelPrice:String="",val toll:String="")
class DriverStore(context:Context) {
    private val prefs=context.getSharedPreferences("cargo_driver",Context.MODE_PRIVATE)
    fun russian()=prefs.getBoolean("ru",false)
    fun language(ru:Boolean){prefs.edit().putBoolean("ru",ru).apply()}
    fun load()=DriverProfile(prefs.getString("truck","").orEmpty(),prefs.getString("reg","").orEmpty(),
        Trailer.entries.firstOrNull{it.name==prefs.getString("trailer","ANY")}?:Trailer.ANY,prefs.getString("tons","").orEmpty(),
        prefs.getString("consumption","").orEmpty(),prefs.getString("currency","USD").orEmpty(),prefs.getString("fuel","").orEmpty(),prefs.getString("toll","").orEmpty())
    fun save(p:DriverProfile) {
        prefs.edit().putString("truck",p.truck.take(80)).putString("reg",p.registration.take(40)).putString("trailer",p.trailer.name)
            .putString("tons",p.maxTons).putString("consumption",p.consumption).putString("currency",p.currency)
            .putString("fuel",p.fuelPrice).putString("toll",p.toll).apply()
    }
}
