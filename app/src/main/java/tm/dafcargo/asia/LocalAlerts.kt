package tm.dafcargo.asia

import androidx.core.content.edit
import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/** Compatibility only. Cancel old scheduled jobs without touching the original database. */
class LocalAlerts(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result = Result.success()
    companion object {
        fun disable(context:Context) {
            val state=context.getSharedPreferences("retired_jobs",Context.MODE_PRIVATE)
            if(state.getBoolean("cancelled",false))return
            val work=WorkManager.getInstance(context)
            work.cancelUniqueWork("cargo_local_check")
            work.cancelUniqueWork("cargo_local_housekeeping")
            context.getSystemService(NotificationManager::class.java).cancel(100)
            state.edit { putBoolean("cancelled",true) }
        }
    }
}
