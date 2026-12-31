package tm.dafcargo.asia.chat.cloud

data class ChatLink(val ownerUid:String,val driverUid:String,val generation:String) {
    fun peer(uid:String):String?=when(uid){ownerUid->driverUid;driverUid->ownerUid;else->null}
    fun valid()=ownerUid.isNotBlank() && ownerUid.length<=128 && driverUid.isNotBlank() &&
        driverUid.length<=128 && ownerUid!=driverUid && !ownerUid.contains('/') && !driverUid.contains('/') &&
        generation.matches(Regex("^[0-9a-f]{64}$"))
}
enum class ChatKind { TEXT, LOCATION, FREIGHT, ATTACHMENT }
data class ChatPayload(
    val kind:ChatKind,val text:String?=null,val lat:Double?=null,val lon:Double?=null,
    val filename:String?=null,val mime:String?=null,val bytes:ByteArray?=null
) {
    fun same(other:ChatPayload):Boolean=kind==other.kind && text==other.text &&
        lat==other.lat && lon==other.lon && filename==other.filename && mime==other.mime &&
        (if(bytes==null)other.bytes==null else other.bytes!=null && bytes.contentEquals(other.bytes))
}
data class ChatCursor(val seconds:Long,val nanoseconds:Int,val id:String)
data class ChatMessage(
    val id:String,val senderUid:String,val recipientUid:String,val payload:ChatPayload,val clientCreatedAtMillis:Long,
    val sentAtMillis:Long?=null,val deliveredAtMillis:Long?=null,val readAtMillis:Long?=null,val cursor:ChatCursor?=null
)
enum class ChatResult { SENT, RETRY, UNPAIRED, INVALID }
data class ChatFeed(val messages:List<ChatMessage>,val fromCache:Boolean,val error:String?=null)
data class PeerPresence(val lastSeenAtMillis:Long?=null,val fromCache:Boolean=false,val error:String?=null)

object ChatPolicy {
    const val MAX_ATTACHMENT_BYTES=262144
    const val PAGE_LIMIT=20
    const val MAX_AGE_MS=2592000000L
    val mimeSuffixes = mapOf(
        "image/jpeg" to setOf("jpg","jpeg"),"image/png" to setOf("png"),
        "video/mp4" to setOf("mp4"),
        "audio/mp4" to setOf("m4a","mp4"),"application/pdf" to setOf("pdf"),
        "text/plain" to setOf("txt")
    )
    fun validId(id:String)=id.matches(Regex("^[A-Za-z0-9_-]{1,80}$"))
    private fun filenameValid(filename:String?,mime:String?):Boolean {
        if(filename==null || !filename.matches(Regex("^[A-Za-z0-9_-][A-Za-z0-9._ -]{0,99}$")) ||
            filename.contains("..") || filename.substringAfterLast('.', "") !in mimeSuffixes[mime].orEmpty()) return false
        return true
    }
    fun validPayload(p:ChatPayload, strictUserText:Boolean=true):Boolean {
        val noLocation=p.lat==null && p.lon==null
        val noMedia=p.filename==null && p.mime==null && p.bytes==null
        fun requiredText(max:Int)=p.text?.let{
            it.codePointCount(0,it.length)<=max && if(strictUserText)it.isNotBlank() else it.isNotEmpty()
        }==true
        fun optionalText(max:Int)=p.text==null || requiredText(max)
        return when(p.kind){
            ChatKind.TEXT -> noLocation && noMedia && requiredText(4000)
            ChatKind.FREIGHT -> noLocation && noMedia && requiredText(1500)
            ChatKind.LOCATION -> noMedia && optionalText(300) &&
                p.lat?.let{it.isFinite()&&it in -90.0..90.0}==true &&
                p.lon?.let{it.isFinite()&&it in -180.0..180.0}==true
            ChatKind.ATTACHMENT -> noLocation && optionalText(500) && filenameValid(p.filename,p.mime) &&
                p.bytes?.size?.let{it in 1..MAX_ATTACHMENT_BYTES}==true
        }
    }
    fun validMessage(link:ChatLink,uid:String,message:ChatMessage,now:Long):Boolean =
        link.valid() && validId(message.id) && message.senderUid==uid &&
        link.peer(uid)==message.recipientUid && validPayload(message.payload) &&
        message.clientCreatedAtMillis>0 && message.clientCreatedAtMillis>now-MAX_AGE_MS &&
        message.clientCreatedAtMillis<=now+120_000L
}

