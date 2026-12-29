package tm.dafcargo.asia.chat.cloud

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import tm.dafcargo.asia.gps.cloud.FirebaseGpsCloud

/**
 * Uses exactly the already-provisioned Firebase pairing, anonymous Auth and the same memory-only
 * Firestore cache as GPS. All durable data belongs to the calling SQLite store; never cloud-write
 * a message merely because an offline SDK accepted it. No Storage bucket, FCM key, or credentials.
 */
class ChatCloud(context:Context) {
    private val gps=FirebaseGpsCloud(context.applicationContext)
    private val db:FirebaseFirestore?=gps.takeIf{it.configured}?.let{FirebaseFirestore.getInstance()}
    val configured get()=gps.configured && db!=null
    val currentUid get()=gps.currentUid
    private fun database()=checkNotNull(db){"CHAT_NOT_CONFIGURED"}
    private fun identity(link:ChatLink):String=checkNotNull(currentUid?.takeIf{link.valid()&&link.peer(it)!=null}){"CHAT_UNPAIRED"}
    private fun root(link:ChatLink)=database().collection("gpsPairs").document(link.ownerUid)
        .collection("chat").document(link.generation)
    private fun messages(link:ChatLink)=root(link).collection("messages")
    private fun presence(link:ChatLink)=root(link).collection("presence")

    /** Auth must already be initialized by the explicit pairing UI. SERVER reads prove membership. */
    suspend fun resolveLink(ownerUid:String):ChatLink? {
        val uid=currentUid?:return null
        if(!configured || ownerUid.isBlank() || ownerUid.length>128 || ownerUid.contains('/'))return null
        val p=try { if(uid==ownerUid)gps.ownPair() else gps.refreshDriver(ownerUid) }
        catch(e:FirebaseFirestoreException){
            if(e.code==FirebaseFirestoreException.Code.PERMISSION_DENIED||e.code==FirebaseFirestoreException.Code.UNAUTHENTICATED)return null
            throw e
        }
        return p?.let{ChatLink(it.ownerUid,it.driverUid,it.generation)}
            ?.takeIf{it.valid()&&it.peer(uid)!=null&&it.ownerUid==ownerUid}
    }
    private suspend fun writeOperation(block:suspend ()->ChatResult):ChatResult =
        try{ withTimeout(NETWORK_TIMEOUT_MS){block()} }
        catch(_:TimeoutCancellationException){ChatResult.RETRY}
        catch(e:CancellationException){throw e}
        catch(e:FirebaseFirestoreException){
            when(e.code){
                FirebaseFirestoreException.Code.PERMISSION_DENIED,FirebaseFirestoreException.Code.UNAUTHENTICATED -> ChatResult.UNPAIRED
                FirebaseFirestoreException.Code.INVALID_ARGUMENT -> ChatResult.INVALID
                else -> ChatResult.RETRY
            }
        }catch(_:Exception){ChatResult.RETRY}

    /** Transaction requires network; exact message IDs are idempotent and immutable. */
    suspend fun send(link:ChatLink,message:ChatMessage):ChatResult {
        val uid=currentUid ?:return ChatResult.UNPAIRED
        if(!configured || !link.valid() || link.peer(uid)==null)return ChatResult.UNPAIRED
        if(!ChatPolicy.validMessage(link,uid,message,System.currentTimeMillis()))return ChatResult.INVALID
        val ref=messages(link).document(message.id)
        return writeOperation {
            database().runTransaction { tx->
                val old=tx.get(ref)
                if(old.exists()){
                    val existing=decode(old,link)
                    if(existing!=null && existing.senderUid==message.senderUid &&
                        existing.recipientUid==message.recipientUid &&
                        existing.clientCreatedAtMillis==message.clientCreatedAtMillis &&
                        existing.payload.same(message.payload))ChatResult.SENT else ChatResult.INVALID
                }else{
                    val p=message.payload
                    tx.set(ref,mapOf(
                        "id" to message.id,"senderUid" to message.senderUid,"recipientUid" to message.recipientUid,
                        "generation" to link.generation,"kind" to p.kind.name,"text" to p.text,
                        "lat" to p.lat,"lon" to p.lon,"filename" to p.filename,"mime" to p.mime,
                        "bytes" to p.bytes?.let(Blob::fromBytes),"clientCreatedAtMillis" to message.clientCreatedAtMillis,
                        "sentAt" to FieldValue.serverTimestamp(),"deliveredAt" to null,"readAt" to null
                    ))
                    ChatResult.SENT
                }
            }.await()
        }
    }
    private fun ordered(link:ChatLink,direction:Query.Direction)=messages(link)
        .orderBy("sentAt",direction).orderBy(FieldPath.documentId(),direction)

    /** Network-only, ascending pages with exact seconds/nanoseconds + ID cursor. */
    suspend fun history(link:ChatLink,after:ChatCursor?=null,limit:Int=ChatPolicy.PAGE_LIMIT):List<ChatMessage> {
        identity(link);require(limit in 1..ChatPolicy.PAGE_LIMIT)
        var q:Query=ordered(link,Query.Direction.ASCENDING)
        if(after!=null){
            require(ChatPolicy.validId(after.id)&&after.nanoseconds in 0..999999999)
            q=q.startAfter(Timestamp(after.seconds,after.nanoseconds),after.id)
        }
        return withTimeout(NETWORK_TIMEOUT_MS) {
            q.limit(limit.toLong()).get(Source.SERVER).await().documents.map{
                checkNotNull(decode(it,link)){"CHAT_INVALID_REMOTE_MESSAGE"}
            }
        }
    }
    suspend fun getMessage(link:ChatLink,id:String):ChatMessage? {
        identity(link);require(ChatPolicy.validId(id))
        return withTimeout(NETWORK_TIMEOUT_MS){messages(link).document(id).get(Source.SERVER).await().let{decode(it,link)}}
    }
    /** Latest window only; observers must persist receipts and reconcile cursor/history on resume. */
    fun observe(link:ChatLink):Flow<ChatFeed> {
        if(!configured || currentUid?.let{link.valid()&&link.peer(it)!=null}!=true)
            return flowOf(ChatFeed(emptyList(),true,"CHAT_UNPAIRED"))
        return callbackFlow {
            val reg=ordered(link,Query.Direction.DESCENDING).limit(ChatPolicy.PAGE_LIMIT.toLong())
                .addSnapshotListener(MetadataChanges.INCLUDE){snapshot,error->
                    if(error!=null){
                        trySend(ChatFeed(emptyList(),true,"CHAT_UNAVAILABLE"));return@addSnapshotListener
                    }
                    val result=runCatching{snapshot?.documents.orEmpty().filterNot{it.metadata.hasPendingWrites()}.map{checkNotNull(decode(it,link))}.asReversed()}
                    trySend(if(result.isSuccess)ChatFeed(result.getOrThrow(),snapshot?.metadata?.isFromCache!=false)
                        else ChatFeed(emptyList(),true,"CHAT_INVALID_REMOTE_MESSAGE"))
                }
            awaitClose{reg.remove()}
        }
    }
    /** Recipient writes delivered only after durable local storage; read only after actual UI read. */
    suspend fun acknowledge(link:ChatLink,id:String,read:Boolean):ChatResult {
        val uid=currentUid?:return ChatResult.UNPAIRED
        if(!configured || !link.valid() || link.peer(uid)==null)return ChatResult.UNPAIRED
        if(!ChatPolicy.validId(id))return ChatResult.INVALID
        val ref=messages(link).document(id)
        return writeOperation {
            database().runTransaction { tx->
                val s=tx.get(ref)
                val m=decode(s,link)
                if(m==null || m.recipientUid!=uid)return@runTransaction ChatResult.INVALID
                val update=mutableMapOf<String,Any>()
                if(m.deliveredAtMillis==null)update["deliveredAt"]=FieldValue.serverTimestamp()
                if(read && m.readAtMillis==null)update["readAt"]=FieldValue.serverTimestamp()
                if(update.isNotEmpty())tx.update(ref,update)
                ChatResult.SENT
            }.await()
        }
    }
    /** Presence means last confirmed voluntary client activity, never proof that someone is online. */
    suspend fun publishPresence(link:ChatLink):ChatResult {
        val uid=currentUid?:return ChatResult.UNPAIRED
        if(!configured || !link.valid() || link.peer(uid)==null)return ChatResult.UNPAIRED
        val ref=presence(link).document(uid)
        return writeOperation {
            database().runTransaction { tx->
                tx.set(ref,mapOf("uid" to uid,"lastSeenAt" to FieldValue.serverTimestamp()))
                ChatResult.SENT
            }.await()
        }
    }
    fun observePresence(link:ChatLink):Flow<PeerPresence> {
        val uid=currentUid
        val peer=uid?.takeIf{configured&&link.valid()}?.let{link.peer(it)}
            ?:return flowOf(PeerPresence(error="CHAT_UNPAIRED",fromCache=true))
        return callbackFlow {
            val reg=presence(link).document(peer).addSnapshotListener(MetadataChanges.INCLUDE){snap,error->
                if(error!=null)trySend(PeerPresence(fromCache=true,error="CHAT_UNAVAILABLE"))
                else trySend(PeerPresence(
                    lastSeenAtMillis=snap?.takeIf{it.getString("uid")==peer&&!it.metadata.hasPendingWrites()}
                        ?.getTimestamp("lastSeenAt")?.toDate()?.time,
                    fromCache=snap?.metadata?.isFromCache!=false
                ))
            }
            awaitClose{reg.remove()}
        }
    }
    private fun decode(s:DocumentSnapshot,link:ChatLink):ChatMessage? {
        if(!s.exists() || s.metadata.hasPendingWrites() || s.id!=s.getString("id") ||
            s.getString("generation")!=link.generation || !ChatPolicy.validId(s.id))return null
        val sender=s.getString("senderUid")?:return null
        val receiver=s.getString("recipientUid")?:return null
        if(link.peer(sender)!=receiver)return null
        val kind=s.getString("kind")?.let{runCatching{ChatKind.valueOf(it)}.getOrNull()}?:return null
        val payload=ChatPayload(kind,s.getString("text"),s.getDouble("lat"),s.getDouble("lon"),
            s.getString("filename"),s.getString("mime"),s.getBlob("bytes")?.toBytes())
        if(!ChatPolicy.validPayload(payload,strictUserText=false))return null
        val timestamp=s.getTimestamp("sentAt")?:return null
        val delivered=s.getTimestamp("deliveredAt")?.toDate()?.time
        val read=s.getTimestamp("readAt")?.toDate()?.time
        val sent=timestamp.toDate().time
        if(delivered!=null&&delivered<sent || read!=null&&(delivered==null||read<delivered))return null
        val clientTime=s.getLong("clientCreatedAtMillis")?.takeIf{it>0}?:return null
        return ChatMessage(s.id,sender,receiver,payload,clientTime,sent,delivered,read,
            ChatCursor(timestamp.seconds,timestamp.nanoseconds,s.id))
    }
    companion object {private const val NETWORK_TIMEOUT_MS=20000L}
}
