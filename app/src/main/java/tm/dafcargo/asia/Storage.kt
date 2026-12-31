package tm.dafcargo.asia

import androidx.core.content.edit
import android.content.Context
import androidx.room.*


@Entity(tableName="freight")
data class FreightRecord(
    @PrimaryKey val id:String, val fromCountry:String,val fromCity:String,val toCountry:String,val toCity:String,
    val cargo:String,val tons:String?,val trailer:String,val pickupDate:String?,val expiresDate:String?,
    val price:String?,val currency:String?,val distanceKm:String?,val contact:String?,val originalUrl:String?,
    val sourceLabel:String,val addedAt:Long,val favorite:Boolean=false
)
@Entity(tableName="watch_route")
data class WatchRoute(@PrimaryKey val id:Int=1,val fromCountry:String="",val toCountry:String="",val fromCity:String="",
                      val toCity:String="",val pickupFrom:String="",val pickupTo:String="",val trailer:String="ANY",
                      val maxTons:String="",val query:String="",val enabled:Boolean=false,val createdAt:Long=0)
@Entity(tableName="alerted",primaryKeys=["watchAt","freightId"])
data class Alerted(val watchAt:Long,val freightId:String)
// Retain the original Room schema for upgrades. The retired data is never queried by the app.
@Database(entities=[FreightRecord::class,WatchRoute::class,Alerted::class],version=1,exportSchema=true)
abstract class CargoDb:RoomDatabase()

data class DriverProfile(val truck:String="",val registration:String="",val trailer:Trailer=Trailer.ANY,val maxTons:String="",
                         val consumption:String="",val currency:String="USD",val fuelPrice:String="",val toll:String="")
class DriverStore(context:Context) {
    private val prefs=context.getSharedPreferences("cargo_driver",Context.MODE_PRIVATE)
    fun load()=DriverProfile(prefs.getString("truck","").orEmpty(),prefs.getString("reg","").orEmpty(),
        Trailer.entries.firstOrNull{it.name==prefs.getString("trailer","ANY")}?:Trailer.ANY,prefs.getString("tons","").orEmpty(),
        prefs.getString("consumption","").orEmpty(),prefs.getString("currency","USD").orEmpty(),prefs.getString("fuel","").orEmpty(),prefs.getString("toll","").orEmpty())
    fun save(p:DriverProfile) {
        prefs.edit { putString("truck",p.truck.take(80)).putString("reg",p.registration.take(40)).putString("trailer",p.trailer.name)
            .putString("tons",p.maxTons).putString("consumption",p.consumption).putString("currency",p.currency)
            .putString("fuel",p.fuelPrice).putString("toll",p.toll) }
    }
}
