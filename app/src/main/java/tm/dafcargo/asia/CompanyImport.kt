package tm.dafcargo.asia

import com.google.gson.JsonParser
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/**
 * User-selected company-provided JSON file, not a crawler/export of freight exchanges.
 * Strict, bounded, all-or-nothing validation. No contacts or routes inferred.
 */
object CompanyImport {
    const val MAX_BYTES = 1_048_576
    const val MAX_ROWS = 250
    private val fields=setOf("fromCountry","fromCity","toCountry","toCity","cargo","tons","trailer",
        "pickupDate","expiresDate","price","currency","distanceKm","contact","originalUrl","sourceLabel")
    fun read(stream:InputStream):String {
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=stream.read(buffer)
            if(n<0)break
            require(out.size()+n<=MAX_BYTES){"File too large"}
            out.write(buffer,0,n)
        }
        return Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString()
    }
    fun parse(text:String,authorized:Boolean,today:LocalDate,now:Long):List<Freight> {
        require(authorized){"Permission required"}
        require(text.toByteArray(Charsets.UTF_8).size<=MAX_BYTES){"File too large"}
        val root=JsonParser.parseString(text).asJsonObject
        require(root.keySet()==setOf("schema","loads") && root.get("schema").isJsonPrimitive &&
            root.get("schema").asJsonPrimitive.isNumber && root.get("schema").asString=="1"){"Unsupported schema"}
        val rows=root.getAsJsonArray("loads")
        require(rows.size()<=MAX_ROWS){"Too many rows"}
        return rows.mapIndexed { i,element ->
            val obj=element.asJsonObject
            require(obj.keySet().all{it in fields}){"Unknown field at row ${i+1}"}
            fun field(key:String,default:String=""):String {
                val v=obj.get(key)?:return default
                require(v.isJsonNull || (v.isJsonPrimitive && v.asJsonPrimitive.isString)){"Invalid field at row ${i+1}"}
                return if(v.isJsonNull)default else v.asString
            }
            val trailer=Trailer.entries.firstOrNull{it.name==field("trailer","ANY")}
                ?:throw IllegalArgumentException("Invalid trailer row ${i+1}")
            val input=FreightInput(field("fromCountry"),field("fromCity"),field("toCountry"),field("toCity"),field("cargo"),
                field("tons"),trailer,field("pickupDate"),field("expiresDate"),field("price"),field("currency"),
                field("distanceKm"),field("contact"),field("originalUrl"),field("sourceLabel"),true)
            require(input.errors(today).isEmpty()){"Invalid row ${i+1}"}
            input.toFreight(today,now)
        }.distinctBy { it.id }
    }
}
