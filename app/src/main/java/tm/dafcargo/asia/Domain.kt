package tm.dafcargo.asia

import java.net.URI
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class Country(val code: String, val tk: String, val ru: String)
object Countries {
    val items = listOf(
        Country("TM","Türkmenistan","Туркменистан"), Country("IR","Eýran","Иран"),
        Country("TJ","Täjigistan","Таджикистан"), Country("UZ","Özbegistan","Узбекистан"),
        Country("KZ","Gazagystan","Казахстан"), Country("KG","Gyrgyzystan","Кыргызстан"),
        Country("AF","Owganystan","Афганистан"), Country("PK","Pakistan","Пакистан"),
        Country("CN","Hytaý","Китай"), Country("AZ","Azerbaýjan","Азербайджан"),
        Country("TR","Türkiýe","Турция"), Country("IN","Hindistan","Индия"),
        Country("GE","Gruziýa","Грузия"), Country("AM","Ermenistan","Армения"),
        Country("IQ","Yrak","Ирак"), Country("AE","BAE","ОАЭ"),
        Country("SA","Saud Arabystany","Саудовская Аравия"), Country("OM","Oman","Оман"),
        Country("MN","Mongoliýa","Монголия"), Country("BD","Bangladeş","Бангладеш"),
        Country("NP","Nepal","Непал"), Country("LK","Şri-Lanka","Шри-Ланка"),
        Country("JP","Ýaponiýa","Япония"), Country("KR","Günorta Koreýa","Южная Корея"),
        Country("RU","Russiýa","Россия"), Country("BY","Belarus","Беларусь"),
        Country("OTHER","Başga ýurt","Другая страна")
    )
    fun valid(value: String) = items.any { it.code == value }
    fun name(code: String, russian: Boolean): String = items.firstOrNull { it.code == code }?.let { if(russian) it.ru else it.tk } ?: code
}

enum class Trailer(val tk: String,val ru: String) {
    ANY("Ählisi","Любой"), TENT("Tent","Тент"), REEFER("Sowadyjy","Рефрижератор"),
    FLATBED("Platforma","Платформа"), CONTAINER("Konteýner","Контейнеровоз"),
    TANK("Sisterna","Цистерна"), LOWBED("Pes platforma","Трал"), OTHER("Başga","Другой")
}
enum class SourceId(val title: String, val website: String) {
    COM_STIL("COM-STIL","https://com-stil.com/en/cargo"),
    FURGON("FURGON","https://furgon.pro/poisk-gruza"),
    LARDI("Lardi-Trans","https://lardi-trans.com/ru/gruz/"),
    ATI("ATI.SU","https://loads.ati.su/"),
    DELLA("DELLA","https://della.eu/en/search"),
    YUKON("YukOn Logistics","https://yukon.uz/ru/search/load"),
    TARGO("TARGO","https://targo.uz/ru/yuk-topish"),
    FLAGMA("FLAGMA","https://flagma.uz/ru/gruzy.html"),
    ARIBERI("Ariberi","https://ariberi.com/gruzy"),
    BIJACK("Bijack · Eýran","https://bijack.ir/loadboard/international/");
    fun urlFor(from: String,to: String): String {
        if(this == FLAGMA) return when(from.ifBlank{to}){
            "KZ"->"https://flagma.kz/gruzy.html"
            "TJ"->"https://flagma-tj.com/ru/gruzy.html"
            else->website
        }
        if(this != YUKON) return website
        return when(from to to) {
            "IR" to "TJ" -> "https://yukon.uz/ru/search/load/iran-tajikistan"
            "TM" to "UZ" -> "https://yukon.uz/ru/search/load/turkmenistan-uzbekistan"
            "UZ" to "TM" -> "https://yukon.uz/ru/search/load/uzbekistan-turkmenistan"
            else -> website
        }
    }
    fun routeAllowed(from: String,to: String): Boolean =
        this != DELLA || (from !in restrictedDella && to !in restrictedDella)
    companion object {
        // Conservative app exclusion for explicitly restricted jurisdictions, not a way to bypass access rules.
        private val restrictedDella = setOf("IR","AF","BY","RU")
    }
}

data class SearchFilter(val fromCountry:String = "",val toCountry:String = "",val fromCity:String = "",
                        val toCity:String = "",val pickupFrom:String = "",val pickupTo:String = "",
                        val trailer:Trailer = Trailer.ANY,val maxTons:String = "",val query:String = "") {
    fun reversed() = copy(fromCountry=toCountry,toCountry=fromCountry,fromCity=toCity,toCity=fromCity)
    fun valid(): Boolean = (fromCountry.isEmpty() || Countries.valid(fromCountry)) &&
        (toCountry.isEmpty() || Countries.valid(toCountry)) &&
        (pickupFrom.isEmpty() || parseDate(pickupFrom)!=null) &&
        (pickupTo.isEmpty() || parseDate(pickupTo)!=null) &&
        (pickupFrom.isEmpty() || pickupTo.isEmpty() || parseDate(pickupFrom)!!<=parseDate(pickupTo)!!) &&
        (maxTons.isEmpty() || positiveDecimal(maxTons)!=null)
}

data class Freight(
    val id:String, val fromCountry:String,val fromCity:String,val toCountry:String,val toCity:String,
    val cargo:String,val tons:String?,val trailer:Trailer,val pickupDate:String?,val expiresDate:String?,
    val price:String?,val currency:String?,val distanceKm:String?,val contact:String?,val originalUrl:String?,
    val sourceLabel:String, val addedAt:Long
) {
    fun expired(today:LocalDate):Boolean =
        listOfNotNull(parseDate(expiresDate),parseDate(pickupDate)).any { it.isBefore(today) }
    fun eligible(filter:SearchFilter,today:LocalDate):Boolean {
        if (!filter.valid() || expired(today)) return false
        if(filter.fromCountry.isNotEmpty() && fromCountry != filter.fromCountry) return false
        if(filter.toCountry.isNotEmpty() && toCountry != filter.toCountry) return false
        if(filter.fromCity.isNotBlank() && !fromCity.contains(filter.fromCity.trim(),ignoreCase=true)) return false
        if(filter.toCity.isNotBlank() && !toCity.contains(filter.toCity.trim(),ignoreCase=true)) return false
        if(filter.trailer!=Trailer.ANY && trailer!=filter.trailer) return false
        if(filter.pickupFrom.isNotEmpty() && (parseDate(pickupDate)==null || parseDate(pickupDate)!!<parseDate(filter.pickupFrom)!!)) return false
        if(filter.pickupTo.isNotEmpty() && (parseDate(pickupDate)==null || parseDate(pickupDate)!!>parseDate(filter.pickupTo)!!)) return false
        if(filter.maxTons.isNotEmpty() && (positiveDecimal(tons)==null || positiveDecimal(tons)!!>positiveDecimal(filter.maxTons)!!)) return false
        if(filter.query.isNotBlank() && !cargo.contains(filter.query.trim(),ignoreCase=true)) return false
        return true
    }
    fun grossPerKm(): BigDecimal? = positiveDecimal(price)?.let { p -> positiveDecimal(distanceKm)?.let { km -> p.divide(km,2,RoundingMode.HALF_UP) } }
}

data class FreightInput(
    val fromCountry:String="",val fromCity:String="",val toCountry:String="",val toCity:String="",
    val cargo:String="",val tons:String="",val trailer:Trailer=Trailer.ANY,val pickupDate:String="",
    val expiresDate:String="",val price:String="",val currency:String="USD",val distanceKm:String="",
    val contact:String="",val originalUrl:String="",val sourceLabel:String="",val authorized:Boolean=false
) {
    fun errors(today:LocalDate): List<String> = buildList {
        if (!authorized) add("permission")
        if (!Countries.valid(fromCountry) || !Countries.valid(toCountry)) add("country")
        if (fromCity.trim().isEmpty() || toCity.trim().isEmpty() || cargo.trim().isEmpty()) add("required")
        if (listOf(fromCity,toCity,cargo,sourceLabel,contact).any { it.length > 200 } || originalUrl.length>1000) add("length")
        if (sourceLabel.isBlank()) add("source")
        if (tons.isNotBlank() && positiveDecimal(tons)==null) add("number")
        if (price.isNotBlank() && positiveDecimal(price)==null) add("number")
        if (distanceKm.isNotBlank() && positiveDecimal(distanceKm)==null) add("number")
        if (price.isNotBlank() && currency !in currencies) add("currency")
        if (pickupDate.isNotBlank() && parseDate(pickupDate)==null) add("date")
        if (expiresDate.isNotBlank() && parseDate(expiresDate)==null) add("date")
        if (listOfNotNull(parseDate(pickupDate),parseDate(expiresDate)).any { it.isBefore(today) }) add("expired")
        if (originalUrl.isNotBlank() && safeHttpsUrl(originalUrl)==null) add("url")
    }.distinct()
    fun toFreight(today:LocalDate,nowMillis:Long):Freight {
        require(errors(today).isEmpty())
        fun text(s:String)=s.trim().ifEmpty { null }
        val url=safeHttpsUrl(originalUrl)
        // Do not collapse distinct loads merely because a provider uses a generic route/board URL.
        val canonical=listOf(fromCountry,normalize(fromCity),toCountry,normalize(toCity),normalize(cargo),
            positiveDecimal(tons)?.stripTrailingZeros()?.toPlainString().orEmpty(),trailer.name,pickupDate.trim(),
            expiresDate.trim(),positiveDecimal(price)?.stripTrailingZeros()?.toPlainString().orEmpty(),
            currency.takeIf { price.isNotBlank() }.orEmpty(),normalize(sourceLabel),url.orEmpty()).joinToString("\u001f")
        val id = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return Freight(id,fromCountry,fromCity.trim(),toCountry,toCity.trim(),cargo.trim(),positiveDecimal(tons)?.toPlainString(),
            trailer,text(pickupDate),text(expiresDate),positiveDecimal(price)?.toPlainString(),
            currency.takeIf { price.isNotBlank() },positiveDecimal(distanceKm)?.toPlainString(),text(contact),url,sourceLabel.trim(),nowMillis)
    }
}
val currencies=listOf("USD","EUR","TMT","IRR","TJS","UZS","KZT","KGS","AFN","PKR","CNY","AZN","TRY","RUB","BYN","AED")
fun normalize(s:String)=s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")
fun parseDate(s:String?):LocalDate?=try { s?.trim()?.takeIf{it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))}?.let { LocalDate.parse(it) } }catch(_:Exception){null}
fun positiveDecimal(s:String?):BigDecimal?=try { s?.trim()?.replace(',','.')?.takeIf { it.length<=24 && it.matches(Regex("[0-9]+(\\.[0-9]+)?")) }?.toBigDecimal()?.takeIf { it.signum()>0 && it<=BigDecimal("1000000000000") } }catch(_:Exception){null}
fun nonnegativeDecimal(s:String?):BigDecimal?=try { s?.trim()?.replace(',','.')?.takeIf { it.length<=24 && it.matches(Regex("[0-9]+(\\.[0-9]+)?")) }?.toBigDecimal()?.takeIf { it.signum()>=0 && it<=BigDecimal("1000000000000") } }catch(_:Exception){null}
fun safeHttpsUrl(raw:String):String?=try {
    val s=raw.trim(); if(s.isEmpty()||s.any { it.isWhitespace()||it.isISOControl() }) null
    else URI(s).let { if(it.scheme.equals("https",true)&&!it.host.isNullOrBlank()&&it.userInfo==null&&it.port in listOf(-1,443)) s else null }
}catch(_:Exception){null}
fun today()=LocalDate.now(ZoneId.systemDefault())

data class CostResult(val fuel:BigDecimal,val road:BigDecimal,val total:BigDecimal,val gross:BigDecimal?,val net:BigDecimal?,val netPerKm:BigDecimal?)
fun calculateCost(distance:String,consumption:String,fuelPrice:String,road:String,gross:String):CostResult? {
    val km=positiveDecimal(distance)?:return null
    val liters=positiveDecimal(consumption)?:return null
    val unit=nonnegativeDecimal(fuelPrice)?:return null
    val toll=nonnegativeDecimal(road)?:return null
    val revenue=if(gross.isBlank()) null else nonnegativeDecimal(gross)?:return null
    val fuel=km.multiply(liters).multiply(unit).divide(BigDecimal(100),2,RoundingMode.HALF_UP)
    val total=fuel+toll
    val net=revenue?.minus(total)
    return CostResult(fuel,toll,total,revenue,net,net?.divide(km,2,RoundingMode.HALF_UP))
}
