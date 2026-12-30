package tm.dafcargo.asia.chat

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Explicit foreground, single fix only. Does not start a trip or publish anything. */
@SuppressLint("MissingPermission")
internal suspend fun currentChatPoint(context:Context):Pair<Double,Double>? {
    if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null
    val lm=context.getSystemService(LocationManager::class.java)
    if(!runCatching{lm.isProviderEnabled(LocationManager.GPS_PROVIDER)}.getOrDefault(false))return null
    return withTimeoutOrNull(25_000L){
        suspendCancellableCoroutine{continuation->
            val cancel=CancellationSignal()
            continuation.invokeOnCancellation{cancel.cancel()}
            try {
                LocationManagerCompat.getCurrentLocation(lm,LocationManager.GPS_PROVIDER,cancel,
                    ContextCompat.getMainExecutor(context)){fix->
                    val point=fix?.takeIf{!LocationCompat.isMock(it)&&it.hasAccuracy()&&it.accuracy in 0.1f..100f&&
                        SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos in 0L..30_000_000_000L&&
                        ChatLimits.validCoordinate(it.latitude,it.longitude)}?.let{it.latitude to it.longitude}
                    if(continuation.isActive)continuation.resume(point)
                }
            }catch(_:Exception){if(continuation.isActive)continuation.resume(null)}
        }
    }
}
