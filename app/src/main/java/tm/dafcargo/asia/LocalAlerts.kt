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
    // Old WorkManager jobs from Code7 must finish without reading or deleting legacy data.
    override suspend fun doWork():Result = Result.success()
    companion object {
        const val CHANNEL="local_route_matches"
        private val alertMutex=Mutex()
        private const val PERIODIC="cargo_local_housekeeping"
        fun schedule(context:Context) { disable(context) }
        fun check(context:Context) { disable(context) }
        fun disable(context:Context) {
            WorkManager.getInstance(context).cancelUniqueWork("cargo_local_check")
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            context.getSystemService(NotificationManager::class.java).cancel(100)
        }
    }
}
