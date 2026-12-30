package tm.dafcargo.asia.gps.cloud

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import tm.dafcargo.asia.gps.GpsSample
import tm.dafcargo.asia.gps.GpsTransport
import tm.dafcargo.asia.gps.PublishResult

data class PairCode(val secret: String, val ownerUid: String, val expiresAtMillis: Long)
data class PairLink(val ownerUid: String, val driverUid: String, val generation: String)
data class CloudGpsSample(
    val ownerUid: String,
    val driverUid: String,
    val generation: String,
    val tripId: String,
    val seq: Long,
    val measuredAtMillis: Long,
    val stateChangedAtMillis: Long,
    val lat: Double?,
    val lon: Double?,
    val speedKmh: Double?,
    val accuracyMeters: Double?,
    val distanceMeters: Double,
    val stoppedSinceMillis: Long?,
    val active: Boolean,
    val terminalReason: String?,
    val receivedAtMillis: Long?,
)
/** Only user-selected, explicitly authorized cost records enter the cloud outbox. */
data class CostShare(
    val id: String,
    val generation: String,
    val tripId: String?,
    val savedAtMillis: Long,
    val distanceKm: String,
    val consumption: String,
    val fuelPrice: String,
    val roadCosts: String,
    val gross: String?,
    val currency: String,
)
data class CloudCostShare(val share: CostShare, val receivedAtMillis: Long?)

data class OwnerGpsState(
    val pair: PairLink? = null,
    val sample: CloudGpsSample? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val cost: CloudCostShare? = null,
    val costFromCache: Boolean = true,
    val costError: String? = null,
    val pairFromCache:Boolean = true,
)

/** Only the dedicated Firebase project administrator can enroll the one owner UID.
 * Anonymous Firebase Auth is a per-installation technical identity, not proof of employment.
 * No cloud operations occur until the company supplies its own Firebase project configuration.
 */
class FirebaseGpsCloud(context: Context) : GpsTransport {
    private val appContext = context.applicationContext
    private val firebaseApp: FirebaseApp? = runCatching {
        FirebaseApp.getApps(appContext).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(appContext)
    }.getOrNull()
    private val auth: FirebaseAuth? = firebaseApp?.let { runCatching { FirebaseAuth.getInstance(it) }.getOrNull() }
    private val db: FirebaseFirestore? = firebaseApp?.let { runCatching { configureMemoryCache(it) }.getOrNull() }
    private val prefs = appContext.getSharedPreferences("gps_pair_binding_v1", Context.MODE_PRIVATE)

    val configured: Boolean get() = auth != null && db != null
    val currentUid: String? get() = auth?.currentUser?.uid

    private fun database(): FirebaseFirestore = checkNotNull(db) { "FIREBASE_NOT_CONFIGURED" }
    private fun pairRef(ownerUid: String) = database().collection("gpsPairs").document(validUid(ownerUid))
    private fun codeRef(hash: String) = database().collection("gpsPairCodes").document(hash)
    private fun requireSignedIn(): String = checkNotNull(currentUid) { "SIGN_IN_REQUIRED" }

    /** Explicitly invoked only when entering GPS setup; no account UI/password. */
    suspend fun signIn(): String = authMutex.withLock {
        val a = checkNotNull(auth) { "FIREBASE_NOT_CONFIGURED" }
        a.currentUser?.uid ?: withTimeout(NETWORK_TIMEOUT_MS) {
            checkNotNull(a.signInAnonymously().await().user?.uid) { "SIGN_IN_FAILED" }
        }
    }

    /** Server read, never treating a cached/admin-missing record as permission. */
    suspend fun isOwnerAuthorized(): Boolean {
        val uid = requireSignedIn()
        return try {
            val snap = withTimeout(NETWORK_TIMEOUT_MS) {
                database().collection("gpsControl").document("owner").get(Source.SERVER).await()
            }
            snap.exists() && snap.getString("ownerUid") == uid
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false else throw e
        }
    }

    /** The raw 128-bit invitation is returned once and never stored by this class. */
    suspend fun createOwnerCode(): PairCode {
        val ownerUid = requireSignedIn()
        check(isOwnerAuthorized()) { "OWNER_NOT_PROVISIONED" }
        val secret = PairingSecrets.newSecret()
        val generation = PairingSecrets.hashCode(secret)
        val expiryMillis = System.currentTimeMillis() + PairingSecrets.VALID_MS
        val expiry = Timestamp(Date(expiryMillis))
        val pair = pairRef(ownerUid)
        val invitation = codeRef(generation)
        withTimeout(NETWORK_TIMEOUT_MS) {
            database().runTransaction { tx ->
                val prior = tx.get(pair)
                check(!prior.exists() || prior.getString("driverUid").orEmpty().isEmpty()) {
                    "DRIVER_ALREADY_PAIRED"
                }
                val priorGeneration = prior.getString("generation")
                val previousCode = priorGeneration?.takeIf(PairingSecrets::isHash)?.let(::codeRef)
                val oldCodeExists = previousCode?.let { tx.get(it).exists() } == true
                // Rules require the code and pair to agree in this same atomic transaction.
                tx.set(pair, mapOf(
                    "ownerUid" to ownerUid,
                    "driverUid" to "",
                    "generation" to generation,
                    "expiresAt" to expiry,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ))
                tx.set(invitation, mapOf(
                    "ownerUid" to ownerUid,
                    "generation" to generation,
                    "expiresAt" to expiry,
                    "consumedBy" to "",
                    "consumedAt" to null,
                    "createdAt" to FieldValue.serverTimestamp(),
                ))
                if (oldCodeExists && previousCode != null && priorGeneration != generation) {
                    tx.delete(previousCode)
                }
                Unit
            }.await()
        }
        return PairCode(secret, ownerUid, expiryMillis)
    }

    /** Driver starts tracking only after this server-confirmed atomic claim succeeds. */
    suspend fun claimCode(secret: String): PairLink {
        val driverUid = requireSignedIn()
        val normalized = PairingSecrets.normalize(secret)
        require(PairingSecrets.isSecret(normalized)) { "INVALID_CODE" }
        val generation = PairingSecrets.hashCode(normalized)
        val invitationRef = codeRef(generation)
        val invitation = withTimeout(NETWORK_TIMEOUT_MS) { invitationRef.get(Source.SERVER).await() }
        val ownerUid = invitation.getString("ownerUid") ?: error("INVALID_CODE")
        check(ownerUid != driverUid) { "OWNER_CANNOT_BE_DRIVER" }
        check(invitation.getString("generation") == generation) { "INVALID_CODE" }
        // A previous claim may have committed while the network acknowledgement was lost.
        // The same authenticated driver may recover its EXISTING server pair, never re-use
        // the code to replace a different pairing.
        if (invitation.getString("consumedBy") == driverUid) {
            val existing = checkNotNull(refreshDriver(ownerUid)) { "PAIR_NOT_CONFIRMED" }
            check(existing.generation == generation && existing.driverUid == driverUid) { "PAIR_CHANGED" }
            return existing
        }
        check(invitation.getString("consumedBy") == "" &&
            (invitation.getTimestamp("expiresAt")?.toDate()?.time ?: 0L) > System.currentTimeMillis()) {
            "INVALID_OR_EXPIRED_CODE"
        }
        val pair = pairRef(ownerUid)
        withTimeout(NETWORK_TIMEOUT_MS) {
            database().batch().apply {
                update(pair, mapOf(
                    "driverUid" to driverUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ))
                update(invitationRef, mapOf(
                    "consumedBy" to driverUid,
                    "consumedAt" to FieldValue.serverTimestamp(),
                ))
            }.commit().await()
        }
        // Never start based on a client-pending Firestore write.
        val link = checkNotNull(refreshDriver(ownerUid)) { "PAIR_NOT_CONFIRMED" }
        check(link.generation == generation && link.driverUid == driverUid) { "PAIR_NOT_CONFIRMED" }
        return link
    }

    /** Owner reads only its own pair. Empty driver UID represents an unclaimed code. */
    suspend fun ownPair(): PairLink? {
        val ownerUid = requireSignedIn()
        val snap = withTimeout(NETWORK_TIMEOUT_MS) { pairRef(ownerUid).get(Source.SERVER).await() }
        return linkOf(snap, ownerUid)
    }

    /** Locally remembers only the last SERVER-confirmed pairing identity, never the invitation
     * or coordinates. A network failure leaves a prior binding for consented offline trips;
     * a server denial clears it. All writes are re-authorized by rules.
     */
    suspend fun refreshDriver(ownerUid: String): PairLink? {
        val uid = requireSignedIn()
        return try {
            val snap = withTimeout(NETWORK_TIMEOUT_MS) { pairRef(ownerUid).get(Source.SERVER).await() }
            val link = linkOf(snap, ownerUid)?.takeIf { it.driverUid == uid && it.ownerUid != uid }
            if (link == null) clearBindingIfMatches(ownerUid) else saveBinding(link)
            link
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                clearBindingIfMatches(ownerUid)
                null
            } else throw e
        }
    }

    fun cachedDriverLink(): PairLink? {
        val uid = currentUid ?: return null
        val ownerUid = prefs.getString("owner", null) ?: return null
        val driverUid = prefs.getString("driver", null) ?: return null
        val generation = prefs.getString("generation", null) ?: return null
        return PairLink(ownerUid, driverUid, generation).takeIf {
            uid == driverUid && ownerUid != uid && PairingSecrets.isHash(generation)
        }
    }

    private fun saveBinding(link: PairLink) {
        prefs.edit().putString("owner", link.ownerUid).putString("driver", link.driverUid)
            .putString("generation", link.generation).commit()
    }

    private fun clearBindingIfMatches(ownerUid: String, generation: String? = null) {
        if (prefs.getString("owner", null) == ownerUid &&
            (generation == null || prefs.getString("generation", null) == generation)) {
            prefs.edit().remove("owner").remove("driver").remove("generation").commit()
        }
    }

    override fun canTrack(ownerUid: String, generation: String): Boolean {
        val link = cachedDriverLink()
        return configured && link != null && link.ownerUid == ownerUid && link.generation == generation
    }

    /** Revoke pair and delete the latest sample atomically. Driver permission is cleared
     * locally immediately; if the network write fails, caller must show unconfirmed revoke.
     */
    suspend fun revoke(ownerUid: String) {
        val uid = requireSignedIn()
        val pair = pairRef(ownerUid)
        val latest = pair.collection("latest").document("location")
        val cost = pair.collection("latest").document("cost")
        if (uid == ownerUid) {
            withTimeout(NETWORK_TIMEOUT_MS) {
                database().runTransaction { tx ->
                    val prior = tx.get(pair)
                    val priorGeneration = prior.getString("generation")
                    val code = priorGeneration?.takeIf(PairingSecrets::isHash)?.let(::codeRef)
                    val codeExists = code?.let { tx.get(it).exists() } == true
                    tx.delete(latest)
                    tx.delete(cost)
                    if (codeExists && code != null) tx.delete(code)
                    if (prior.exists()) tx.delete(pair)
                    Unit
                }.await()
            }
        } else {
            // Bind revocation to the generation visible when the driver explicitly requested it.
            // A delayed/offline revoke must not clear a subsequent pairing of the same UID.
            val expected = checkNotNull(cachedDriverLink()?.takeIf { it.ownerUid == ownerUid }?.generation) { "PAIR_NOT_CONFIRMED" }
            clearBindingIfMatches(ownerUid)
            withTimeout(NETWORK_TIMEOUT_MS) {
                database().runTransaction { tx ->
                    val prior = tx.get(pair)
                    check(prior.getString("driverUid") == uid) { "PAIR_NOT_CONFIRMED" }
                    check(prior.getString("generation") == expected) { "PAIR_CHANGED" }
                    tx.update(pair, mapOf(
                        "driverUid" to "",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ))
                    tx.delete(latest)
                    tx.delete(cost)
                    Unit
                }.await()
            }
        }
    }

    /** One latest location document. SDK cache is memory-only; SQLite is the durable outbox.
     * Firestore ack only => SENT. Rules denial fails closed, not reported as successfully sent.
     */
    override suspend fun publish(ownerUid: String, generation: String, sample: GpsSample): PublishResult {
        if (!canTrack(ownerUid, generation)) return PublishResult.UNPAIRED
        val uid = currentUid ?: return PublishResult.UNPAIRED
        if (!SampleValidation.valid(sample)) {
            clearBindingIfMatches(ownerUid, generation)
            return PublishResult.UNPAIRED
        }
        val data = mapOf(
            "ownerUid" to ownerUid,
            "driverUid" to uid,
            "generation" to generation,
            "tripId" to sample.tripId,
            "seq" to sample.seq,
            "measuredAtMillis" to sample.measuredAtMillis,
            "stateChangedAtMillis" to sample.stateChangedAtMillis,
            "lat" to sample.lat,
            "lon" to sample.lon,
            "speedKmh" to sample.speedKmh,
            "accuracyMeters" to sample.accuracyMeters,
            "distanceMeters" to sample.distanceMeters,
            "stoppedSinceMillis" to sample.stoppedSinceMillis,
            "active" to sample.active,
            "terminalReason" to sample.terminalReason,
            "receivedAt" to FieldValue.serverTimestamp(),
        )
        return try {
            val latest = pairRef(ownerUid).collection("latest").document("location")
            // A transaction (write-only here, no GPS read permission) requires the server
            // and doesn't create a second offline SDK write queue alongside the SQLite outbox.
            withTimeout(NETWORK_TIMEOUT_MS) {
                database().runTransaction { tx ->
                    tx.set(latest, data)
                    Unit
                }.await()
            }
            PublishResult.SENT
        } catch (_: TimeoutCancellationException) {
            PublishResult.RETRY
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT) {
                clearBindingIfMatches(ownerUid, generation)
                PublishResult.UNPAIRED
            } else PublishResult.RETRY
        } catch (_: Exception) {
            PublishResult.RETRY
        }
    }

    /** The caller stores only intentionally shared, explicitly confirmed cost records.
     * No background publication of a draft, no automatic sharing based on GPS.
     * Cost denial never invalidates an otherwise valid location pairing.
     */
    suspend fun publishCost(ownerUid: String, generation: String, cost: CostShare): PublishResult {
        if (!canTrack(ownerUid, generation) || cost.generation != generation || !CostValidation.valid(cost))
            return PublishResult.UNPAIRED
        val uid = currentUid ?: return PublishResult.UNPAIRED
        val data = mapOf(
            "ownerUid" to ownerUid,
            "driverUid" to uid,
            "generation" to generation,
            "id" to cost.id,
            "tripId" to cost.tripId,
            "savedAtMillis" to cost.savedAtMillis,
            "distanceKm" to cost.distanceKm,
            "consumption" to cost.consumption,
            "fuelPrice" to cost.fuelPrice,
            "roadCosts" to cost.roadCosts,
            "gross" to cost.gross,
            "currency" to cost.currency,
            "receivedAt" to FieldValue.serverTimestamp(),
        )
        return try {
            val latestCost = pairRef(ownerUid).collection("latest").document("cost")
            withTimeout(NETWORK_TIMEOUT_MS) {
                database().runTransaction { tx ->
                    tx.set(latestCost, data)
                    Unit
                }.await()
            }
            PublishResult.SENT
        } catch (_: TimeoutCancellationException) {
            PublishResult.RETRY
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT) PublishResult.UNPAIRED
            else PublishResult.RETRY
        } catch (_: Exception) {
            PublishResult.RETRY
        }
    }

    /** Pair and latest-document listeners run only while the UI collects this Flow.
     * Removed/re-paired connections immediately clear the previously displayed sample.
     */
    fun observe(ownerUid: String): Flow<OwnerGpsState> {
        if (!configured) return flowOf(OwnerGpsState(error = "FIREBASE_NOT_CONFIGURED"))
        if (currentUid != ownerUid) return flowOf(OwnerGpsState(error = "OWNER_ONLY"))
        return callbackFlow {
            var latestListener: ListenerRegistration? = null
            var costListener: ListenerRegistration? = null
            var currentPair: PairLink? = null
            var latest: CloudGpsSample? = null
            var currentCost: CloudCostShare? = null
            var pairFromCache = true
            var sampleFromCache = true
            var costFromCache = true
            var gpsErrorCode: String? = null
            var costErrorCode: String? = null
            fun emitState() {
                trySend(OwnerGpsState(currentPair, latest, pairFromCache || sampleFromCache,
                    gpsErrorCode, currentCost, pairFromCache || costFromCache, costErrorCode, pairFromCache))
            }
            fun clearLatest() {
                latestListener?.remove()
                costListener?.remove()
                latestListener = null
                costListener = null
                latest = null
                currentCost = null
                sampleFromCache = true
                costFromCache = true
                gpsErrorCode = null
                costErrorCode = null
            }
            val pair = pairRef(ownerUid)
            val pairListener = pair.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    clearLatest()
                    currentPair = null
                    trySend(OwnerGpsState(error = "PAIR_UNAVAILABLE"))
                    return@addSnapshotListener
                }
                pairFromCache = snapshot?.metadata?.isFromCache != false || snapshot?.metadata?.hasPendingWrites() != false
                val nextPair = snapshot?.let { linkOf(it, ownerUid) }
                if (nextPair == currentPair) {
                    emitState()
                    return@addSnapshotListener
                }
                clearLatest()
                currentPair = nextPair
                emitState()
                if (nextPair != null && nextPair.driverUid.isNotEmpty()) {
                    latestListener = pair.collection("latest").document("location")
                        .addSnapshotListener(MetadataChanges.INCLUDE) gps@{ location, gpsError ->
                            if (currentPair != nextPair) return@gps
                            if (gpsError != null) {
                                latest = null
                                sampleFromCache = true
                                gpsErrorCode = "GPS_UNAVAILABLE"
                            } else {
                                latest = location?.let { sampleOf(it, nextPair) }
                                sampleFromCache = location?.metadata?.isFromCache != false
                                gpsErrorCode = null
                            }
                            emitState()
                        }
                    costListener = pair.collection("latest").document("cost")
                        .addSnapshotListener(MetadataChanges.INCLUDE) costs@{ record, err ->
                            if (currentPair != nextPair) return@costs
                            if (err != null) {
                                currentCost = null
                                costFromCache = true
                                costErrorCode = "COST_UNAVAILABLE"
                            } else {
                                currentCost = record?.let { costOf(it, nextPair) }
                                costFromCache = record?.metadata?.isFromCache != false
                                costErrorCode = null
                            }
                            emitState()
                        }
                }
            }
            awaitClose {
                pairListener.remove()
                clearLatest()
                currentPair = null
            }
        }
    }

    private fun linkOf(snap: DocumentSnapshot, expectedOwner: String): PairLink? {
        if (!snap.exists() || snap.metadata.hasPendingWrites()) return null
        val owner = snap.getString("ownerUid") ?: return null
        val driver = snap.getString("driverUid") ?: return null
        val generation = snap.getString("generation") ?: return null
        if (owner != expectedOwner || owner == driver || !PairingSecrets.isHash(generation)) return null
        return PairLink(owner, driver, generation)
    }

    private fun sampleOf(snap: DocumentSnapshot, link: PairLink): CloudGpsSample? {
        if (!snap.exists() || snap.metadata.hasPendingWrites()) return null
        if (snap.getString("ownerUid") != link.ownerUid ||
            snap.getString("driverUid") != link.driverUid ||
            snap.getString("generation") != link.generation) return null
        val tripId = snap.getString("tripId") ?: return null
        val seq = snap.getLong("seq") ?: return null
        val measuredAt = snap.getLong("measuredAtMillis") ?: return null
        val stateChangedAt = snap.getLong("stateChangedAtMillis") ?: return null
        val active = snap.getBoolean("active") ?: return null
        val lat = snap.getDouble("lat")
        val lon = snap.getDouble("lon")
        val speed = snap.getDouble("speedKmh")
        val accuracy = snap.getDouble("accuracyMeters")
        val distance = snap.getDouble("distanceMeters") ?: return null
        val stopped = snap.getLong("stoppedSinceMillis")
        val terminal = snap.getString("terminalReason")
        val received = snap.getTimestamp("receivedAt")?.toDate()?.time
        val sample = GpsSample(tripId, seq, measuredAt, stateChangedAt, lat, lon, speed,
            accuracy, distance, stopped, active, terminal)
        if (!SampleValidation.valid(sample)) return null
        return CloudGpsSample(link.ownerUid, link.driverUid, link.generation, tripId, seq,
            measuredAt,stateChangedAt,lat,lon,speed,accuracy,distance,stopped,active,terminal,received)
    }

    private fun costOf(snap: DocumentSnapshot, link: PairLink): CloudCostShare? {
        if (!snap.exists() || snap.metadata.hasPendingWrites()) return null
        if (snap.getString("ownerUid") != link.ownerUid ||
            snap.getString("driverUid") != link.driverUid ||
            snap.getString("generation") != link.generation) return null
        val share = CostShare(
            id = snap.getString("id") ?: return null,
            generation = link.generation,
            tripId = snap.getString("tripId"),
            savedAtMillis = snap.getLong("savedAtMillis") ?: return null,
            distanceKm = snap.getString("distanceKm") ?: return null,
            consumption = snap.getString("consumption") ?: return null,
            fuelPrice = snap.getString("fuelPrice") ?: return null,
            roadCosts = snap.getString("roadCosts") ?: return null,
            gross = snap.getString("gross"),
            currency = snap.getString("currency") ?: return null,
        )
        if (!CostValidation.valid(share)) return null
        return CloudCostShare(share, snap.getTimestamp("receivedAt")?.toDate()?.time)
    }

    companion object {
        private const val NETWORK_TIMEOUT_MS = 15_000L
        private val authMutex = Mutex()
        private val settingsLock = Any()
        private var configuredDb: FirebaseFirestore? = null

        private fun configureMemoryCache(app: FirebaseApp): FirebaseFirestore = synchronized(settingsLock) {
            configuredDb ?: FirebaseFirestore.getInstance(app).also {
                it.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
                configuredDb = it
            }
        }

        private fun validUid(uid: String): String {
            require(uid.isNotBlank() && uid.length <= 128 && '/' !in uid) { "INVALID_UID" }
            return uid
        }
    }
}

/** Entropy and validation are pure and unit-testable. */
internal object PairingSecrets {
    const val VALID_MS = 10 * 60 * 1000L
    private val random = SecureRandom()
    private val hex = "0123456789abcdef"
    fun newSecret(): String = ByteArray(16).also(random::nextBytes).toHex()
    fun normalize(input: String): String = input.trim().replace("-", "").lowercase(java.util.Locale.ROOT)
    fun isSecret(value: String): Boolean = value.matches(Regex("^[0-9a-f]{32}$"))
    fun isHash(value: String): Boolean = value.matches(Regex("^[0-9a-f]{64}$"))
    fun hashCode(secret: String): String {
        require(isSecret(secret)) { "INVALID_CODE" }
        return MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8)).toHex()
    }
    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (byte in this@toHex) {
            val v = byte.toInt() and 0xff
            append(hex[v ushr 4])
            append(hex[v and 15])
        }
    }
}

internal object SampleValidation {
    fun valid(s: GpsSample): Boolean {
        fun range(n: Double?, low: Double, high: Double) = n == null || (n.isFinite() && n in low..high)
        return s.tripId.matches(Regex("^[A-Za-z0-9_-]{1,80}$")) &&
            s.seq in 1L..1_000_000_000L && s.measuredAtMillis > 0 &&
            s.stateChangedAtMillis >= s.measuredAtMillis &&
            range(s.lat,-90.0,90.0) && range(s.lon,-180.0,180.0) &&
            ((s.lat == null) == (s.lon == null)) &&
            range(s.speedKmh,0.0,500.0) && range(s.accuracyMeters,0.0,100_000.0) &&
            s.distanceMeters.isFinite() && s.distanceMeters in 0.0..1_000_000_000.0 &&
            (s.stoppedSinceMillis?.let { it in 1L..s.measuredAtMillis } ?: true) &&
            ((s.active && s.terminalReason == null && s.lat != null) ||
                (!s.active && s.terminalReason in setOf("PAUSED","FINISHED","REVOKED","INTERRUPTED"))) &&
            (s.lat != null || (s.speedKmh == null && s.accuracyMeters == null && s.stoppedSinceMillis == null)) &&
            (s.terminalReason != "REVOKED" || (s.lat == null && s.lon == null && s.distanceMeters == 0.0))
    }
}

internal object CostValidation {
    private val decimal = Regex("^[0-9]{1,12}([.][0-9]{1,12})?$|^1000000000000([.]0{1,12})?$")
    private val max = java.math.BigDecimal("1000000000000")
    private val idPattern = Regex("^[A-Za-z0-9_-]{1,80}$")
    fun valid(c: CostShare): Boolean {
        fun amount(v: String, positive: Boolean): Boolean {
            if (!decimal.matches(v)) return false
            val n = v.toBigDecimalOrNull() ?: return false
            return n <= max && if (positive) n.signum() > 0 else n.signum() >= 0
        }
        return c.id.matches(idPattern) && PairingSecrets.isHash(c.generation) &&
            (c.tripId?.matches(idPattern) ?: true) && c.savedAtMillis > 0 &&
            amount(c.distanceKm,true) && amount(c.consumption,true) &&
            amount(c.fuelPrice,false) && amount(c.roadCosts,false) &&
            (c.gross?.let { amount(it,false) } ?: true) &&
            c.currency in tm.dafcargo.asia.currencies
    }
}
