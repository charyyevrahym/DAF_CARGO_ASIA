package tm.dafcargo.asia.gps

import kotlin.math.*

/** A measured position, or an explicit terminal status. Null means unknown/withheld, never 0-as-fallback. */
data class GpsSample(
    val tripId:String, val seq:Long, val measuredAtMillis:Long, val stateChangedAtMillis:Long,
    val lat:Double?, val lon:Double?, val speedKmh:Double?, val accuracyMeters:Double?,
    val distanceMeters:Double, val stoppedSinceMillis:Long?, val active:Boolean,
    val terminalReason:String?
)
enum class PublishResult { SENT, RETRY, UNPAIRED }
interface GpsTransport {
    /** True only for a locally verified, authenticated driver and exact current pairing generation. */
    fun canTrack(ownerUid:String,generation:String):Boolean
    /** Server must independently authorize the exact pair and generation on every write. */
    suspend fun publish(ownerUid:String,generation:String,sample:GpsSample):PublishResult
}
object GpsGateway {
    @Volatile internal var transport:GpsTransport?=null
        private set
    fun install(transport:GpsTransport?) { this.transport=transport }
    fun canTrack(ownerUid:String,generation:String):Boolean =
        runCatching { transport?.canTrack(ownerUid,generation)==true }.getOrDefault(false)
}

enum class DriverNotice { IDLE, STARTING, WAITING_FIX, SHARING, GPS_UNAVAILABLE, PAUSED, FINISHED, REVOKED, INTERRUPTED, UNPAIRED, PERMISSION_REQUIRED, ERROR }
data class DriverStatus(
    val sharing:Boolean=false, val starting:Boolean=false, val ownerUid:String?=null, val generation:String?=null,
    val tripId:String?=null, val lastSample:GpsSample?=null, val pendingCount:Int=0,
    val droppedCount:Int=0, val gpsAvailable:Boolean=false, val notice:DriverNotice=DriverNotice.IDLE, val initialized:Boolean=false
)
data class DriverPrerequisites(val fineLocationGranted:Boolean,val notificationsAllowed:Boolean,val gpsEnabled:Boolean,val transportReady:Boolean)
internal data class Fix(val elapsedMillis:Long,val measuredAtMillis:Long,val lat:Double,val lon:Double,
                        val accuracy:Double,val speedMps:Double?,val speedAccuracyMps:Double?)
internal enum class Motion { MOVING, STILL, UNKNOWN }
internal data class Accumulated(
    val fix:Fix, val speedKmh:Double?, val distanceMeters:Double, val stoppedSinceMillis:Long?, val motion:Motion, val due:Boolean
)

/**
 * The 30s interval is used to detect movement continuously. Uploads are 30s while moving/unknown,
 * 5min when reliably stationary. Motion transitions are published immediately.
 * Distance is conservative: no jump, GPS jitter or unsampled gap is counted as actual road distance.
 */
internal class GpsAccumulator(initialDistance:Double=0.0, private val minimumMeasuredAt:Long=0) {
    companion object {
        const val MOVING_MS=30_000L
        const val STILL_MS=300_000L
        const val MAX_FIX_AGE_MS=120_000L
        const val MAX_GAP_MS=120_000L
        const val MAX_ACCURACY=100.0
        const val MAX_SPEED_MPS=70.0
        const val STILL_SPEED_MPS=0.8
        const val MOVING_SPEED_MPS=1.5
        const val MAX_DISTANCE=1_000_000_000.0
    }
    private var previous:Fix?=null
    private var distanceAnchor:Fix?=null
    private var distance=initialDistance.coerceIn(0.0,MAX_DISTANCE)
    private var stillCandidateElapsed:Long?=null
    private var lastEmissionElapsed:Long?=null
    private var lastEmissionMotion:Motion?=null
    private var latest:Accumulated?=null
    fun latest():Accumulated?=latest

    fun accept(fix:Fix, nowWallMillis:Long, nowElapsedMillis:Long):Accumulated? {
        if (!fix.lat.isFinite() || !fix.lon.isFinite() || fix.lat !in -90.0..90.0 || fix.lon !in -180.0..180.0 ||
            !fix.accuracy.isFinite() || fix.accuracy !in 0.1..MAX_ACCURACY ||
            fix.measuredAtMillis<=minimumMeasuredAt || fix.elapsedMillis<=0 ||
            fix.measuredAtMillis > nowWallMillis + 5_000 || nowWallMillis-fix.measuredAtMillis > MAX_FIX_AGE_MS ||
            fix.elapsedMillis > nowElapsedMillis + 1_000 || nowElapsedMillis-fix.elapsedMillis > MAX_FIX_AGE_MS) return null
        val prev=previous
        if(prev!=null && (fix.elapsedMillis<=prev.elapsedMillis || fix.measuredAtMillis<=prev.measuredAtMillis)) return null
        val dt=prev?.let{fix.elapsedMillis-it.elapsedMillis}?:0
        val continuous=prev!=null && dt in 1..MAX_GAP_MS
        val displacement=if(continuous) haversine(prev!!.lat,prev.lon,fix.lat,fix.lon) else 0.0
        val uncertainty=if(continuous) max(5.0,hypot(prev!!.accuracy,fix.accuracy)) else fix.accuracy
        // Reject obviously bad position jumps rather than adding them or claiming movement.
        if(continuous && displacement > MAX_SPEED_MPS*(dt/1000.0)+uncertainty*2) return null
        val measuredSpeed=fix.speedMps?.takeIf{it.isFinite() && it in 0.0..MAX_SPEED_MPS &&
                (fix.speedAccuracyMps==null || (fix.speedAccuracyMps.isFinite() && fix.speedAccuracyMps in 0.0..3.0))}
        // A plausible displacement over two accurate fixes can estimate average speed when
        // the receiver doesn't supply usable instantaneous speed. Never infer zero from missing data.
        val displaced=continuous && displacement>uncertainty
        val estimatedSpeed=if(measuredSpeed==null && displaced && dt in 5_000L..60_000L &&
            prev!!.accuracy<=25.0 && fix.accuracy<=25.0)
            (displacement/(dt/1000.0)).takeIf{it in MOVING_SPEED_MPS..MAX_SPEED_MPS} else null
        val speed=measuredSpeed?:estimatedSpeed
        val reliablySlow=measuredSpeed!=null && measuredSpeed<=STILL_SPEED_MPS &&
                fix.accuracy<=50.0 && (fix.speedAccuracyMps==null || fix.speedAccuracyMps<=1.5)
        // Keep a distance anchor through sub-accuracy steps so a slowly creeping truck is
        // not permanently credited with zero distance. Reset it on a gap or confirmed stop.
        if(!continuous)distanceAnchor=fix
        val anchor=distanceAnchor?:fix
        val anchorDt=fix.elapsedMillis-anchor.elapsedMillis
        val anchorDistance=haversine(anchor.lat,anchor.lon,fix.lat,fix.lon)
        val anchorUncertainty=max(5.0,hypot(anchor.accuracy,fix.accuracy))
        val anchorMoved=anchorDt in 1..MAX_GAP_MS && anchorDistance>anchorUncertainty &&
            anchorDistance<=MAX_SPEED_MPS*(anchorDt/1000.0)+2*anchorUncertainty
        // A verified near-zero speed dominates marginal positional jitter.
        val positionMovement=displaced && (!reliablySlow || displacement>2*uncertainty)
        val cumulativeMovement=anchorMoved && !reliablySlow
        val motion=when {
            positionMovement || cumulativeMovement || (speed!=null && speed>=MOVING_SPEED_MPS) -> {stillCandidateElapsed=null; Motion.MOVING}
            reliablySlow && continuous -> {
                if(stillCandidateElapsed==null) {
                    stillCandidateElapsed=fix.elapsedMillis
                    Motion.UNKNOWN
                } else Motion.STILL
            }
            else -> {
                stillCandidateElapsed=if(reliablySlow)fix.elapsedMillis else null
                Motion.UNKNOWN
            }
        }
        if(!continuous)stillCandidateElapsed=if(reliablySlow)fix.elapsedMillis else null
        if(continuous && anchorMoved && motion==Motion.MOVING) {
            distance=min(MAX_DISTANCE,distance+anchorDistance)
            distanceAnchor=fix
        } else if(motion==Motion.STILL || anchorDt>MAX_GAP_MS || !continuous) distanceAnchor=fix
        // Elapsed realtime avoids inflating stopped duration after a wall-clock correction.
        val stopped=if(motion==Motion.STILL)stillCandidateElapsed?.let{
            (fix.measuredAtMillis-(fix.elapsedMillis-it)).coerceAtLeast(0)
        } else null
        val interval=if(motion==Motion.STILL)STILL_MS else MOVING_MS
        val due=lastEmissionElapsed==null || lastEmissionMotion!=motion ||
                fix.elapsedMillis-(lastEmissionElapsed?:0)>=interval
        previous=fix
        return Accumulated(fix,speed?.times(3.6),distance,stopped,motion,due).also{latest=it}
    }
    fun markEmitted(a:Accumulated) {
        lastEmissionElapsed=a.fix.elapsedMillis
        lastEmissionMotion=a.motion
    }
    private fun haversine(a:Double,b:Double,c:Double,d:Double):Double {
        val p=Math.toRadians(c-a);val q=Math.toRadians(d-b)
        val h=sin(p/2).pow(2)+cos(Math.toRadians(a))*cos(Math.toRadians(c))*sin(q/2).pow(2)
        return 2*6_371_000.0*asin(sqrt(h.coerceIn(0.0,1.0)))
    }
}
