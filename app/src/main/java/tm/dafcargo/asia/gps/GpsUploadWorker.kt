package tm.dafcargo.asia.gps

import android.content.Context
import android.content.Intent
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * A network-constrained FIFO sender only; never reads location.
 * Pending measurements retain the exact owner UID + pairing generation from capture.
 */
class GpsUploadWorker(context:Context,parameters:WorkerParameters):CoroutineWorker(context,parameters){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        uploadLock.withLock{
            DriverRuntime.recover(applicationContext)
            val store=GpsStore.get(applicationContext)
            // Empty queues need no transport or recurring network jobs.
            if(store.counts().pending==0){stopBackupIfIdle(applicationContext);return@withLock Result.success()}
            val transport=GpsGateway.transport?:return@withLock Result.retry()
            repeat(MAX_PER_RUN){
                if(isStopped)return@withLock Result.retry()
                val item=try{store.next(System.currentTimeMillis())}catch(_:Exception){return@withLock Result.retry()}
                    ?:run{DriverRuntime.refreshCounts(applicationContext);stopBackupIfIdle(applicationContext);return@withLock Result.success()}
                // Explicit revocation's durable marker prevents queued position transmission.
                if(DriverRuntime.withheld(applicationContext,item.ownerUid,item.generation) && item.sample.terminalReason!="REVOKED"){
                    store.discardLocations(item.ownerUid,item.generation)
                    return@repeat
                }
                // Provider revalidates auth/role/generation, including after app process death.
                val result=try{transport.publish(item.ownerUid,item.generation,item.sample)}
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){PublishResult.RETRY}
                when(result){
                    PublishResult.SENT->store.remove(item.id)
                    PublishResult.RETRY->{DriverRuntime.refreshCounts(applicationContext);return@withLock Result.retry()}
                    PublishResult.UNPAIRED-> {
                        DriverRuntime.withhold(applicationContext,item.ownerUid,item.generation)
                        synchronized(DriverRuntime.lock){
                            store.forget(item.ownerUid,item.generation,System.currentTimeMillis())
                            val s=DriverRuntime.state.value
                            if(s.ownerUid==item.ownerUid && s.generation==item.generation){
                                DriverRuntime.request=null
                                DriverRuntime.state.update{it.copy(sharing=false,starting=false,lastSample=null,notice=DriverNotice.UNPAIRED)}
                                applicationContext.stopService(Intent(applicationContext,LocationForegroundService::class.java))
                            }
                        }
                    }
                }
            }
            DriverRuntime.refreshCounts(applicationContext)
            if(store.counts().pending>0){
                // Successful bounded batch: queue a successor without exponential failure backoff.
                WorkManager.getInstance(applicationContext).enqueueUniqueWork(UNIQUE,ExistingWorkPolicy.APPEND_OR_REPLACE,newRequest())
            }else stopBackupIfIdle(applicationContext)
            Result.success()
        }
    }
    companion object {
        private val uploadLock=Mutex()
        private const val MAX_PER_RUN=128
        private const val UNIQUE="cargo_gps_upload"
        private const val BACKUP="cargo_gps_upload_backup"
        private val network=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        private fun stopBackupIfIdle(context:Context){
            synchronized(DriverRuntime.lock){
                if(DriverRuntime.request==null && !DriverRuntime.serviceRunning && GpsStore.get(context).counts().pending==0)
                    WorkManager.getInstance(context).cancelUniqueWork(BACKUP)
            }
        }
        private fun newRequest()=OneTimeWorkRequestBuilder<GpsUploadWorker>().setConstraints(network)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
        fun onNetworkRestored(context:Context){
            if(GpsStore.get(context).counts().pending>0){
                schedule(context)
                // A fresh default-network change can wake a separate, bounded worker even
                // when the original worker has provider backoff. uploadLock + outbox IDs serialize it.
                WorkManager.getInstance(context).enqueueUniqueWork("cargo_gps_reconnect",ExistingWorkPolicy.KEEP,newRequest())
            }
        }
        fun schedule(context:Context){
            val wm=WorkManager.getInstance(context)
            // KEEP avoids building an ever-growing job chain while offline. Periodic backup covers a race
            // where the uploader reaches an empty queue just as a new insert is committed.
            wm.enqueueUniqueWork(UNIQUE,ExistingWorkPolicy.KEEP,newRequest())
            wm.enqueueUniquePeriodicWork(BACKUP,ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<GpsUploadWorker>(15,TimeUnit.MINUTES).setConstraints(network)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
        }
    }
}
