package tm.dafcargo.asia.gps

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tm.dafcargo.asia.DriverStore
import tm.dafcargo.asia.MainActivity

/**
 * Explicitly started, visible, location-type foreground service. START_NOT_STICKY,
 * no BOOT_COMPLETED and no background permission. A killed process never silently resumes GPS.
 */
class LocationForegroundService : Service(), LocationListener {
    companion object {
        const val START="tm.dafcargo.asia.gps.START"
        private const val PAUSE="tm.dafcargo.asia.gps.PAUSE"
        private const val FINISH="tm.dafcargo.asia.gps.FINISH"
        private const val REVOKE="tm.dafcargo.asia.gps.REVOKE"
        fun actionFor(reason:String)=when(reason){"PAUSED"->PAUSE;"FINISHED"->FINISH;else->REVOKE}
    }
    private val job=SupervisorJob()
    private val scope=CoroutineScope(job+Dispatchers.Main.immediate)
    private val operations=Mutex()
    private lateinit var lm:LocationManager
    private var start:DriverRuntime.StartRequest?=null
    private var session:Session?=null
    private var accumulator=GpsAccumulator()
    private var terminated=false
    private var registered=false
    private var foreground=false
    private var lastNotificationNotice:DriverNotice?=null
    private var watchdog:Job?=null
    private var consentElapsed=Long.MAX_VALUE
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        lm=getSystemService(LocationManager::class.java)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        when(intent?.action){
            START -> {
                if(foreground)return START_NOT_STICKY
                DriverRuntime.serviceRunning=true
                start=DriverRuntime.request
                try{
                    DriverTracker.createChannel(this)
                    ServiceCompat.startForeground(this,DriverTracker.NOTIF_ID,notification(DriverNotice.WAITING_FIX),
                        if(Build.VERSION.SDK_INT>=29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
                    foreground=true
                    lastNotificationNotice=DriverNotice.WAITING_FIX
                }catch(_:Exception){
                    DriverRuntime.request=null;DriverRuntime.serviceRunning=false;DriverRuntime.stopping=false
                    DriverRuntime.state.update{it.copy(sharing=false,starting=false,notice=DriverNotice.PERMISSION_REQUIRED)}
                    stopSelf()
                    return START_NOT_STICKY
                }
                val requested=start
                if(requested==null){ finishNow("INTERRUPTED",DriverNotice.INTERRUPTED);return START_NOT_STICKY }
                scope.launch{begin(requested)}
            }
            PAUSE -> finishNow("PAUSED",DriverNotice.PAUSED)
            FINISH -> finishNow("FINISHED",DriverNotice.FINISHED)
            REVOKE -> finishNow("REVOKED",DriverNotice.REVOKED)
            else -> {if(foreground)finishNow("INTERRUPTED",DriverNotice.INTERRUPTED)else stopSelf()}
        }
        return START_NOT_STICKY
    }
    private fun permitted(r:DriverRuntime.StartRequest):Boolean =
        DriverRuntime.request===r && !DriverRuntime.withheld(this,r.owner,r.generation) &&
            DriverTracker.fineGranted(this) && DriverTracker.notificationsAllowed(this) &&
            GpsGateway.canTrack(r.owner,r.generation)
    private suspend fun begin(r:DriverRuntime.StartRequest)=operations.withLock{
        if(terminated)return@withLock
        if(!permitted(r)){finishNow("INTERRUPTED",DriverNotice.PERMISSION_REQUIRED);return@withLock}
        try{
            val initial=withContext(Dispatchers.IO){synchronized(DriverRuntime.lock){
                if(!permitted(r))return@synchronized null
                val store=GpsStore.get(this@LocationForegroundService)
                val old=store.session()
                // Recover a stale tracking flag from an earlier process, never start it automatically.
                if(old?.tracking==true)store.terminate(old.ownerUid,old.generation,old.sample.tripId,"INTERRUPTED",System.currentTimeMillis())
                if(r.resume)store.resume(r.owner,r.generation) else store.start(r.owner,r.generation,System.currentTimeMillis())
            }}
            if(initial==null||terminated||!permitted(r)){
                session=initial
                finishNow("INTERRUPTED",DriverNotice.INTERRUPTED)
                return@withLock
            }
            session=initial
            accumulator=GpsAccumulator(initial.sample.distanceMeters,if(initial.sample.seq>0)initial.sample.measuredAtMillis else 0)
            DriverRuntime.state.update{it.copy(sharing=true,starting=false,ownerUid=r.owner,generation=r.generation,
                tripId=initial.sample.tripId,lastSample=initial.sample.takeIf{a->a.seq>0},gpsAvailable=DriverTracker.gpsEnabled(this),
                notice=if(DriverTracker.gpsEnabled(this))DriverNotice.WAITING_FIX else DriverNotice.GPS_UNAVAILABLE)}
            // Cached GPS fixes from before consent/resume must not cross the trip boundary.
            consentElapsed=SystemClock.elapsedRealtime()
            register()
            watchdog=scope.launch{
                while(isActive && !terminated){
                    delay(30_000)
                    if(!permitted(r)){
                        val disconnected=!GpsGateway.canTrack(r.owner,r.generation)
                        finishNow("REVOKED",if(disconnected)DriverNotice.UNPAIRED else DriverNotice.PERMISSION_REQUIRED)
                        break
                    }
                    val available=DriverTracker.gpsEnabled(this@LocationForegroundService)
                    val notice=if(!available)DriverNotice.GPS_UNAVAILABLE else
                        if(accumulator.latest()==null || SystemClock.elapsedRealtime()-accumulator.latest()!!.fix.elapsedMillis>GpsAccumulator.MAX_FIX_AGE_MS)
                            DriverNotice.WAITING_FIX else DriverNotice.SHARING
                    DriverRuntime.state.update{if(it.sharing)it.copy(gpsAvailable=available,notice=notice)else it}
                    refreshNotification(notice)
                }
            }
        }catch(_:Exception){finishNow("INTERRUPTED",DriverNotice.ERROR)}
    }
    @SuppressLint("MissingPermission")
    private fun register(){
        if(registered || !DriverTracker.fineGranted(this))return
        // Frequent local detection catches resumed driving without waiting 5 min.
        // Stationary network updates are still limited to every 5 min.
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,GpsAccumulator.MOVING_MS,0f,this,Looper.getMainLooper())
        registered=true
    }
    private fun unregister(){
        if(registered){runCatching{lm.removeUpdates(this)};registered=false}
    }
    @Suppress("DEPRECATION")
    override fun onLocationChanged(location:Location){
        val r=start?:return
        if(terminated || !DriverRuntime.state.value.sharing || !permitted(r)){
            if(!terminated && DriverRuntime.request===r)finishNow("REVOKED",DriverNotice.PERMISSION_REQUIRED)
            return
        }
        // Never forward mock locations or substitute location/current time values.
        if(if(Build.VERSION.SDK_INT>=31)location.isMock else location.isFromMockProvider)return
        if(!location.hasAccuracy() || location.elapsedRealtimeNanos/1_000_000L<=consentElapsed)return
        val fix=Fix(location.elapsedRealtimeNanos/1_000_000L,location.time,location.latitude,location.longitude,
            location.accuracy.toDouble(),location.speed.toDouble().takeIf{location.hasSpeed()},
            location.speedAccuracyMetersPerSecond.toDouble().takeIf{location.hasSpeedAccuracy()})
        scope.launch{
            operations.withLock{
                if(terminated || !DriverRuntime.state.value.sharing || !permitted(r))return@withLock
                val a=accumulator.accept(fix,System.currentTimeMillis(),SystemClock.elapsedRealtime())?:return@withLock
                if(!a.due){
                    DriverRuntime.state.update{if(it.sharing)it.copy(gpsAvailable=true,notice=DriverNotice.SHARING)else it}
                    return@withLock
                }
                val current=session?:return@withLock
                try{
                    val sample=withContext(Dispatchers.IO){synchronized(DriverRuntime.lock){
                        // Stop/revoke command invalidates the consent token before disk insertion.
                        if(!permitted(r) || !DriverRuntime.state.value.sharing)return@synchronized null
                        GpsStore.get(this@LocationForegroundService).append(r.owner,r.generation,current.sample.tripId,a,System.currentTimeMillis())
                    }}
                    if(sample!=null){
                        accumulator.markEmitted(a)
                        withContext(Dispatchers.IO){DriverRuntime.refreshCounts(this@LocationForegroundService);GpsUploadWorker.schedule(this@LocationForegroundService)}
                        DriverRuntime.state.update{if(it.sharing)it.copy(lastSample=sample,gpsAvailable=true,notice=DriverNotice.SHARING)else it}
                        if(!terminated)refreshNotification(DriverNotice.SHARING)
                    }
                }catch(_:Exception){finishNow("INTERRUPTED",DriverNotice.ERROR)}
            }
        }
    }
    override fun onProviderEnabled(provider:String){
        if(!terminated&&provider==LocationManager.GPS_PROVIDER){
            DriverRuntime.state.update{if(it.sharing)it.copy(gpsAvailable=true,notice=DriverNotice.WAITING_FIX)else it}
            refreshNotification(DriverNotice.WAITING_FIX)
        }
    }
    override fun onProviderDisabled(provider:String){
        if(!terminated&&provider==LocationManager.GPS_PROVIDER){
            DriverRuntime.state.update{if(it.sharing)it.copy(gpsAvailable=false,notice=DriverNotice.GPS_UNAVAILABLE)else it}
            refreshNotification(DriverNotice.GPS_UNAVAILABLE)
        }
    }
    @Deprecated("Old Android callback")
    override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}

    private fun finishNow(reason:String,notice:DriverNotice){
        if(terminated)return
        terminated=true
        DriverRuntime.request=null
        DriverRuntime.stopping=true
        DriverRuntime.state.update{it.copy(sharing=false,starting=false,notice=notice)}
        unregister()
        watchdog?.cancel()
        scope.launch{
            try{
                operations.withLock{
                    val r=start
                    if(r!=null)withContext(Dispatchers.IO){synchronized(DriverRuntime.lock){
                        val store=GpsStore.get(this@LocationForegroundService)
                        val current=session?:store.session()?.takeIf{r.resume && it.ownerUid==r.owner && it.generation==r.generation}
                        if(current!=null){
                            val stopReason=if(DriverRuntime.withheld(this@LocationForegroundService,r.owner,r.generation))"REVOKED" else reason
                            val terminal=store.terminate(r.owner,r.generation,current.sample.tripId,stopReason,System.currentTimeMillis(),accumulator.latest())
                            if(notice==DriverNotice.UNPAIRED)store.forget(r.owner,r.generation,System.currentTimeMillis())
                            val saved=if(notice==DriverNotice.UNPAIRED)store.session()?.sample else terminal?:store.session()?.sample
                            DriverRuntime.state.update{it.copy(lastSample=saved?.takeIf{a->a.seq>0},tripId=current.sample.tripId,
                                notice=if(stopReason=="REVOKED"&&notice!=DriverNotice.UNPAIRED&&notice!=DriverNotice.PERMISSION_REQUIRED)DriverNotice.REVOKED else notice)}
                        }
                        DriverRuntime.refreshCounts(this@LocationForegroundService)
                        GpsUploadWorker.schedule(this@LocationForegroundService)
                    }}
                }
            }catch(_:Exception){DriverRuntime.state.update{it.copy(notice=DriverNotice.ERROR)}}
            finally{
                foreground=false
                stopForeground(STOP_FOREGROUND_REMOVE)
                DriverRuntime.serviceRunning=false
                DriverRuntime.stopping=false
                stopSelf()
            }
        }
    }
    private fun refreshNotification(notice:DriverNotice){
        if(!foreground || terminated || lastNotificationNotice==notice)return
        runCatching{getSystemService(android.app.NotificationManager::class.java).notify(DriverTracker.NOTIF_ID,notification(notice))}
            .onSuccess{lastNotificationNotice=notice}
    }
    private fun notification(notice:DriverNotice):Notification {
        val ru=DriverStore(this).russian()
        val title=if(ru)"GPS рейса включён" else "Saparyň GPS-i açyk"
        val body=when(notice){
            DriverNotice.GPS_UNAVAILABLE->if(ru)"GPS недоступен. Координаты не получены." else "GPS elýeterli däl. Ýerleşiş alınmady."
            DriverNotice.SHARING->if(ru)"Передача только в текущем рейсе." else "Diňe şu saparyň ýerleşişi paýlaşylýar."
            else->if(ru)"Ожидание достоверной позиции." else "Ygtybarly ýerleşişe garaşylýar."
        }
        val open=PendingIntent.getActivity(this,710,Intent(this,MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(this,711,Intent(this,LocationForegroundService::class.java).setAction(PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this,DriverTracker.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle(title).setContentText(body)
            .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open).addAction(0,if(ru)"Выключить GPS" else "GPS öçür",stop).build()
    }
    override fun onDestroy(){
        unregister()
        watchdog?.cancel()
        val interrupted=!terminated
        DriverRuntime.request=null
        DriverRuntime.serviceRunning=false
        DriverRuntime.stopping=false
        if(interrupted){
            // Do not restart after process/service termination. Durable session recovery writes a terminal state.
            val app=applicationContext
            val current=session
            DriverRuntime.state.update{it.copy(sharing=false,starting=false,notice=DriverNotice.INTERRUPTED)}
            if(current!=null)DriverRuntime.scope.launch{runCatching{
                synchronized(DriverRuntime.lock){
                    val store=GpsStore.get(app)
                    val reason=if(DriverRuntime.withheld(app,current.ownerUid,current.generation))"REVOKED" else "INTERRUPTED"
                    val terminal=store.terminate(current.ownerUid,current.generation,current.sample.tripId,reason,System.currentTimeMillis())
                    DriverRuntime.state.update{if(!it.sharing&&!it.starting)it.copy(lastSample=terminal?:it.lastSample,notice=DriverNotice.INTERRUPTED)else it}
                    DriverRuntime.refreshCounts(app)
                    GpsUploadWorker.schedule(app)
                }
            }}
        }
        scope.cancel()
        super.onDestroy()
    }
}
