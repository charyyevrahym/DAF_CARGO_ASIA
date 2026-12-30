package tm.dafcargo.asia

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.net.URI
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Official public read-only MCP. No contact extraction, persistent cache, GPS transmission,
 * provider writes or background polling. Only narrowly scoped user-initiated searches. */
internal val bijackCountries=mapOf("TM" to "ترکمنستان","TJ" to "تاجیکستان","UZ" to "ازبکستان",
    "KZ" to "قزاقستان","KG" to "قرقیزستان","AF" to "افغانستان","PK" to "پاکستان",
    "AZ" to "جمهوری آذربایجان","TR" to "ترکیه")
internal data class BijackQuery(val origin:String?=null,val destination:String?=null){
    fun args()=JsonObject().apply{
        origin?.let{addProperty("origin",it)}
        destination?.let{addProperty("destination",it)}
        addProperty("limit",20)
    }
}
internal fun bijackQuery(f:SearchFilter):BijackQuery?=when{
    f.fromCountry=="IR"&&f.toCountry in bijackCountries->BijackQuery(destination=bijackCountries.getValue(f.toCountry))
    f.toCountry=="IR"&&f.fromCountry in bijackCountries->BijackQuery(origin=bijackCountries.getValue(f.fromCountry))
    else->null
}
internal fun bijackUnsupportedFilters(f:SearchFilter,o:LocalOfferFilter,near:Boolean)=
    f.maxTons.isNotBlank()||f.pickupFrom.isNotBlank()||f.pickupTo.isNotBlank()||o.minPrice.isNotBlank()||o.requireContact||near
internal data class BijackCargo(val id:String,val origin:String,val destination:String,val goods:String,val loader:String,val announced:Instant,val url:String)
internal fun bijackTrailer(s:String)=when(s){
    "کفی"->Trailer.FLATBED
    "بغلدار چادری","چادری"->Trailer.TENT
    "یخچالدار","یخچالی"->Trailer.REEFER
    "تانکر","مخزن‌دار","مخزندار"->Trailer.TANK
    else->Trailer.OTHER
}
internal fun bijackDisplayCity(s:String,ru:Boolean):String=when(s){
    "اشنویه"->if(ru)"Ошнавие" else "Oşnawiýe"
    "ارومیه"->if(ru)"Урмия" else "Urmiýe"
    "اصفهان"->if(ru)"Исфахан" else "Yspyhan"
    "گنبدکاووس"->if(ru)"Гонбад-э-Кавус" else "Gonbad-e Kavus"
    "نکا"->"Neka"
    "طبس"->if(ru)"Тебес" else "Tebes"
    "تبریز"->if(ru)"Тебриз" else "Töwriz"
    "دوشنبه"->if(ru)"Душанбе" else "Duşenbe"
    "عشق‌آباد","عشق آباد","عشقاباد"->if(ru)"Ашхабад" else "Aşgabat"
    "مرو"->if(ru)"Мары" else "Mary"
    else->s
}
internal fun bijackDisplayGoods(s:String,ru:Boolean)=when(s){
    "بارهای عمومی"->if(ru)"Генеральный груз" else "Umumy ýük"
    "پروفیل"->if(ru)"Профиль" else "Profil"
    "کیوی"->"Kiwi"
    "بادمجان"->if(ru)"Баклажаны" else "Badamjan"
    else->s
}
internal fun bijackMatches(c:BijackCargo,f:SearchFilter,indices:Map<String,CityIndex>):Boolean {
    fun country(city:String)=indices.filterValues{it.find(city)!=null}.keys.singleOrNull()
    if(!f.valid()||country(c.origin)!=f.fromCountry||country(c.destination)!=f.toCountry)return false
    fun cityMatches(country:String,requested:String,actual:String):Boolean{
        if(requested.isBlank())return true
        val i=indices[country]?:return false
        val a=i.find(actual)?:return false
        return a==i.find(requested)||normalize(requested)==normalize(bijackDisplayCity(actual,false))||normalize(requested)==normalize(bijackDisplayCity(actual,true))
    }
    if(!cityMatches(f.fromCountry,f.fromCity,c.origin)||!cityMatches(f.toCountry,f.toCity,c.destination))return false
    if(f.trailer!=Trailer.ANY&&bijackTrailer(c.loader)!=f.trailer)return false
    if(f.query.isNotBlank()&&!c.goods.contains(f.query.trim(),ignoreCase=true)&&
        !bijackDisplayGoods(c.goods,false).contains(f.query.trim(),ignoreCase=true)&&
        !bijackDisplayGoods(c.goods,true).contains(f.query.trim(),ignoreCase=true))return false
    return true
}
internal class BijackFailure(val code:String,val waitSeconds:Long?=null):Exception(code)
private fun JsonObject.text(key:String):String?=get(key)?.takeIf{it.isJsonPrimitive&&it.asJsonPrimitive.isString}?.asString
internal fun parseBijackSearch(root:JsonObject,now:Instant):List<BijackCargo>{
    val result=root.getAsJsonObject("result")?:throw BijackFailure("PROTOCOL")
    if(result.get("isError")?.asBoolean==true)throw BijackFailure("PROTOCOL")
    val content=result.getAsJsonObject("structuredContent")?:throw BijackFailure("SCHEMA")
    val items=content.getAsJsonArray("items")?:throw BijackFailure("SCHEMA")
    if(items.size()>20)throw BijackFailure("SCHEMA")
    val valid=items.mapNotNull{item->
        runCatching{
            val v=item.asJsonObject
            fun field(k:String)=v.text(k)?.trim()?.takeIf{it.isNotEmpty()&&it.length<=200&&!it.any(Char::isISOControl)}?:error(k)
            val id=field("public_id");require(id.matches(Regex("customer:[0-9]{1,18}")))
            val url=field("cargo_url");val u=URI(url)
            require(safeHttpsUrl(url)!=null&&u.host=="bijack.ir"&&u.path=="/loadboard/customer-cargo/"+id.substringAfter(":")+"/"&&u.query==null&&u.fragment==null)
            val time=OffsetDateTime.parse(field("announced_at")).toInstant()
            require(!time.isAfter(now.plusSeconds(60)))
            BijackCargo(id,field("origin"),field("destination"),field("goods"),field("loader"),time,url)
        }.getOrNull()
    }.distinctBy{it.id}
    if(items.size()>0&&valid.isEmpty())throw BijackFailure("SCHEMA")
    return valid
}
internal class BijackRateGate(private val now:()->Long={System.nanoTime()/1_000_000}){
    private var next:Long?=null
    @Synchronized fun acquire(){
        val t=now()
        val remaining=(next?:t)-t
        if(remaining>0)throw BijackFailure("RATE",(remaining+999)/1000)
        next=t+30_000
    }
    @Synchronized fun retryAfter(seconds:Long){val t=now();next=maxOf(next?:t,t+seconds.coerceIn(1,3600)*1000)}
}
internal class BijackClient internal constructor(
    private val endpoint:String,
    private val http:OkHttpClient,
    private val gate:BijackRateGate=sharedGate
){
    companion object{
        private val sharedGate=BijackRateGate()
        private val defaultHttp=OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS)
            .readTimeout(15,TimeUnit.SECONDS).callTimeout(20,TimeUnit.SECONDS)
            .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
        private const val MAX_BYTES=262144L
        fun public()=BijackClient("https://mcp.bijack.ir/mcp",defaultHttp,sharedGate)
    }
    private val json="application/json; charset=utf-8".toMediaType()
    private fun rpc(method:String,id:Int?,params:JsonObject?)=JsonObject().apply{
        addProperty("jsonrpc","2.0");if(id!=null)addProperty("id",id);addProperty("method",method);if(params!=null)add("params",params)
    }
    private suspend fun request(payload:JsonObject,protocol:String?=null,session:String?=null):Pair<JsonObject?,String?> {
        coroutineContext.ensureActive()
        val b=Request.Builder().url(endpoint).header("Accept","application/json, text/event-stream")
        protocol?.let{b.header("MCP-Protocol-Version",it)}
        session?.let{b.header("Mcp-Session-Id",it)}
        val req=b.post(payload.toString().toRequestBody(json)).build()
        try{
            http.newCall(req).execute().use{r->
                coroutineContext.ensureActive()
                if(r.code==429){
                    val h=r.header("Retry-After")
                    val seconds=h?.toLongOrNull()?:runCatching{ZonedDateTime.parse(h,DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond()-Instant.now().epochSecond}.getOrDefault(60)
                    gate.retryAfter(seconds);throw BijackFailure("RATE",seconds.coerceIn(1,3600))
                }
                if(!r.isSuccessful)throw BijackFailure("HTTP_"+r.code)
                if(payload.get("id")==null){if(r.code!=202&&r.code!=200)throw BijackFailure("PROTOCOL");return null to null}
                val body=r.body?:throw BijackFailure("PROTOCOL")
                if(body.contentLength()>MAX_BYTES)throw BijackFailure("SIZE")
                val src=body.source();if(src.request(MAX_BYTES+1))throw BijackFailure("SIZE")
                val str=src.readUtf8()
                val obj=if(r.header("Content-Type")?.contains("text/event-stream")==true){
                    val data=str.lineSequence().filter{it.startsWith("data:")}.map{it.substringAfter("data:").trim()}.firstOrNull{it.startsWith("{")}?:throw BijackFailure("PROTOCOL")
                    JsonParser.parseString(data).asJsonObject
                }else JsonParser.parseString(str).asJsonObject
                if(obj.get("id")?.asInt!=payload.get("id").asInt||obj.has("error"))throw BijackFailure("PROTOCOL")
                return obj to r.header("Mcp-Session-Id")
            }
        }catch(e:BijackFailure){throw e}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){throw BijackFailure("NETWORK")}
    }
    suspend fun search(query:BijackQuery):List<BijackCargo> = withContext(Dispatchers.IO){
        require((query.origin!=null) xor (query.destination!=null))
        require((query.origin?:query.destination) in bijackCountries.values)
        gate.acquire()
        val start=JsonObject().apply{
            addProperty("protocolVersion","2025-06-18");add("capabilities",JsonObject())
            add("clientInfo",JsonObject().apply{addProperty("name","DAF-CARGO-ASIA");addProperty("version","0.6.1")})
        }
        val (init,session)=request(rpc("initialize",1,start))
        val p=init?.getAsJsonObject("result")?.text("protocolVersion")?:throw BijackFailure("PROTOCOL")
        if(p!="2025-06-18")throw BijackFailure("PROTOCOL")
        request(rpc("notifications/initialized",null,null),p,session)
        val args=JsonObject().apply{addProperty("name","search_cargos");add("arguments",query.args())}
        val (root,_)=request(rpc("tools/call",2,args),p,session)
        parseBijackSearch(root?:throw BijackFailure("PROTOCOL"),Instant.now())
    }
}
