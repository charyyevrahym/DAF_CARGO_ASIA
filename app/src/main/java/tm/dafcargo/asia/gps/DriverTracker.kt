package tm.dafcargo.asia.gps

import androidx.core.content.edit
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

internal object DriverRuntime {
    val state=MutableStateFlow(DriverStatus())
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    /** A volatile request token makes Stop/Revoke take effect before a posted start/fix is processed. */
    @Volatile var request:StartRequest?=null
    @Volatile var serviceRunning=false
    @Volatile var stopping=false
    private val withheldPairs=ConcurrentHashMap.newKeySet<kotlin.Pair<String,String>>()
    fun withhold(context:Context,owner:String,generation:String){
        withheldPairs.add(owner to generation)
        // Durable fail-closed marker, written before any later upload can be scheduled.
        context.getSharedPreferences("cargo-gps-consent",Context.MODE_PRIVATE).edit(commit = true) { putBoolean(owner+"|"+generation,true) }
    }
    fun withheld(context:Context,owner:String,generation:String)=withheldPairs.contains(owner to generation) ||
        context.getSharedPreferences("cargo-gps-consent",Context.MODE_PRIVATE).getBoolean(owner+"|"+generation,false)
    val lock=Any()
    @Volatile private var recoverStarted=false
    @Volatile var recoveryFinished=false

    data class StartRequest(val owner:String,val generation:String,val resume:Boolean)
    fun notice(s:Session?)=when(s?.sample?.terminalReason){
        "PAUSED"->DriverNotice.PAUSED
        "FINISHED"->DriverNotice.FINISHED
        "REVOKED"->DriverNotice.REVOKED
        "INTERRUPTED"->DriverNotice.INTERRUPTED
        else->DriverNotice.IDLE
    }
    fun refreshCounts(context:Context){
        val c=GpsStore.get(context).counts()
        state.update{it.copy(pendingCount=c.pending,droppedCount=c.dropped)}
    }
    /** On process restart, report an interrupted trip but never restart location tracking. */
    fun recover(context:Context){
        synchronized(lock){
            if(recoverStarted)return
            recoverStarted=true
        }
        scope.launch {
            try {
                synchronized(lock) {
                    if(serviceRunning||request!=null)return@synchronized
                    val store=GpsStore.get(context)
                    var old=store.session()
                    if(old!=null && withheld(context,old.ownerUid,old.generation)){
                        val revoked=store.terminate(old.ownerUid,old.generation,old.sample.tripId,"REVOKED",System.currentTimeMillis())
                        if(revoked==null)store.forget(old.ownerUid,old.generation,System.currentTimeMillis())
                        old=store.session()
                    }else if(old?.tracking==true){
                        store.terminate(old.ownerUid,old.generation,old.sample.tripId,"INTERRUPTED",System.currentTimeMillis())
                        old=store.session()
                    }
                    val counts=store.counts()
                    if(old!=null)state.value=DriverStatus(ownerUid=old.ownerUid,generation=old.generation,tripId=old.sample.tripId,
                        lastSample=old.sample.takeIf{it.seq>0},pendingCount=counts.pending,droppedCount=counts.dropped,
                        notice=notice(old))
                    else state.update{it.copy(pendingCount=counts.pending,droppedCount=counts.dropped)}
                    if(counts.pending>0)GpsUploadWorker.schedule(context)
                }
            }catch(_:Exception){state.update{it.copy(sharing=false,starting=false,notice=DriverNotice.ERROR)}}
            finally{recoveryFinished=true;state.update{it.copy(initialized=true)}}
        }
    }
}

/** User-facing commands. Start/Resume must originate in the visible UI after explicit consent. */
class DriverTracker(context:Context) {
    private val app=context.applicationContext
    val status:StateFlow<DriverStatus> = DriverRuntime.state.asStateFlow()
    init { DriverRuntime.recover(app) }
    fun prerequisites():DriverPrerequisites=DriverPrerequisites(fineGranted(app),notificationsAllowed(app),
        gpsEnabled(app),GpsGateway.transport!=null && DriverRuntime.recoveryFinished)

    fun startTrip(ownerUid:String,generation:String):Boolean=start(ownerUid,generation,false)
    fun resumeTrip():Boolean {
        val s=status.value
        val owner=s.ownerUid?:return false
        val generation=s.generation?:return false
        if(s.notice!=DriverNotice.PAUSED)return false
        return start(owner,generation,true)
    }
    private fun start(owner:String,generation:String,resume:Boolean):Boolean=synchronized(DriverRuntime.lock){
        val s=status.value
        if(!DriverRuntime.recoveryFinished || s.sharing || s.starting || DriverRuntime.serviceRunning || DriverRuntime.stopping)return@synchronized false
        if(!resume && s.notice==DriverNotice.PAUSED)return@synchronized false
        if(owner.isBlank()||generation.isBlank()||!GpsGateway.canTrack(owner,generation)){
            if(!resume)DriverRuntime.state.update{it.copy(notice=DriverNotice.UNPAIRED)}
            return@synchronized false
        }
        createChannel(app)
        if(!fineGranted(app)||!notificationsAllowed(app)){
            if(!resume)DriverRuntime.state.update{it.copy(notice=DriverNotice.PERMISSION_REQUIRED)}
            return@synchronized false
        }
        if(!gpsEnabled(app)){
            DriverRuntime.state.update{it.copy(gpsAvailable=false,notice=if(resume)DriverNotice.PAUSED else DriverNotice.GPS_UNAVAILABLE)}
            return@synchronized false
        }
        if(DriverRuntime.withheld(app,owner,generation))return@synchronized false
        val request=DriverRuntime.StartRequest(owner,generation,resume)
        DriverRuntime.request=request
        DriverRuntime.state.update{it.copy(starting=true,sharing=false,ownerUid=owner,generation=generation,
            tripId=if(resume)it.tripId else null,lastSample=if(resume)it.lastSample else null,gpsAvailable=true,notice=DriverNotice.STARTING)}
        try{
            ContextCompat.startForegroundService(app,Intent(app,LocationForegroundService::class.java).setAction(LocationForegroundService.START))
            true
        }catch(_:Exception){
            DriverRuntime.request=null
            DriverRuntime.state.update{it.copy(starting=false,sharing=false,notice=if(resume)DriverNotice.PAUSED else DriverNotice.ERROR)}
            false
        }
    }
    /** Stop sharing but keep this trip ID and measured distance for explicit Resume. */
    fun pause(){ stop("PAUSED") }
    /** Stop sharing and close the trip. Previously consented queued fixes may be sent when online. */
    fun finish(){ stop("FINISHED") }
    /** Immediately withhold pending coordinates for this pairing; no future GPS capture. */
    fun revoke(){ stop("REVOKED") }
    /** For unpairing before any local trip/status exists, withhold this precise link explicitly. */
    fun revokePair(ownerUid:String,generation:String){
        val s=status.value
        if(s.ownerUid==ownerUid && s.generation==generation){revoke();return}
        synchronized(DriverRuntime.lock){
            DriverRuntime.withhold(app,ownerUid,generation)
            DriverRuntime.scope.launch{runCatching{
                synchronized(DriverRuntime.lock){
                    GpsStore.get(app).forget(ownerUid,generation,System.currentTimeMillis())
                    DriverRuntime.refreshCounts(app)
                }
            }}
        }
    }
    private fun stop(reason:String){
        synchronized(DriverRuntime.lock){
            val current=status.value
            if(reason=="PAUSED" && !current.sharing && !current.starting)return
            if(reason=="FINISHED" && !current.sharing && !current.starting && current.notice!=DriverNotice.PAUSED)return
            val owner=current.ownerUid
            val generation=current.generation
            if(reason=="REVOKED" && owner!=null && generation!=null)DriverRuntime.withhold(app,owner,generation)
            val requested=DriverRuntime.request
            DriverRuntime.request=null
            val notice=when(reason){"PAUSED"->DriverNotice.PAUSED;"FINISHED"->DriverNotice.FINISHED;else->DriverNotice.REVOKED}
            DriverRuntime.state.update{it.copy(sharing=false,starting=false,notice=notice)}
            if(DriverRuntime.serviceRunning||requested!=null){
                // Posted stop is handled by the already-running service; state is withdrawn above first.
                DriverRuntime.stopping=true
                try{app.startService(Intent(app,LocationForegroundService::class.java).setAction(LocationForegroundService.actionFor(reason)))}
                catch(_:Exception){app.stopService(Intent(app,LocationForegroundService::class.java));DriverRuntime.stopping=false}
            }else if(owner!=null && generation!=null){
                DriverRuntime.stopping=true
                DriverRuntime.scope.launch{
                    terminateIdle(app,owner,generation,reason,notice,current.tripId)
                }
            }
        }
    }
    private fun terminateIdle(context:Context,owner:String,generation:String,reason:String,notice:DriverNotice,trip:String?){
        try {
            synchronized(DriverRuntime.lock){
                val store=GpsStore.get(context)
                val old=store.session()
                if(old?.ownerUid==owner && old.generation==generation && (trip==null || old.sample.tripId==trip)){
                    val terminal=store.terminate(owner,generation,old.sample.tripId,reason,System.currentTimeMillis())
                    if(reason=="REVOKED" && terminal==null)store.forget(owner,generation,System.currentTimeMillis())
                    DriverRuntime.state.update{it.copy(lastSample=terminal?:store.session()?.sample?.takeIf{a->a.seq>0},notice=notice,sharing=false,starting=false)}
                }
                DriverRuntime.refreshCounts(context)
                GpsUploadWorker.schedule(context)
                DriverRuntime.stopping=false
            }
        }catch(_:Exception){DriverRuntime.stopping=false;DriverRuntime.state.update{it.copy(notice=DriverNotice.ERROR)}}
    }
    companion object {
        internal const val CHANNEL="driver_gps_sharing"
        internal const val NOTIF_ID=9081
        internal fun createChannel(context:Context){
            val manager=context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"GPS sharing / GPS paýlaşmak",NotificationManager.IMPORTANCE_LOW)
                .apply{description="Trip GPS is visible while the driver shares";setShowBadge(false)})
        }
        internal fun fineGranted(context:Context)=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        internal fun notificationsAllowed(context:Context):Boolean {
            if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false
            val manager=context.getSystemService(NotificationManager::class.java)
            return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
        }
        internal fun gpsEnabled(context:Context)=runCatching{context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)}.getOrDefault(false)
    }
}
