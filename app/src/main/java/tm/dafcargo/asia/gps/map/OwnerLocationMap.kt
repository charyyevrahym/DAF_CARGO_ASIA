package tm.dafcargo.asia.gps.map

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.WellKnownTileServer
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.tile.TileOperation
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val OSM_TILE_HOST = "tile.openstreetmap.org"
private const val OSM_COPYRIGHT = "https://www.openstreetmap.org/copyright"
private const val GPS_SOURCE = "driver-position"

// HTTPS OSM standard raster tiles, requested only for the visible viewport.
// The driver's point is injected into the local GeoJSON source, never sent to any map API.
private val MAP_STYLE = """
{
  "version": 8,
  "name": "DAF Cargo Asia",
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "minzoom": 0,
      "maxzoom": 19,
      "attribution": "<a href='https://www.openstreetmap.org/copyright'>© OpenStreetMap contributors</a>"
    },
    "$GPS_SOURCE": {
      "type": "geojson",
      "data": {"type": "FeatureCollection", "features": []}
    }
  },
  "layers": [
    {"id": "background", "type": "background", "paint": {"background-color": "#E7E7E7"}},
    {"id": "osm", "type": "raster", "source": "osm"},
    {"id": "driver-point", "type": "circle", "source": "$GPS_SOURCE",
      "paint": {"circle-radius": 9, "circle-color": "#17685F",
                "circle-stroke-width": 3, "circle-stroke-color": "#FFFFFF"}}
  ]
}
""".trimIndent()

private data class RealPoint(val lat: Double, val lon: Double) {
    val validForMap: Boolean
        get() = lat.isFinite() && lon.isFinite() &&
            lat in -85.05112878..85.05112878 && lon in -180.0..180.0
    fun latLng() = LatLng(lat, lon)

    // GeoJSON order is longitude, latitude. Never substitute coordinates for absent data.
    fun geoJson() =
        """{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[$lon,$lat]}}"""
}

/**
 * MapLibre has a process-wide HTTP Call.Factory. Restrict its use to standard OSM HTTPS tiles
 * while an owner map is started. In-flight map requests are cancelled when the last map stops.
 * Cache honours the origin's HTTP cache headers/conditional responses. The SDK also maintains
 * its own ordinary viewport tile cache; neither cache is used to download offline packs.
 */
private object OwnerTileNetwork {
    private val visibleMaps = AtomicInteger(0)
    @Volatile private var client: OkHttpClient? = null

    @Synchronized fun setup(context: Context) {
        if (client != null) return
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1"
        val userAgent = "DAF-CARGO-ASIA/$version (+https://github.com/charyyevrahym/DAF_CARGO_ASIA)"
        val dispatcher = Dispatcher().apply {
            maxRequests = 6
            maxRequestsPerHost = 4
        }
        val http = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .cache(Cache(File(context.cacheDir, "osm-http"), 24L * 1024 * 1024))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                if (visibleMaps.get() <= 0) throw IOException("Owner map is not visible")
                val request = chain.request()
                if (!request.url.isHttps || request.url.host != OSM_TILE_HOST) {
                    throw IOException("Unexpected map resource host")
                }
                // OSM requires our own app identity. No credentials, coordinates, or Referer.
                chain.proceed(
                    request.newBuilder()
                        .header("User-Agent", userAgent)
                        .removeHeader("Referer")
                        .removeHeader("Authorization")
                        .removeHeader("Cookie")
                        .build()
                )
            }
            .build()
        HttpRequestUtil.setLogEnabled(false)
        HttpRequestUtil.setPrintRequestUrlOnFailure(false)
        HttpRequestUtil.setOkHttpClient(http)
        client = http
    }

    fun enter() { visibleMaps.incrementAndGet() }
    fun leave() {
        if (visibleMaps.updateAndGet { (it - 1).coerceAtLeast(0) } == 0) {
            client?.dispatcher?.cancelAll()
        }
    }
}

/**
 * A single MapView lifecycle, created only for a valid real owner-visible point. Destroy on
 * removal from Compose; pause/stop when the host activity does. No GPS permission or
 * location component is needed on the owner's phone.
 */
private class OwnerMapController(context: Context, initial: RealPoint) {
    private var point = initial
    private var map: MapLibreMap? = null
    private var styleReady: Style? = null
    private var styleRequested = false
    private var started = false
    private var resumed = false
    private var destroyed = false
    private var fullyRenderedOnce = false
    private val loadTimeout = Runnable { if (!destroyed && started && !fullyRenderedOnce) mapIssue = true }
    var mapIssue by mutableStateOf(false)
        private set
    var following by mutableStateOf(true)
        private set

    val view: MapView

    init {
        MapLibre.getInstance(context.applicationContext, null, WellKnownTileServer.MapLibre)
        OwnerTileNetwork.setup(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .camera(CameraPosition.Builder().target(initial.latLng()).zoom(12.0).build())
            .textureMode(true)
            .minZoomPreference(2.0)
            .maxZoomPreference(19.0)
            .rotateGesturesEnabled(false)
            .tiltGesturesEnabled(false)
            .setPrefetchZoomDelta(0)
            .attributionEnabled(true)
        view = MapView(context, options)
        view.addOnDidFailLoadingMapListener { indicateProblem() }
        view.addOnTileActionListener { operation, _, _, _, _, _, source ->
            if (source == "osm" && operation == TileOperation.Error) indicateProblem()
        }
        view.addOnDidFinishRenderingMapListener { fullyRendered ->
            if (fullyRendered) view.post { if (!destroyed && started) { fullyRenderedOnce = true; mapIssue = false; view.removeCallbacks(loadTimeout) } }
        }
        view.onCreate(null)
        view.setMaximumFps(30)
        // TextureViewMapRenderer 13.8.1 throws on setRenderingRefreshMode.
        // Its native render thread already requests frames on demand.
        view.getMapAsync { ready ->
            if (!destroyed) {
                map = ready
                ready.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        following = false
                    }
                }
                safelyUpdate { loadStyleIfVisible() }
            }
        }
    }

    private fun indicateProblem() {
        // Do not leak tile URLs or exception text into logs or Compose.
        view.post { if (!destroyed && started) mapIssue = true }
    }

    private fun loadStyleIfVisible() {
        val current = map ?: return
        if (!started || destroyed || styleRequested) return
        styleRequested = true
        current.setStyle(Style.Builder().fromJson(MAP_STYLE)) { loaded ->
            if (!destroyed) {
                styleReady = loaded
                safelyUpdate { applyPoint(recenter = true) }
            }
        }
    }

    private fun applyPoint(recenter: Boolean) {
        if (destroyed || !started) return
        styleReady?.getSourceAs<GeoJsonSource>(GPS_SOURCE)?.setGeoJson(point.geoJson())
        if (recenter && following) map?.moveCamera(CameraUpdateFactory.newLatLng(point.latLng()))
    }

    fun update(next: RealPoint) {
        if (destroyed || !next.validForMap || next == point) return
        point = next
        safelyUpdate { applyPoint(recenter = true) }
    }

    fun recenter() {
        if (!destroyed && started) {
            following = true
            safelyUpdate { applyPoint(recenter = true) }
        }
    }

    private inline fun safelyUpdate(action: () -> Unit) {
        try { action() } catch (_: Exception) { mapIssue = true }
        catch (_: LinkageError) { mapIssue = true }
    }

    fun sync(state: Lifecycle.State) {
        try { syncInternal(state) } catch (_: Exception) { mapIssue = true; destroy() }
        catch (_: LinkageError) { mapIssue = true; destroy() }
    }

    private fun syncInternal(state: Lifecycle.State) {
        if (destroyed) return
        if (state.isAtLeast(Lifecycle.State.STARTED)) {
            if (!started) {
                OwnerTileNetwork.enter()
                started = true
                view.onStart()
                if (!fullyRenderedOnce) view.postDelayed(loadTimeout, 25_000L)
                loadStyleIfVisible()
                applyPoint(recenter = true)
            }
            if (state.isAtLeast(Lifecycle.State.RESUMED)) {
                if (!resumed) {
                    view.onResume()
                    resumed = true
                }
            } else pause()
        } else stop()
    }

    private fun pause() {
        if (resumed) {
            resumed = false
            view.onPause()
        }
    }

    private fun stop() {
        pause()
        if (started) {
            started = false
            view.removeCallbacks(loadTimeout)
            try { view.onStop() } finally { OwnerTileNetwork.leave() }
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        view.removeCallbacks(loadTimeout)
        // Guard optional native lifecycle teardown; always release the HTTP-visible count.
        try { safelyUpdate { pause() } } finally {
            if (started) {
                started = false
                try { safelyUpdate { view.onStop() } } finally { OwnerTileNetwork.leave() }
            }
        }
        styleReady = null
        map = null
        safelyUpdate { view.onDestroy() }
    }
}

/**
 * Render one real GPS point in owner mode. The caller must pass the paired owner's authorised
 * location snapshot, and must not compose this map when that pairing is unavailable/revoked.
 * No requests are initiated for absent or invalid coordinates. Map failure does not invalidate
 * independently received GPS measurements.
 */
@Composable
fun OwnerLocationMap(
    lat: Double,
    lon: Double,
    modifier: Modifier = Modifier,
    russian: Boolean = false
) {
    val location = RealPoint(lat, lon)
    if (!location.validForMap) {
        Text(
            if (russian) "Карта недоступна для этих координат. Статус GPS указан отдельно."
            else "Bu koordinatlary kartada görkezmek mümkin däl. GPS ýagdaýy aýratyn görkezilýär.",
            modifier = modifier,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val uriHandler = LocalUriHandler.current
    var controller by remember(context, owner) { mutableStateOf<OwnerMapController?>(null) }
    var creationFailed by remember(context, owner) { mutableStateOf(false) }
    var retry by remember(context, owner) { mutableStateOf(0) }

    DisposableEffect(context, owner, retry) {
        val instance = try {
            OwnerMapController(context, location)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            // Optional native map support must not take down freight/GPS status.
            null
        }
        creationFailed = instance == null
        controller = instance
        val observer = LifecycleEventObserver { _, _ ->
            instance?.sync(owner.lifecycle.currentState)
        }
        owner.lifecycle.addObserver(observer)
        instance?.sync(owner.lifecycle.currentState)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            instance?.destroy()
        }
    }

    LaunchedEffect(controller, location) { controller?.update(location) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val current = controller
        if (current != null) {
            key(current) {
                AndroidView(
                    factory = { current.view },
                    modifier = Modifier.fillMaxWidth().height(260.dp)
                )
            }
            if (current.mapIssue) {
                Text(
                    if (russian) "Карта может загружаться не полностью. Это не ошибка GPS."
                    else "Karta doly ýüklenmän biler. Bu GPS ýalňyşlygy däl.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { retry++ }) { Text(if (russian) "Повторить" else "Gaýtadan aç") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { runCatching { uriHandler.openUri(OSM_COPYRIGHT) } }) {
                    Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall)
                }
                if (!current.following) {
                    TextButton(onClick = current::recenter) {
                        Text(if (russian) "К машине" else "Ulaga dolan")
                    }
                }
            }
        } else {
            Text(
                if (creationFailed) {
                    if (russian) "Не удалось открыть карту. GPS-данные отображаются отдельно."
                    else "Kartany açmak başartmady. GPS maglumatlary aýratyn görkezilýär."
                } else {
                    if (russian) "Открываем карту…" else "Karta açylýar…"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (creationFailed) TextButton(onClick = { retry++ }) { Text(if (russian) "Повторить" else "Gaýtadan aç") }
        }
    }
}
