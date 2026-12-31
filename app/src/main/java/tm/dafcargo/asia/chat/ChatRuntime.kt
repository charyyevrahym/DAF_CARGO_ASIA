package tm.dafcargo.asia.chat

import androidx.core.content.edit
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tm.dafcargo.asia.MainActivity
import tm.dafcargo.asia.gps.ui.CargoApplication
import tm.dafcargo.asia.chat.cloud.*
import java.util.concurrent.TimeUnit

/** Consent and pairing are checked again server-side on each write/read. */
object ChatRuntime {
    internal val revision=MutableStateFlow(0)
    internal val lock=Mutex()
    internal val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    @Volatile internal var visibleGeneration:String?=null
    private const val PERIODIC="cargo_chat_periodic"
    private const val NOW="cargo_chat_sync"
    internal fun bump(){ revision.update{it+1} }
    internal fun cloud(context:Context)=ChatCloud(context.applicationContext)
    internal fun cachedLink(context:Context):ChatLink? {
        val ctx=context.applicationContext
        val uid=(ctx as CargoApplication).gpsCloud.currentUid ?:return null
        val p=ctx.getSharedPreferences("cargo_chat_binding",Context.MODE_PRIVATE)
        val owner=p.getString("owner",null)?:return null
        val driver=p.getString("driver",null)?:return null
        val gen=p.getString("gen",null)?:return null
        return ChatLink(owner,driver,gen).takeIf{it.peer(uid)!=null&&gen.matches(Regex("[a-f0-9]{64}"))&&!ChatStore.get(ctx).isRevoked(gen)}
    }
    private fun saveLink(ctx:Context,link:ChatLink) {
        ctx.getSharedPreferences("cargo_chat_binding",Context.MODE_PRIVATE).edit(commit = true) { putString("owner",link.ownerUid).putString("driver",link.driverUid)
            .putString("gen",link.generation) }
    }
    internal suspend fun verify(context:Context):ChatLink? = withContext(Dispatchers.IO){
        val ctx=context.applicationContext
        val gps=(ctx as CargoApplication).gpsCloud
        val uid=gps.currentUid?:return@withContext null
        val prior=cachedLink(ctx)
        val owner=gps.cachedDriverLink()?.ownerUid?:prior?.ownerUid ?: ctx.getSharedPreferences("cargo_gps_ui",Context.MODE_PRIVATE)
            .getString("owner_uid","")?.takeIf{it==uid} ?:return@withContext null
        val link=try{cloud(ctx).resolveLink(owner)}
        catch(e:FirebaseFirestoreException){
            if(e.code==FirebaseFirestoreException.Code.PERMISSION_DENIED||e.code==FirebaseFirestoreException.Code.UNAUTHENTICATED){
                prior?.let{revoke(ctx,it.generation)};return@withContext null
            }
            throw e
        }
        if(link==null||link.peer(uid)==null||ChatStore.get(ctx).isRevoked(link.generation)){
            prior?.let{revoke(ctx,it.generation)}
            return@withContext null
        }
        if(prior!=null&&prior.generation!=link.generation)revoke(ctx,prior.generation)
        saveLink(ctx,link)
        link
    }
    /** App startup never creates credentials/signs in or accesses location. */
    fun init(context:Context){
        val ctx=context.applicationContext
        scope.launch{
            startPeriodicIfPaired(ctx)
            ctx.filesDir.resolve("chat_temp").listFiles()?.forEach{it.delete()}
        }
    }
    internal fun startPeriodicIfPaired(ctx:Context){
        val gps=(ctx.applicationContext as CargoApplication).gpsCloud
        val hasOwner=ctx.getSharedPreferences("cargo_gps_ui",Context.MODE_PRIVATE).getString("owner_uid",null)==gps.currentUid && gps.currentUid!=null
        if(!gps.configured||gps.currentUid==null||(!hasOwner&&gps.cachedDriverLink()==null&&cachedLink(ctx)==null))return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ChatSyncWorker>(15,TimeUnit.MINUTES).setConstraints(net()).build())
    }
    /** Opening the app gives pending chat a chance to sync without waiting for the periodic job. */
    fun refreshOnForeground(context:Context){
        val ctx=context.applicationContext
        scope.launch{
            startPeriodicIfPaired(ctx)
            val gps=(ctx as CargoApplication).gpsCloud
            if(gps.configured&&gps.currentUid!=null&&cachedLink(ctx)!=null)schedule(ctx)
        }
    }
    private fun net()=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun onNetworkRestored(context:Context){scope.launch{val ctx=context.applicationContext;startPeriodicIfPaired(ctx);if((ctx as CargoApplication).gpsCloud.configured&&(ctx.gpsCloud.currentUid!=null)){
            // Escape the old network's WorkManager backoff; the same mutex and IDs serialize both workers.
            WorkManager.getInstance(ctx).enqueueUniqueWork("cargo_chat_reconnect",ExistingWorkPolicy.KEEP,request())
        }}}
    private fun request()=OneTimeWorkRequestBuilder<ChatSyncWorker>().setConstraints(net()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
    internal fun schedule(ctx:Context){
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW,ExistingWorkPolicy.KEEP,request())
    }
    fun revoke(context:Context,generation:String){
        val ctx=context.applicationContext
        // Clear data and queue before any later worker may attempt transmission.
        ChatStore.get(ctx).revoke(generation)
        val p=ctx.getSharedPreferences("cargo_chat_binding",Context.MODE_PRIVATE)
        if(p.getString("gen",null)==generation)p.edit(commit = true) { clear() }
        if(visibleGeneration==generation)visibleGeneration=null
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        bump()
    }
    internal suspend fun sync(context:Context):Boolean=withContext(Dispatchers.IO){lock.withLock{
        val ctx=context.applicationContext
        val cloud=cloud(ctx)
        if(!cloud.configured||cloud.currentUid==null)return@withLock true
        val link=verify(ctx)?:return@withLock true
        val uid=cloud.currentUid?:return@withLock true
        val store=ChatStore.get(ctx)
        var retry=false
        for(m in store.pending(link.generation,uid)){
            if(store.isRevoked(link.generation))return@withLock true
            when(cloud.send(link,m.cloudMessage(link))){
                ChatResult.SENT->store.setReceipt(link.generation,m.id,Receipt.SENT)
                ChatResult.INVALID->store.setReceipt(link.generation,m.id,Receipt.FAILED)
                ChatResult.UNPAIRED->{
                    // A valid pair can be denied an attachment by an older MIME policy.
                    // Only a server pairing check may revoke the local conversation.
                    if(verify(ctx)!=link)return@withLock true
                    store.setReceipt(link.generation,m.id,Receipt.FAILED)
                }
                ChatResult.RETRY->{retry=true;break}
            }
        }
        // Fetch ordered pages using the last durably committed cursor. Never skip a failed local insert.
        var cursor=store.cursor(link.generation)
        var blocked=false
        repeat(5){
            if(blocked)return@repeat
            val page=cloud.history(link,cursor,20)
            for(m in page){
                if(m.sentAtMillis==null||m.cursor==null||!store.merge(m.toLocal(link.generation,uid))){blocked=true;break}
                cursor=m.cursor;store.setCursor(link.generation,m.cursor)
            }
            if(page.size<20)blocked=true
        }
        // Old messages may be outside the latest page; refresh a strictly bounded selection.
        for(m in store.awaitingReceipt(link.generation,uid)){
            val updated=cloud.getMessage(link,m.id)
            if(updated!=null&&updated.sentAtMillis!=null)store.merge(updated.toLocal(link.generation,uid))
        }
        // "Delivered" means SQLite accepted the recipient's copy, not merely server upload.
        for(m in store.deliveries(link.generation,uid)){
            when(cloud.acknowledge(link,m.id,false)){
                ChatResult.SENT->store.ack(link.generation,m.id,false)
                ChatResult.UNPAIRED->{revoke(ctx,link.generation);return@withLock true}
                ChatResult.RETRY->{retry=true;break}
                ChatResult.INVALID->Unit
            }
        }
        // Only persisted intents from a previous safe, visible render may be replayed after reconnect.
        for(m in store.readIntents(link.generation,uid)){
            when(cloud.acknowledge(link,m.id,true)){
                ChatResult.SENT->store.ack(link.generation,m.id,true)
                ChatResult.UNPAIRED->{revoke(ctx,link.generation);return@withLock true}
                ChatResult.RETRY->{retry=true;break}
                ChatResult.INVALID->Unit
            }
        }
        if(store.hasPending(link.generation,uid)||store.readIntents(link.generation,uid).isNotEmpty()||!blocked)retry=true
        notifyIncoming(ctx,link,uid)
        bump()
        !retry
    }}
    /** Only UI invokes this for actually rendered messages while safely visible.
     * Save the read intent first; WorkManager can send it even after losing network. */
    internal suspend fun acknowledgeRead(context:Context,link:ChatLink,ids:Set<String>)=withContext(Dispatchers.IO){
        lock.withLock{
            if(visibleGeneration!=link.generation||ids.isEmpty())return@withLock
            val uid=cloud(context).currentUid?:return@withLock
            val store=ChatStore.get(context)
            store.markReadIntent(link.generation,uid,ids)
            schedule(context)
        }
    }
    internal fun mergeFeed(ctx:Context,link:ChatLink,feed:ChatFeed){
        scope.launch{
            lock.withLock{
                val uid=cloud(ctx).currentUid?:return@withLock
                if(feed.fromCache||feed.error!=null)return@withLock
                val store=ChatStore.get(ctx)
                for(m in feed.messages)if(m.sentAtMillis!=null)store.merge(m.toLocal(link.generation,uid))
                notifyIncoming(ctx,link,uid)
                bump()
            }
            schedule(ctx)
        }
    }
    internal const val NOTIFY_ID=731
    internal const val CHANNEL="cargo_chat_private"
    private fun notifyIncoming(ctx:Context,link:ChatLink,uid:String){
        val store=ChatStore.get(ctx)
        val messages=store.unnotified(link.generation,uid)
        if(messages.isEmpty())return
        if(visibleGeneration==link.generation){store.markNotified(link.generation,messages.map{it.id});return}
        val manager=ctx.getSystemService(NotificationManager::class.java)
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        if(!manager.areNotificationsEnabled())return
        val chan=NotificationChannel(CHANNEL,"Şahsy habarlar",NotificationManager.IMPORTANCE_LOW)
        chan.setSound(null,null);chan.enableVibration(false);chan.lockscreenVisibility=android.app.Notification.VISIBILITY_SECRET
        manager.createNotificationChannel(chan)
        if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return
        val intent=android.content.Intent(ctx,MainActivity::class.java).putExtra("open_chat",true).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending=android.app.PendingIntent.getActivity(ctx,NOTIFY_ID,intent,android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=NotificationCompat.Builder(ctx,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("Şahsy habarlar")
            .setContentText("Täze habar. Duralgaňyzda açyň.")
            .setSilent(true).setVisibility(NotificationCompat.VISIBILITY_SECRET).setAutoCancel(true).setContentIntent(pending).build()
        runCatching{manager.notify(NOTIFY_ID,notification)}.onSuccess{store.markNotified(link.generation,messages.map{it.id})}
    }
}
class ChatSyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=try{if(ChatRuntime.sync(applicationContext))Result.success()else Result.retry()}
    catch(e:CancellationException){throw e}
    catch(e:FirebaseFirestoreException){
        if(e.code==FirebaseFirestoreException.Code.PERMISSION_DENIED||e.code==FirebaseFirestoreException.Code.UNAUTHENTICATED){
            ChatRuntime.cachedLink(applicationContext)?.let{ChatRuntime.revoke(applicationContext,it.generation)}
            Result.success()
        }else Result.retry()
    }catch(_:Exception){Result.retry()}
}
