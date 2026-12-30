package tm.dafcargo.asia

import java.io.Reader
import java.text.Normalizer
import java.util.Locale
import kotlin.math.*

data class GeoPoint(val latitude:Double,val longitude:Double) {
    fun valid()=latitude.isFinite()&&longitude.isFinite()&&latitude in -90.0..90.0&&longitude in -180.0..180.0
    fun kmTo(other:GeoPoint):Double? {
        if(!valid()||!other.valid()) return null
        val dLat=Math.toRadians(other.latitude-latitude)
        val dLon=Math.toRadians(other.longitude-longitude)
        val a=sin(dLat/2).pow(2)+cos(Math.toRadians(latitude))*cos(Math.toRadians(other.latitude))*sin(dLon/2).pow(2)
        return 6371.0088*2*asin(sqrt(a.coerceIn(0.0,1.0)))
    }
}
data class NearPickup(val point:GeoPoint,val measuredAt:Long,val expiresAt:Long) {
    fun valid(now:Long)=point.valid()&&measuredAt<=now&&now<expiresAt
}
private val combiningMarks=Regex("\\p{M}")
private val whitespace=Regex("\\s+")
private fun placeKey(name:String)=Normalizer.normalize(name.trim(),Normalizer.Form.NFKD).replace(combiningMarks,"").replace("\u200c","").replace('ي','ی').replace('ك','ک').lowercase(Locale.ROOT).replace(whitespace," ")
/** Exact city alias + country; ambiguous aliases are deliberately not resolved. */
class CityIndex private constructor(private val entries:Map<String,GeoPoint?>) {
    fun find(city:String):GeoPoint?=entries[placeKey(city)]
    companion object {
        fun read(reader:Reader):CityIndex {
            val names=mutableMapOf<String,Pair<String,GeoPoint>?>()
            reader.buffered().useLines{lines->lines.forEach{line->
                val parts=line.split('\t',limit=4)
                if(parts.size!=4)return@forEach
                val lat=parts[1].toDoubleOrNull()?:return@forEach
                val lon=parts[2].toDoubleOrNull()?:return@forEach
                val point=GeoPoint(lat,lon)
                if(!point.valid())return@forEach
                for(alias in parts[3].split('|')){
                    val key=placeKey(alias)
                    if(key.isBlank())continue
                    if(!names.containsKey(key)) names[key]=parts[0] to point
                    else if(names[key]?.first!=parts[0]) names[key]=null
                }
            }}
            return CityIndex(names.mapValues{it.value?.second})
        }
    }
}
data class LocalOfferFilter(val minPrice:String="",val currency:String="USD",val requireContact:Boolean=false) {
    fun valid()=currency in currencies&&(minPrice.isBlank()||positiveDecimal(minPrice)!=null)
    fun accepts(f:Freight):Boolean{
        if(!valid())return false
        if(requireContact&&f.contact.isNullOrBlank())return false
        if(minPrice.isNotBlank()&&(f.currency!=currency||positiveDecimal(f.price)?.let{it>=positiveDecimal(minPrice)!!}!=true))return false
        return true
    }
}
