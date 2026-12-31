package tm.dafcargo.asia.chat

import java.util.UUID
import tm.dafcargo.asia.chat.cloud.*

/** Device-private queue; stable identifier survives retry/restart. */
internal enum class MessageKind { TEXT, PHOTO, VOICE, FILE, LOCATION, FREIGHT }
internal enum class Receipt { QUEUED, SENT, DELIVERED, READ, FAILED }
internal data class LocalMessage(
    val id:String=UUID.randomUUID().toString(),
    val generation:String,
    val senderUid:String,
    val kind:MessageKind,
    val text:String="",
    val mime:String?=null,
    val filename:String?=null,
    val bytes:ByteArray?=null,
    val lat:Double?=null,
    val lon:Double?=null,
    val durationMs:Long?=null,
    val createdAt:Long=System.currentTimeMillis(),
    val serverAt:Long?=null,
    val receipt:Receipt=Receipt.QUEUED,
    val deliveredAck:Boolean=false,
    val readAck:Boolean=false,
    val notified:Boolean=false
)
internal object ChatLimits {
    const val MAX_MEDIA=256*1024
    const val MAX_TEXT=2000
    const val MAX_HISTORY=1000
    const val MAX_LOCAL_BYTES=64L*1024*1024
    const val MAX_NAME=100
    const val MAX_VOICE_MS=60_000L
    val mimeTypes=setOf("image/jpeg","image/png","video/mp4","audio/mp4","application/pdf","text/plain")
    fun safeName(s:String)=s.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._ -]"),"_")
        .replace(Regex("[.]{2,}"),"_").trim().trimStart('.',' ').take(MAX_NAME).ifBlank{"attachment"}
    fun validCoordinate(lat:Double?,lon:Double?)=lat!=null&&lon!=null&&lat.isFinite()&&lon.isFinite()&&lat in -90.0..90.0&&lon in -180.0..180.0
    fun validText(text:String)=text.trim().isNotBlank()&&text.length<=MAX_TEXT&&text.toByteArray(Charsets.UTF_8).size<=8000
    fun validMedia(mime:String?,data:ByteArray?):Boolean {
        if(mime !in mimeTypes||data==null||data.isEmpty()||data.size>MAX_MEDIA)return false
        fun starts(vararg v:Int)=data.size>=v.size&&v.indices.all{(data[it].toInt() and 255)==v[it]}
        return when(mime){
            "image/jpeg"->starts(0xff,0xd8,0xff)
            "image/png"->starts(137,80,78,71,13,10,26,10)
            "video/mp4","audio/mp4"->data.size>12&&data.copyOfRange(4,8).contentEquals("ftyp".toByteArray())
            "application/pdf"->starts(37,80,68,70,45)
            "text/plain"->runCatching{
                val d=Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data)).toString()
                d.none{it=='\u0000' || (it.isISOControl()&&it!='\n'&&it!='\r'&&it!='\t')}
            }.getOrDefault(false)
            else->false
        }
    }
    fun valid(m:LocalMessage):Boolean {
        if(!m.generation.matches(Regex("[a-f0-9]{64}"))||m.senderUid.isBlank()||m.createdAt<=0||m.id.length !in 16..128)return false
        return when(m.kind){
            MessageKind.TEXT,MessageKind.FREIGHT->validText(m.text)&&m.bytes==null&&m.lat==null&&m.lon==null
            MessageKind.LOCATION->validCoordinate(m.lat,m.lon)&&m.bytes==null&&m.text.length<=MAX_TEXT
            MessageKind.PHOTO->m.mime in setOf("image/jpeg","image/png")&&validMedia(m.mime,m.bytes)&&m.filename!=null
            MessageKind.VOICE->m.mime=="audio/mp4"&&validMedia(m.mime,m.bytes)&&m.durationMs!=null&&m.durationMs in 1..MAX_VOICE_MS&&m.filename!=null
            MessageKind.FILE->m.mime in setOf("application/pdf","text/plain","video/mp4")&&validMedia(m.mime,m.bytes)&&m.filename!=null
        }
    }
    /** Bytes from another authenticated device may be malformed; persist without executing,
     * and validate media signature only on user-initiated viewing/export. */
    fun validReceived(m:LocalMessage):Boolean =
        m.generation.matches(Regex("[a-f0-9]{64}")) && m.senderUid.isNotBlank() && m.createdAt>0 &&
        ChatPolicy.validId(m.id) && ChatPolicy.validPayload(ChatPayload(
            when(m.kind){MessageKind.TEXT->ChatKind.TEXT;MessageKind.FREIGHT->ChatKind.FREIGHT;MessageKind.LOCATION->ChatKind.LOCATION;else->ChatKind.ATTACHMENT},
            m.text.ifBlank{null},m.lat,m.lon,m.filename,m.mime,m.bytes))
    fun advance(old:Receipt,next:Receipt):Receipt {
        if(old==Receipt.FAILED)return if(next in setOf(Receipt.SENT,Receipt.DELIVERED,Receipt.READ))next else old
        if(next==Receipt.FAILED)return if(old==Receipt.QUEUED)next else old
        return if(next.ordinal>old.ordinal)next else old
    }
}
/** Chat is independent of trip/GPS state. Exact paired identity and visible UI still required. */
internal fun chatAvailable(resumed:Boolean,uid:String?,link:ChatLink?):Boolean =
    resumed && !uid.isNullOrBlank() && link?.valid()==true && link.peer(uid)!=null

internal fun LocalMessage.cloudMessage(link:ChatLink):ChatMessage = ChatMessage(
    id,senderUid,checkNotNull(link.peer(senderUid)),ChatPayload(
        when(kind){MessageKind.TEXT->ChatKind.TEXT;MessageKind.FREIGHT->ChatKind.FREIGHT;MessageKind.LOCATION->ChatKind.LOCATION;else->ChatKind.ATTACHMENT},
        text.ifBlank{null},lat,lon,filename,mime,bytes),createdAt
)
internal fun ChatMessage.toLocal(generation:String,ownUid:String):LocalMessage {
    val p=payload
    val kind=when(p.kind){
        ChatKind.TEXT->MessageKind.TEXT
        ChatKind.FREIGHT->MessageKind.FREIGHT
        ChatKind.LOCATION->MessageKind.LOCATION
        ChatKind.ATTACHMENT->when {
            p.mime?.startsWith("image/")==true->MessageKind.PHOTO
            p.mime?.startsWith("audio/")==true->MessageKind.VOICE
            else->MessageKind.FILE
        }
    }
    return LocalMessage(id,generation,senderUid,kind,p.text.orEmpty(),p.mime,p.filename,p.bytes,p.lat,p.lon,
        null,clientCreatedAtMillis,sentAtMillis,
        when {readAtMillis!=null->Receipt.READ;deliveredAtMillis!=null->Receipt.DELIVERED;sentAtMillis!=null->Receipt.SENT;else->Receipt.QUEUED},
        deliveredAck=senderUid==ownUid||deliveredAtMillis!=null,readAck=senderUid==ownUid||readAtMillis!=null)
}

// Compact measured peaks in the existing optional attachment caption.
internal fun voiceCaption(peaks:List<Int>, duration:Long):String {
    if(peaks.isEmpty())return ""
    val bars=peaks.chunked((peaks.size+31)/32).joinToString("") {
        (kotlin.math.sqrt(it.max().coerceIn(0,32767)/32767.0)*15).toInt().toString(16)
    }
    return "DAF1:$duration:$bars"
}
internal fun readVoiceCaption(text:String):Pair<Long,List<Int>>?{
    if(!text.matches(Regex("DAF1:[0-9]{1,5}:[0-9a-f]{1,32}")))return null
    val duration=text.substringAfter(':').substringBefore(':').toLong()
    if(duration !in 1..ChatLimits.MAX_VOICE_MS)return null
    return duration to text.substringAfterLast(':').map{it.digitToInt(16)}
}
