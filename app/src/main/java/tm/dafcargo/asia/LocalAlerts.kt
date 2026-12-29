package tm.dafcargo.asia

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LocalAlerts(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result = alertMutex.withLock {
        val dao=CargoDb.get(applicationContext).freight()
        val date=today()
        dao.purge(date.toString())
        val watch=dao.watch()?:return@withLock Result.success()
        dao.clearOldAlerts(watch.createdAt)
        if(!watch.enabled || !watch.filter().valid()) return@withLock Result.success()
        if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(applicationContext,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return@withLock Result.success()
        val manager=applicationContext.getSystemService(NotificationManager::class.java)
        if(!manager.areNotificationsEnabled()) return@withLock Result.success()
        val channel=NotificationChannel(CHANNEL,"DAF CARGO ASIA",NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
        if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE) return@withLock Result.success()
        val sent=dao.alerted(watch.createdAt).toHashSet()
        val matches=dao.since(watch.createdAt).filter{it.id !in sent && it.domain().eligible(watch.filter(),date)}
        if(matches.isEmpty())return@withLock Result.success()
        // Check the route did not change during the read; the process-wide mutex prevents concurrent periodic and immediate notifications.
        val current=dao.watch()
        if(current?.enabled!=true || current.createdAt!=watch.createdAt)return@withLock Result.success()
        val ru=DriverStore(applicationContext).russian()
        val intent=PendingIntent.getActivity(applicationContext,0,Intent(applicationContext,MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note=NotificationCompat.Builder(applicationContext,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if(ru) "Новые записи по маршруту" else "Ugura laýyk täze ýazgy")
            .setContentText(if(ru) "Локальных записей: ${matches.size}. Не онлайн-поиск." else "Ýerli ýazgy: ${matches.size}. Bu internet gözlegi däl.")
            .setContentIntent(intent).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        dao.markAlerted(matches.map { Alerted(watch.createdAt,it.id) })
        manager.notify(100,note)
        return@withLock Result.success()
    }
    companion object {
        const val CHANNEL="local_route_matches"
        private val alertMutex=Mutex()
        private const val PERIODIC="cargo_local_housekeeping"
        fun schedule(context:Context) {
            val request=PeriodicWorkRequestBuilder<LocalAlerts>(30,TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.KEEP,request)
        }
        fun check(context:Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("cargo_local_check",ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<LocalAlerts>().build())
        }
        fun disable(context:Context) {
            WorkManager.getInstance(context).cancelUniqueWork("cargo_local_check")
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            context.getSystemService(NotificationManager::class.java).cancel(100)
        }
    }
}
