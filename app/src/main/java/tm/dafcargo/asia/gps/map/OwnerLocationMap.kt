package tm.dafcargo.asia.gps.map

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.core.graphics.createBitmap
import androidx.core.content.edit
import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import tm.dafcargo.asia.R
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

private const val NASA_HOST = "gibs.earthdata.nasa.gov"
private const val NASA_TILE = "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/BlueMarble_ShadedRelief_Bathymetry/default/GoogleMapsCompatible_Level8/{z}/{y}/{x}.jpeg"
private const val OSM_TILE_HOST = "tile.openstreetmap.org"
private const val OSM_COPYRIGHT = "https://www.openstreetmap.org/copyright"
private const val GPS_SOURCE = "driver-position"
private const val ROUTE_SOURCE = "observed-route"

// HTTPS OSM standard raster tiles, requested only for the visible viewport.
// The driver's point is injected into the local GeoJSON source, never sent to any map API.
private val MAP_STYLE = """
{
  "version": 8,
  "name": "DAF Cargo Asia",
  "sources": {
    "world": {"type":"geojson","data":"asset://world.json","maxzoom":5},
    "osm": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "minzoom": 0,
      "maxzoom": 19,
      "attribution": "<a href='https://www.openstreetmap.org/copyright'>© OpenStreetMap contributors</a>"
    },
    "$ROUTE_SOURCE": {"type":"geojson","data":{"type":"FeatureCollection","features":[]}},
    "$GPS_SOURCE": {
      "type": "geojson",
      "data": {"type": "FeatureCollection", "features": []}
    }
  },
  "layers": [
    {"id": "background", "type": "background", "paint": {"background-color": "#102430"}},
    {"id":"land","type":"fill","source":"world","maxzoom":8,"paint":{"fill-color":"#254248"}},
    {"id":"borders","type":"line","source":"world","maxzoom":8,"paint":{"line-color":"#668F92","line-width":1.1}},
    {"id": "osm", "type": "raster", "source": "osm"},
    {"id":"route-outline","type":"line","source":"$ROUTE_SOURCE","paint":{"line-color":"#FFFFFF","line-width":6}},
    {"id":"route-trail","type":"line","source":"$ROUTE_SOURCE","paint":{"line-color":"#218E6B","line-width":4}},
    {"id":"vehicle-symbol","type":"symbol","source":"$GPS_SOURCE","layout":{
      "icon-image":["get","badge"],"icon-size":0.5,"icon-rotate":["get","course"],
      "icon-rotation-alignment":"map","icon-allow-overlap":true,"icon-ignore-placement":true}}
  ]
}
""".trimIndent()

private data class RealPoint(val lat: Double, val lon: Double,val course:Double?) {
    val validForMap: Boolean
        get() = lat.isFinite() && lon.isFinite() &&
            lat in -85.05112878..85.05112878 && lon in -180.0..180.0
    fun latLng() = LatLng(lat, lon)

    // GeoJSON order is longitude, latitude. Never substitute coordinates for absent data.
    fun geoJson() =
        """{"type":"Feature","properties":{"course":${course?:0.0},"badge":"${if(course==null)"daf" else "daf-course"}"},"geometry":{"type":"Point","coordinates":[$lon,$lat]}}"""
}

/**
 * MapLibre has a process-wide HTTP Call.Factory. Restrict its use to OSM and NASA HTTPS tiles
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
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                if (visibleMaps.get() <= 0) throw IOException("Owner map is not visible")
                val request = chain.request()
                if (!request.url.isHttps || request.url.host !in setOf(OSM_TILE_HOST,NASA_HOST)) {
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
 * A single MapView lifecycle, with an optional verified point. Destroy on
 * removal from Compose; pause/stop when the host activity does. No GPS permission or
 * location component is needed on the owner's phone.
 */
private class OwnerMapController(private val context: Context, initial: RealPoint?, private var mode:LayerMode) {
    private var point = initial
    private var route = """{"type":"FeatureCollection","features":[]}"""
    var pitch by mutableStateOf(false)
    var bearing by mutableFloatStateOf(0f)
    private var map: MapLibreMap? = null
    private var styleReady: Style? = null
    private var styleRequested = false
    private var styleRevision = 0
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
            .camera(CameraPosition.Builder().target(initial?.latLng()?:LatLng(39.0,59.0)).zoom(if(initial==null)4.0 else 12.0).build())
            .textureMode(true)
            .minZoomPreference(2.0)
            .maxZoomPreference(19.0)
            .rotateGesturesEnabled(true)
            .tiltGesturesEnabled(true)
            .setPrefetchZoomDelta(0)
            .attributionEnabled(false).compassEnabled(false).logoEnabled(false)
        view = MapView(context, options)
        view.addOnDidFailLoadingMapListener { indicateProblem() }
        view.addOnTileActionListener { operation, _, _, _, _, _, source ->
            if (source == "osm" && operation == TileOperation.Error) indicateProblem()
        }
        view.addOnDidFinishRenderingMapListener { fullyRendered ->
            if (fullyRendered) view.post { if (!destroyed && started) { fullyRenderedOnce = true; view.removeCallbacks(loadTimeout) } }
        }
        view.onCreate(null)
        view.setMaximumFps(30)
        // TextureViewMapRenderer 13.8.1 throws on setRenderingRefreshMode.
        // Its native render thread already requests frames on demand.
        view.getMapAsync { ready ->
            if (!destroyed) {
                map = ready
                ready.addOnCameraMoveListener {
                    bearing=ready.cameraPosition.bearing.toFloat()
                    pitch=ready.cameraPosition.tilt>5
                }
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
        val revision=++styleRevision
        val styleJson=if(mode==LayerMode.SPACE) MAP_STYLE
            .replace("https://tile.openstreetmap.org/{z}/{x}/{y}.png",NASA_TILE)
            .replace("\"maxzoom\": 19","\"maxzoom\": 8")
            .replace("<a href='https://www.openstreetmap.org/copyright'>© OpenStreetMap contributors</a>","NASA EOSDIS GIBS")
        else if(mode==LayerMode.NIGHT)MAP_STYLE.replace("#102430","#15232A").replace("""{"id": "osm", "type": "raster", "source": "osm"}""","""{"id":"osm","type":"raster","source":"osm","paint":{"raster-brightness-max":0.46,"raster-brightness-min":0.04,"raster-saturation":-0.65}}""") else MAP_STYLE
        current.setStyle(Style.Builder().fromJson(styleJson)) { loaded ->
            if (!destroyed && revision==styleRevision) {
                styleReady = loaded
                safelyUpdate {
                    loaded.addImage("daf",badge(false))
                    loaded.addImage("daf-course",badge(true))
                    styleReady?.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)?.setGeoJson(route)
                    applyPoint(recenter = true)
                }
            }
        }
    }

    private fun badge(directed:Boolean):Bitmap{
        val result=createBitmap(112,112)
        result.density=android.util.DisplayMetrics.DENSITY_DEFAULT
        val c=Canvas(result)
        val ink=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        ink.color=android.graphics.Color.WHITE
        c.drawCircle(56f,56f,43f,ink)
        if(directed) c.drawPath(android.graphics.Path().apply{moveTo(56f,0f);lineTo(36f,21f);lineTo(76f,21f);close()},ink)
        ink.color=0xff103731.toInt()
        c.drawCircle(56f,56f,38f,ink)
        ink.color=0xff73ffcc.toInt()
        if(directed)c.drawPath(android.graphics.Path().apply{moveTo(56f,6f);lineTo(44f,20f);lineTo(68f,20f);close()},ink)
        ink.textSize=28f;ink.isFakeBoldText=true;ink.textAlign=android.graphics.Paint.Align.CENTER
        c.drawText("DAF",56f,65f,ink)
        return result
    }

    private fun applyPoint(recenter: Boolean) {
        if (destroyed || !started) return
        styleReady?.getSourceAs<GeoJsonSource>(GPS_SOURCE)?.setGeoJson(point?.geoJson()?:"""{"type":"FeatureCollection","features":[]}""")
        if(recenter && following && point!=null) map?.animateCamera(CameraUpdateFactory.newLatLng(point!!.latLng()),450)

    }

    fun update(next: RealPoint?) {
        if (destroyed || next?.validForMap==false || next == point) return
        point = next
        safelyUpdate { applyPoint(recenter = true) }
    }

    fun setRoute(value:String){if(route==value)return;route=value;safelyUpdate{styleReady?.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)?.setGeoJson(value)}}
    fun changeCamera(north:Boolean) = safelyUpdate {
        val current=map?:return@safelyUpdate
        val state=CameraPosition.Builder(current.cameraPosition)
        if(north) state.bearing(0.0) else state.tilt(if(pitch)0.0 else 50.0)
        current.animateCamera(CameraUpdateFactory.newCameraPosition(state.build()),420)
    }
    fun layer(value:LayerMode){
        if(mode==value)return
        mode=value;mapIssue=false;styleRequested=false;styleReady=null;fullyRenderedOnce=false
        safelyUpdate{loadStyleIfVisible()}
    }
    fun zoom(delta:Double){if(started&&!destroyed)safelyUpdate{map?.animateCamera(CameraUpdateFactory.zoomBy(delta),300)}}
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

private enum class LayerMode(val title:String){DAY("Gündiz"),NIGHT("Gije"),SPACE("Sputnik")}

// Without an authorised sample the viewport is regional and the vehicle source stays empty.
@Composable
fun OwnerLocationMap(
    lat: Double?,
    lon: Double?,
    modifier: Modifier = Modifier,
    course:Double?=null,
    routeJson:String="""{"type":"FeatureCollection","features":[]}""",
    large:Boolean=false,
    expanded:Boolean=false,
    onExpand:(()->Unit)?=null,
    controlsTop:androidx.compose.ui.unit.Dp=10.dp
) {
    val location=if(lat!=null&&lon!=null)RealPoint(lat,lon,course).takeIf{it.validForMap} else null
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val uriHandler = LocalUriHandler.current
    var controller by remember(context, owner) { mutableStateOf<OwnerMapController?>(null) }
    var creationFailed by remember(context, owner) { mutableStateOf(false) }
    var retry by remember(context, owner) { mutableIntStateOf(0) }
    val prefs=remember{context.getSharedPreferences("private_map",Context.MODE_PRIVATE)}
    var layer by remember{mutableStateOf(when{
        prefs.getBoolean("satellite",false)->LayerMode.SPACE
        prefs.getBoolean("night",false)->LayerMode.NIGHT
        else->LayerMode.DAY
    })}
    DisposableEffect(context, owner, retry) {
        val instance = try {
            OwnerMapController(context, location,layer)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            // Keep GPS status accessible even if the native renderer cannot start.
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
    LaunchedEffect(controller, routeJson){controller?.setRoute(routeJson)}
    LaunchedEffect(controller,layer){controller?.layer(layer)}
    Box(modifier.fillMaxWidth().then(if(large)Modifier.fillMaxHeight() else Modifier.height(350.dp))){
        val current=controller
        if(current!=null){
            key(current){AndroidView(factory={current.view},modifier=Modifier.fillMaxSize())}
            Surface(Modifier.align(Alignment.TopStart).padding(start=10.dp,top=controlsTop),shape=RoundedCornerShape(12.dp),color=Color(0xF2213439)){
                Row(Modifier.padding(3.dp),horizontalArrangement=Arrangement.spacedBy(2.dp)){
                    LayerMode.entries.forEach { item ->
                        TextButton(onClick={
                            layer=item
                            prefs.edit { putBoolean("night",item==LayerMode.NIGHT).putBoolean("satellite",item==LayerMode.SPACE) }
                        },modifier=Modifier.heightIn(min=44.dp).semantics{selected=layer==item}.background(if(layer==item)Color(0xFF3A6050)else Color.Transparent,RoundedCornerShape(9.dp)),
                            contentPadding=PaddingValues(horizontal=7.dp,vertical=3.dp)){
                            Text(item.title,color=if(layer==item)Color(0xFFB7F6DF)else Color.White,style=MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(top=controlsTop+52.dp,end=10.dp,bottom=8.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(onExpand!=null)FilledTonalIconButton(colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color(0xF2213439),contentColor=Color.White),onClick=onExpand){
                    Icon(if(expanded)Icons.Default.Close else ImageVector.vectorResource(R.drawable.ic_expand),"Ekrany üýtget")
                }
                FilledTonalIconButton(colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color(0xF2213439),contentColor=Color.White),onClick={current.changeCamera(true)}){
                    Icon(ImageVector.vectorResource(R.drawable.ic_compass),"Demirgazyga öwür",Modifier.rotate(-current.bearing),tint=Color.Unspecified)
                }
                FilledTonalIconButton(colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color(0xF2213439),contentColor=Color.White),onClick={current.changeCamera(false)}){Text(if(current.pitch)"2D" else "3D",fontWeight=FontWeight.Bold)}
                FilledTonalIconButton(colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color(0xF2213439),contentColor=Color.White),onClick={current.zoom(1.0)}){Icon(Icons.Filled.Add,"Ulalt")}
                FilledTonalIconButton(colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color(0xF2213439),contentColor=Color.White),onClick={current.zoom(-1.0)},modifier=Modifier.semantics{contentDescription="Kiçelt"}){Text("−",style=MaterialTheme.typography.titleLarge)}
                if(location!=null)FilledIconButton(onClick=current::recenter){Icon(ImageVector.vectorResource(R.drawable.ic_gps),"Ulaga dolan")}
            }
            Column(Modifier.align(Alignment.BottomStart).padding(8.dp).widthIn(max=216.dp)){
                if(current.mapIssue)Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface){
                    Column(Modifier.padding(start=12.dp,end=12.dp,top=10.dp)){
                        Text("Kartanyň käbir bölekleri ýüklenmedi",style=MaterialTheme.typography.bodySmall)
                        TextButton(onClick={retry++}){Text("Gaýtadan ýükle")}
                    }
                }
                val nasa=layer==LayerMode.SPACE
                Text(if(nasa)"NASA GIBS · Blue Marble (2004)" else "© OpenStreetMap · Natural Earth",
                    Modifier.background(Color(0xDF101B23),RoundedCornerShape(8.dp)).clickable{
                        runCatching{uriHandler.openUri(if(nasa)"https://www.earthdata.nasa.gov/about/esdis/eosdis/gibs" else OSM_COPYRIGHT)}
                    }.padding(8.dp),color=Color.White,style=MaterialTheme.typography.labelSmall)
            }
        }else if(creationFailed)Button(onClick={retry++},modifier=Modifier.align(Alignment.Center)){Text("Kartany täzeden aç")}
        else CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}
