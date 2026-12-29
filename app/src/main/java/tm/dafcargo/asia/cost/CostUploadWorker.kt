package tm.dafcargo.asia.cost

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tm.dafcargo.asia.gps.PublishResult
import tm.dafcargo.asia.gps.ui.CargoApplication
import java.util.concurrent.TimeUnit

/** Only explicitly enqueued company cost calculations, same pair generation; not cloud access to local drafts. */
class CostUploadWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        lock.withLock{
            val store=CostStore.get(applicationContext)
            val cloud=(applicationContext as CargoApplication).gpsCloud
            repeat(16){
                val pending=store.next()?:return@withLock Result.success().also{stopBackup(applicationContext)}
                if(isStopped)return@withLock Result.retry()
                if(!cloud.configured)return@withLock Result.retry()
                if(!cloud.canTrack(pending.ownerUid,pending.share.generation)){
                    store.mark(pending.share.id,"REJECTED");return@repeat
                }
                when(cloud.publishCost(pending.ownerUid,pending.share.generation,pending.share)){
                    PublishResult.SENT->store.mark(pending.share.id,"SENT")
                    PublishResult.UNPAIRED->store.mark(pending.share.id,"REJECTED")
                    PublishResult.RETRY->return@withLock Result.retry()
                }
            }
            if(store.next()!=null)WorkManager.getInstance(applicationContext).enqueueUniqueWork(QUEUE,ExistingWorkPolicy.APPEND_OR_REPLACE,request())
            else stopBackup(applicationContext)
            Result.success()
        }
    }
    companion object{
        private val lock=Mutex()
        private const val QUEUE="cargo_cost_upload"
        private const val BACKUP="cargo_cost_backup"
        private val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        private fun request()=OneTimeWorkRequestBuilder<CostUploadWorker>().setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
        fun schedule(context:Context){
            val w=WorkManager.getInstance(context)
            w.enqueueUniqueWork(QUEUE,ExistingWorkPolicy.KEEP,request())
            w.enqueueUniquePeriodicWork(BACKUP,ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CostUploadWorker>(15,TimeUnit.MINUTES).setConstraints(constraints).build())
        }
        fun onNetworkRestored(context:Context){
            if(CostStore.get(context).next()!=null){
                schedule(context)
                WorkManager.getInstance(context).enqueueUniqueWork("cargo_cost_reconnect",ExistingWorkPolicy.KEEP,request())
            }
        }
        private fun stopBackup(context:Context){WorkManager.getInstance(context).cancelUniqueWork(BACKUP)}
    }
}
