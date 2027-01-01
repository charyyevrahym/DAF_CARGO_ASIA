package tm.dafcargo.asia.gps.ui

import androidx.core.content.edit
import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.*
import tm.dafcargo.asia.gps.map.course
import tm.dafcargo.asia.gps.map.freshFix
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import tm.dafcargo.asia.R
import tm.dafcargo.asia.gps.map.ObservedRouteStore
import tm.dafcargo.asia.gps.map.ObservedPoint
import tm.dafcargo.asia.gps.map.observedRouteJson
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import tm.dafcargo.asia.gps.*
import tm.dafcargo.asia.gps.cloud.*
import tm.dafcargo.asia.gps.map.OwnerLocationMap
import tm.dafcargo.asia.network.ConnectionMonitor
import tm.dafcargo.asia.network.ConnectionState
import tm.dafcargo.asia.network.LinkKind
import tm.dafcargo.asia.cost.CostStore
import tm.dafcargo.asia.cost.CostUploadWorker
import tm.dafcargo.asia.calculateCost
import tm.dafcargo.asia.chat.ChatRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Initialises the approved transport for background WorkManager/service processes too.
 * No cloud sign in or location collection here. Absent Firebase configuration remains disabled. */
class CargoApplication:Application(){
    lateinit var gpsCloud:FirebaseGpsCloud
        private set
    lateinit var connection:ConnectionMonitor
        private set
    val ioScope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    override fun onCreate(){
        super.onCreate()
        gpsCloud=FirebaseGpsCloud(this)
        if(gpsCloud.configured)GpsGateway.install(gpsCloud)
        connection=ConnectionMonitor(this){
            if(gpsCloud.configured)ioScope.launch {
                runCatching { GpsUploadWorker.onNetworkRestored(this@CargoApplication) }
                runCatching { CostUploadWorker.onNetworkRestored(this@CargoApplication) }
                runCatching { ChatRuntime.onNetworkRestored(this@CargoApplication) }
            }
        }
        ChatRuntime.init(this)
    }
}

private data class Binding(val owner:String,val driver:String,val generation:String)
private class GpsUiStore(context:Context){
    private val p=context.getSharedPreferences("cargo_gps_ui",Context.MODE_PRIVATE)
    fun ownerMode()=p.getString("mode","driver")=="owner"
    fun mode(owner:Boolean){p.edit { putString("mode",if(owner)"owner" else "driver") }}
    fun ownerUid()=p.getString("owner_uid","").orEmpty()
    fun ownerUid(uid:String){p.edit { putString("owner_uid",uid) }}
    fun binding():Binding? {
        val o=p.getString("pair_owner",null)?:return null
        val d=p.getString("pair_driver",null)?:return null
        val g=p.getString("pair_generation",null)?:return null
        return Binding(o,d,g)
    }
    fun binding(b:Binding?){
        p.edit {
            if(b==null)remove("pair_owner").remove("pair_driver").remove("pair_generation")
            else putString("pair_owner",b.owner).putString("pair_driver",b.driver).putString("pair_generation",b.generation)
        }
    }
}
private val mint=Color(0xFF65DDB4)
private val gold=Color(0xFFEDC27A)
private val red=Color(0xFFF0A29B)
private val muted=Color(0xFFA1AFB6)
private val panel=Color(0xFF1E2D32)
private val edge=Color(0xFF2C363C)

@Composable private fun CardBox(tone:Color=panel,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(tone,RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
}
@Composable private fun Head(text:String){Text(text,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)}
@Composable private fun LabelValue(label:String,value:String,tint:Color=MaterialTheme.colorScheme.onSurface){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Text(label,Modifier.weight(1f),color=muted)
        Text(value,Modifier.weight(1f),color=tint,fontWeight=FontWeight.SemiBold)
    }
}
@Composable private fun Pill(text:String,tint:Color){
    Box(Modifier.background(tint.copy(alpha=.12f),RoundedCornerShape(8.dp)).padding(horizontal=10.dp,vertical=5.dp)){
        Text(text,color=tint,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)
    }
}
private fun stamp(ms:Long?):String=if(ms==null||ms<=0)"—" else
    runCatching{Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}.getOrDefault("—")
private fun number(v:Double?,digits:Int=1):String=v?.takeIf{it.isFinite()}?.let{String.format(Locale.ROOT,"%.${digits}f",it)}?:"—"
private fun elapsed(ms:Long?,now:Long):String {
    if(ms==null||ms<=0||ms>now)return "—"
    val secs=(now-ms)/1000
    return if(secs<60)"$secs "+"sek" else if(secs<3600)"${secs/60} "+"min"
    else "${secs/3600} "+"sag"+" ${secs%3600/60} "+"min"
}
@Composable private fun NavigatorMetric(label:String,value:String,unit:String,modifier:Modifier,color:Color=Color.White){
    Column(modifier){
        Text(label,color=muted,style=MaterialTheme.typography.labelSmall,maxLines=1)
        Text(value,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge,color=color,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if(unit.isNotEmpty())Text(unit,color=muted,style=MaterialTheme.typography.labelSmall)
    }
}
private fun copy(context:Context,label:String,value:String){context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label,value))}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpsPanel(modifier:Modifier=Modifier,onChat:()->Unit={},onSettings:()->Unit={},initialControls:Boolean=false,onExpand:(Boolean)->Unit={},truckName:String="DAF",registration:String=""){
    val context=LocalContext.current
    val app=context.applicationContext as CargoApplication
    val cloud=app.gpsCloud
    val network by app.connection.state.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val foreground=lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val tracker=remember{DriverTracker(context)}
    val store=remember{GpsUiStore(context)}
    val scope=rememberCoroutineScope()
    var ownerMode by remember{mutableStateOf(store.ownerMode())}
    var ownerUid by remember{mutableStateOf(store.ownerUid())}
    var binding by remember{mutableStateOf(store.binding())}
    var error by remember{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var oneTimeCode by remember{mutableStateOf<PairCode?>(null)}
    var inputCode by remember{mutableStateOf("")}
    var consent by remember{mutableStateOf(false)}
    var confirmRevoke by remember{mutableStateOf(false)}
    var showPairDetails by rememberSaveable{mutableStateOf(false)}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    val status by tracker.status.collectAsStateWithLifecycle()
    var ownerGps by remember{mutableStateOf<OwnerGpsState?>(null)}
    var ownerRefresh by remember{mutableIntStateOf(0)}
    var showControl by rememberSaveable{mutableStateOf(initialControls)}
    var fullMap by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(fullMap){onExpand(fullMap)}
    androidx.activity.compose.BackHandler(fullMap){fullMap=false}
    var showHistory by rememberSaveable{mutableStateOf(false)}
    var observed by remember{mutableStateOf<List<ObservedPoint>>(emptyList())}
    var observedGeneration by remember{mutableStateOf<String?>(null)}
    val observedStore=remember{ObservedRouteStore.get(context)}
    val sampleForHistory=ownerGps?.sample
    val historyPair=ownerGps?.pair
    LaunchedEffect(ownerMode,ownerUid,historyPair,sampleForHistory,ownerGps?.fromCache,ownerGps?.error,network.reading.validated){
        // Only authenticated non-cache owner snapshots may add route points.
        val pair=historyPair
        if(!ownerMode||ownerUid.isBlank()||pair==null||pair.ownerUid!=ownerUid||pair.driverUid.isBlank()){observed=emptyList();observedGeneration=null;return@LaunchedEffect}
        try{
            observed=withContext(Dispatchers.IO){
                if(ownerGps?.fromCache==false&&ownerGps?.error==null&&network.reading.validated){
                    sampleForHistory?.let{observedStore.record(pair,it,System.currentTimeMillis())}
                }
                observedStore.history(pair)
            };observedGeneration=pair.generation
        }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;observed=emptyList();observedGeneration=null}
    }
    LaunchedEffect(ownerMode,ownerUid,ownerGps?.pair,ownerGps?.pairFromCache,ownerGps?.error){
        if(ownerMode&&ownerUid.isNotBlank()&&ownerGps?.pairFromCache==false&&ownerGps?.error==null){
            val gen=ownerGps?.pair?.takeIf{it.driverUid.isNotBlank()}?.generation
            withContext(Dispatchers.IO){observedStore.clearOther(ownerUid,gen)}
        }
    }
    val startPerms=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){_ ->
        error="Rugsatlary barla, soň «Sapara başla» düwmesine bas."
    }
    // Owner listener only while this panel is composed, and only for the owner's own UID.
    LaunchedEffect(ownerMode,ownerUid){ownerGps=null}
    LaunchedEffect(ownerMode,ownerUid,cloud.configured,ownerRefresh,network.revision,foreground){
        ownerGps=ownerGps?.copy(fromCache=true,costFromCache=true,pairFromCache=true)
        if(foreground&&ownerMode&&ownerUid.isNotBlank()&&cloud.configured){
            runCatching{cloud.signIn()}.onSuccess{uid->
                if(uid==ownerUid)cloud.observe(uid).collect { ownerGps=it }
                else{ownerUid="";store.ownerUid("");error="Eýe enjamy täzeden sazlanmaly."}
            }.onFailure{if(it is kotlinx.coroutines.CancellationException)throw it;error="Firebase elýeterli däl."}
        }
    }

    // Verify a remembered driver pairing against server when online; misses due to connection
    // are not treated as verified rejection. Backend denies stale or revoked generations.
    LaunchedEffect(ownerMode,binding,cloud.configured,network.revision,foreground){
        val b=binding
        if(foreground&&!ownerMode&&b!=null&&cloud.configured){
            runCatching{
                val uid=cloud.signIn()
                if(uid!=b.driver){tracker.revokePair(b.owner,b.generation);app.ioScope.launch { CostStore.get(context).cancelPair(b.owner,b.generation);ChatRuntime.revoke(context,b.generation) };store.binding(null);binding=null}
                else{
                    val pair=cloud.refreshDriver(b.owner)
                    if(pair==null||pair.generation!=b.generation||pair.driverUid!=b.driver){
                        tracker.revokePair(b.owner,b.generation);app.ioScope.launch { CostStore.get(context).cancelPair(b.owner,b.generation);ChatRuntime.revoke(context,b.generation) };store.binding(null);binding=null
                    }
                }
            }
        }
    }
    fun operation(action:suspend ()->Unit){
        if(busy)return
        busy=true;error=null
        scope.launch{
            try{action()}catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;error="Baglanyşyk ýa-da ygtyýar tassyklanmady. Interneti we Firebase sazlamasyny barla."}
            finally{busy=false}
        }
    }
    val ownerSample=ownerGps?.sample
    val localSample=status.lastSample.takeIf{status.sharing}
    val mapLat=if(ownerMode)ownerSample?.lat else localSample?.lat
    val mapLon=if(ownerMode)ownerSample?.lon else localSample?.lon
    val mapTime=if(ownerMode)ownerSample?.measuredAtMillis else localSample?.measuredAtMillis
    val mapStop=if(ownerMode)ownerSample?.stoppedSinceMillis else localSample?.stoppedSinceMillis
    val mapDistance=if(ownerMode)ownerSample?.distanceMeters else localSample?.distanceMeters
    val mapSpeed=if(ownerMode)ownerSample?.speedKmh else localSample?.speedKmh
    val mapActive=if(ownerMode)ownerSample?.active==true else status.sharing
    val trusted=if(ownerMode)ownerGps?.fromCache==false && ownerGps?.pairFromCache==false &&
        ownerGps?.error==null && network.reading.validated else status.gpsAvailable
    LaunchedEffect(foreground,mapTime,mapStop,trusted){
        if(foreground)while(true){
            now=System.currentTimeMillis()
            val expiry=(mapTime?:0L)+(if(mapStop!=null)420_001 else 120_001)
            delay((expiry-now).takeIf{it>0}?.coerceAtMost(15_000L)?:15_000L)
        }
    }
    val mapFresh=freshFix(mapActive,trusted,mapTime,mapStop!=null,maxOf(now,System.currentTimeMillis()))
    val validMap=mapLat!=null&&mapLon!=null&&mapLat.isFinite()&&mapLon.isFinite()&&mapLat in -85.05112878..85.05112878&&mapLon in -180.0..180.0&&
        (!ownerMode||(historyPair!=null&&ownerSample?.generation==historyPair.generation&&historyPair.ownerUid==ownerUid&&ownerSample.driverUid==historyPair.driverUid&&ownerSample.ownerUid==ownerUid&&historyPair.driverUid.isNotBlank()))
    LaunchedEffect(validMap,showControl){if(showControl)fullMap=false}
    val authorizedObserved=if(ownerMode&&historyPair?.generation!=null&&historyPair.generation==observedGeneration)observed else emptyList()
    val trackJson=remember(authorizedObserved,ownerSample?.tripId,ownerMode){if(ownerMode)observedRouteJson(authorizedObserved.filter{it.trip==ownerSample?.tripId})else observedRouteJson(emptyList())}
    androidx.activity.compose.BackHandler(showControl){showControl=false}
    if(!showControl){
        val point=if(!validMap)null else if(ownerMode)ownerSample?.let{
            ObservedPoint(it.tripId,it.seq,it.measuredAtMillis,mapLat!!,mapLon!!,it.distanceMeters,mapStop)
        } else localSample?.let{ObservedPoint(it.tripId,it.seq,it.measuredAtMillis,mapLat!!,mapLon!!,it.distanceMeters,mapStop)}
        var previous by remember(ownerMode,point?.trip,historyPair?.generation){mutableStateOf<ObservedPoint?>(null)}
        var direction by remember(ownerMode,point?.trip,historyPair?.generation){mutableStateOf<Double?>(null)}
        LaunchedEffect(point,authorizedObserved.firstOrNull()){
            val prior=if(ownerMode)authorizedObserved.firstOrNull{it.trip==point?.trip&&it.seq<point.seq} else previous
            if(point!=previous || ownerMode) direction=course(prior,point)
            previous=point
        }
        var sheet by rememberSaveable{mutableStateOf(false)}
        val label=when{
            !validMap && status.sharing && !ownerMode->"GPS garaşylýar"
            !validMap->"GPS maglumaty ýok"
            !mapActive->"GPS öçük · soňky nokat"
            !mapFresh->"Soňky belli nokat"
            mapStop!=null->"Duralga"
            (mapSpeed?:0.0)>0->"Hereketde"
            else->"GPS açyk"
        }
        val accent=if(mapFresh&&validMap)mint else gold
        BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFF10191C))){
            val compact=maxHeight<480.dp
            Column(Modifier.fillMaxSize()){
                Box(Modifier.weight(1f)){
                    key(network.revision,ownerMode,historyPair?.generation){
                        OwnerLocationMap(point?.lat,point?.lon,Modifier.fillMaxSize(),
                            course=direction.takeIf{mapFresh},routeJson=if(validMap)trackJson else observedRouteJson(emptyList()),
                            large=true,expanded=fullMap,onExpand={fullMap=!fullMap},
                            controlsTop=if(fullMap)10.dp else 72.dp)
                    }
                    if(!fullMap){
                        Surface(Modifier.fillMaxWidth().padding(10.dp).align(Alignment.TopCenter),
                            shape=RoundedCornerShape(15.dp),color=Color(0xF2213439)){
                            Row(Modifier.padding(horizontal=7.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                                Box(Modifier.size(40.dp).background(Color(0xFF305B49),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
                                    Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=mint)
                                }
                                Column(Modifier.weight(1f).padding(start=8.dp)){
                                    Text(truckName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Text(if(ownerMode)"Ulagyň ýerleşýän ýeri" else "Iş sapary",color=muted,style=MaterialTheme.typography.labelSmall,maxLines=1)
                                }
                                TextButton(onClick={showControl=true},modifier=Modifier.testTag("gps_controls"),contentPadding=PaddingValues(horizontal=6.dp)){
                                    Text(if(ownerMode)"Eýesi" else "Sürüji",color=Color.White,maxLines=1)
                                }
                                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Default.Settings,"Sazlamalar",tint=Color.White)}
                            }
                        }
                        Box(Modifier.align(Alignment.TopStart).padding(start=10.dp,top=125.dp)){
                            Surface(color=Color(0xF2213439),shape=CircleShape){ Text(label,Modifier.padding(horizontal=11.dp,vertical=7.dp),color=accent,style=MaterialTheme.typography.labelSmall) }
                        }
                    }else Surface(Modifier.align(Alignment.BottomCenter).padding(bottom=52.dp),shape=CircleShape,color=panel){
                        Text(label,Modifier.padding(horizontal=14.dp,vertical=8.dp),color=accent,style=MaterialTheme.typography.labelLarge)
                    }
                }
                if(!fullMap)Surface(modifier=Modifier.fillMaxWidth(),color=panel,
                    shape=RoundedCornerShape(topStart=22.dp,topEnd=22.dp)){
                    Column(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                        Box(Modifier.align(Alignment.CenterHorizontally).width(34.dp).height(4.dp).background(muted.copy(alpha=.45f),CircleShape))
                        Row(Modifier.fillMaxWidth().testTag("vehicle_sheet").clickable{sheet=true}.heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                            Box(Modifier.size(40.dp).background(Color(0xFF305447),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
                                Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=mint)
                            }
                            Column(Modifier.weight(1f)){
                                Text(truckName,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(registration.ifBlank{"Şahsy ulag"},color=muted,style=MaterialTheme.typography.labelSmall,maxLines=1)
                            }
                            Pill(label,accent)
                        }
                        if(!compact){
                            HorizontalDivider(color=edge)
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                NavigatorMetric("Tizlik",if(validMap&&mapFresh)number(mapSpeed,0)else "—","km/sag",Modifier.weight(1f),mint)
                                NavigatorMetric("Geçilen ýol",if(validMap)mapDistance?.let{number(it/1000.0,1)}?:"—" else "—","km",Modifier.weight(1f))
                                NavigatorMetric("Duralga",if(validMap)elapsed(mapStop,mapTime?:now)else "—","",Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Text("Soňky GPS: "+if(validMap)stamp(mapTime)else "—",color=muted,style=MaterialTheme.typography.labelSmall,modifier=Modifier.weight(1f))
                                Text(if(network.reading.validated)"Internet bar" else "Internet ýok",color=if(network.reading.validated)mint else gold,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            FilledTonalButton(onClick={if(ownerMode)showHistory=true else showControl=true},modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(8.dp)){
                                Text(if(ownerMode)"Ýol taryhy" else "Sapary sazla")
                            }
                            Button(onClick=onChat,modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(8.dp)){Text("Çat aç")}
                        }
                        if(!compact&&!ownerMode&&status.sharing)Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            OutlinedButton(onClick={tracker.pause();consent=false},modifier=Modifier.weight(1f),contentPadding=PaddingValues(8.dp)){Text("GPS-i öçür")}
                            OutlinedButton(onClick={tracker.finish();consent=false},modifier=Modifier.weight(1f),contentPadding=PaddingValues(8.dp)){Text("Sapary tamamla")}
                        }
                    }
                }
            }
        }
        if(sheet)ModalBottomSheet(onDismissRequest={sheet=false},containerColor=panel){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                Head(truckName)
                if(registration.isNotEmpty())Text(registration,color=muted)
                Pill(label,accent)
                if(validMap){
                    LabelValue("Tizlik",if(mapFresh&&mapSpeed!=null)number(mapSpeed,0)+" km/sag" else "—",mint)
                    LabelValue("Geçilen ýol",mapDistance?.let{number(it/1000.0)+" km"}?:"—")
                    LabelValue("Duralga",elapsed(mapStop,mapTime?:now))
                    LabelValue("Soňky GPS",stamp(mapTime))
                    if(!mapFresh) Text("Bu nokat häzirki ýerleşişi tassyklamaýar.",color=gold)
                } else if(!cloud.configured)Text("Firebase sazlanmady. Ýerleşiş ýygnalmaýar.",color=gold)
                Button(onClick={sheet=false;showControl=true},modifier=Modifier.fillMaxWidth()){Text("Enjamlar we sapar")}
                if(ownerMode&&authorizedObserved.isNotEmpty())TextButton(onClick={sheet=false;showHistory=true}){Text("Ýol taryhy")}
                if(!ownerMode&&status.sharing)Row{
                    TextButton(onClick={tracker.pause();consent=false;sheet=false}){Text("GPS-i öçür")}
                    TextButton(onClick={tracker.finish();consent=false;sheet=false}){Text("Sapary tamamla")}
                }
                TextButton(onClick=onChat){Text("Çaty aç")}
            }
        }
        if(showHistory&&ownerMode)AlertDialog(onDismissRequest={showHistory=false},title={Text("Ýol taryhy")},text={
            LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                item{Text("Diňe eýe enjamynda tassyklanyp görülen nokatlar. Ýitiren aralyklar döredilmeýär.",color=muted,style=MaterialTheme.typography.bodySmall)}
                val groups=authorizedObserved.groupBy{it.trip}.values.sortedByDescending{it.maxOf{p->p.measured}}
                if(groups.isEmpty())item{Text("Tassyklanan taryh ýok")}
                groups.take(30).forEach{points->item{
                    val first=points.minBy{it.measured};val last=points.maxBy{it.measured}
                    Text(stamp(first.measured)+" – "+stamp(last.measured),fontWeight=FontWeight.Bold)
                    Text("Nokatlar: "+points.size+" · "+number(last.distance/1000.0,1)+" km",color=muted)
                }}
            }
        },confirmButton={TextButton(onClick={showHistory=false}){Text("Ýap")}})
        return
    }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={showControl=false}){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Karta dolan")}
                Column(Modifier.weight(1f)){Text(truckName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge);Text("Şahsy ulag",color=muted,style=MaterialTheme.typography.labelSmall)}
                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Filled.Settings,"Sazlamalar")}
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
                SegmentedButton(modifier=Modifier.testTag("atlas_owner"),selected=ownerMode,onClick={if(!ownerMode&&!status.sharing&&!status.starting&&!busy){ownerMode=true;store.mode(true);error=null}},shape=SegmentedButtonDefaults.itemShape(0,2),enabled=ownerMode||(!status.sharing&&!status.starting&&!busy)){Text("Eýe")}
                SegmentedButton(modifier=Modifier.testTag("atlas_driver"),selected=!ownerMode,onClick={if(ownerMode&&!status.sharing&&!status.starting&&!busy){ownerMode=false;store.mode(false);error=null}},shape=SegmentedButtonDefaults.itemShape(1,2),enabled=!ownerMode||(!status.sharing&&!status.starting&&!busy)){Text("Sürüji")}
            }
            Spacer(Modifier.height(6.dp))
            Text(if(ownerMode)"Ulag gözegçiligi" else "Iş sapary",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            if(!cloud.configured)Text("GPS üçin kompaniýanyň Firebase Spark proýekti sazlanmady. Maglumat ýygnalmaýar.",color=gold)
            else Text("GPS diňe iş saparynda, sürüjiniň rugsady bilen.",color=muted,style=MaterialTheme.typography.bodySmall)
        }
        error?.let{message->item{CardBox{Text(message,color=red)}}}
        if(cloud.configured&&ownerMode){
            item{CardBox{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(truckName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text(registration.ifBlank{"Soňky GPS maglumatlary"},color=muted,style=MaterialTheme.typography.bodySmall)
                    }
                }
                val state=ownerGps
                val sample=state?.sample
                if(sample==null){
                    Box(Modifier.fillMaxWidth().height(144.dp).background(Color(0xFF1D282B),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
                        Column(Modifier.padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Text("GPS maglumaty ýok",fontWeight=FontWeight.Bold)
                            Text("Bu ulagyň duran ýerini aňlatmaýar.",color=muted,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }else{
                    val stale=!mapFresh||!validMap
                    Pill(if(!sample.active)"PAÝLAŞMA ÖÇÜK" else if(stale)"KÖNE MAGLUMAT" else "PAÝLAŞMA AÇYK",if(stale)gold else if(sample.active)mint else muted)
                    if(sample.active&&!stale&&sample.stoppedSinceMillis!=null)Text("Ulag dur",color=gold,style=MaterialTheme.typography.labelMedium)
                    else if(sample.active&&!stale&&(sample.speedKmh?:0.0)>0.0)Text("Hereketde",color=mint,style=MaterialTheme.typography.labelMedium)
                    val lat=sample.lat;val lon=sample.lon
                    if(validMap&&lat!=null&&lon!=null&&lat.isFinite()&&lon.isFinite()&&lat in -90.0..90.0&&lon in -180.0..180.0){
                        OutlinedButton(onClick={showControl=false},modifier=Modifier.fillMaxWidth()){Text("Kartany aç")}
                        LabelValue("Soňky koordinat","${number(lat,5)}, ${number(lon,5)}")
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Column(Modifier.weight(1f).background(Color(0xFF11171A),RoundedCornerShape(12.dp)).padding(12.dp)){
                            Text("Tizlik",color=muted)
                            Text(if(stale||!sample.active)"—" else number(sample.speedKmh),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=if(stale)gold else mint)
                            Text("km/sag",color=muted,style=MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f).background(Color(0xFF11171A),RoundedCornerShape(12.dp)).padding(12.dp)){
                            Text("Geçilen ýol",color=muted)
                            Text(number(sample.distanceMeters/1000.0,2),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                            Text("km",color=muted,style=MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text("Tizlik GPS ýa-da iki ölçegiň aralygyndan; ýol GPS boýunça çaklama.",color=muted,style=MaterialTheme.typography.labelSmall)
                    LabelValue("Duran wagty",elapsed(sample.stoppedSinceMillis,sample.measuredAtMillis))
                    LabelValue("Soňky GPS",if(sample.lat==null) "—" else stamp(sample.measuredAtMillis))
                    LabelValue("Serwerde kabul edildi",stamp(sample.receivedAtMillis))
                    LabelValue("Takyklyk",sample.accuracyMeters?.let{number(it)+" m"}?:"—")
                    Text("Öňki koordinat GPS öçürilende hem soňky maglumat hökmünde galyp biler. Kartanyň görünmegi internet çeşmesine bagly.",color=muted,style=MaterialTheme.typography.bodySmall)
                }
                if(state?.error!=null)Text("Firebase baglanyşygy tassyklanmady.",color=gold)
            }}
            item{CardBox{
                Head("Eýe enjamy")
                if(ownerUid.isBlank()){
                    Text("Hasap ýa-da parol gerek däl. Firebase-de bu enjamyň ID-sini kompaniýa bir gezek tassyklamaly.",color=muted)
                    Button(onClick={operation{val uid=cloud.signIn();ownerUid=uid;store.ownerUid(uid);ChatRuntime.init(context)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Eýe ID-sini taýýarla")}
                }else{
                    val pair=ownerGps?.pair
                    if(pair?.driverUid?.isNotBlank()==true){
                        Pill("SÜRÜJI BIRLEŞDIRILDI",mint)
                        TextButton(onClick={confirmRevoke=true}){Text("Birleşmäni aýyr",color=red)}
                    }else Text("Sürüji heniz tassyklanmady.",color=gold)
                    val paired=pair?.driverUid?.isNotBlank()==true
                    if(paired)OutlinedButton(onClick={showPairDetails=!showPairDetails},modifier=Modifier.fillMaxWidth()){
                        Text("Birleşme sazlamalary",Modifier.weight(1f));Text(if(showPairDetails)"−" else "+")
                    }
                    if(!paired||showPairDetails){
                    Text("Eýe ID (diňe Firebase admin üçin)",color=muted,style=MaterialTheme.typography.labelSmall)
                    Text(ownerUid,style=MaterialTheme.typography.bodySmall)
                    Text("Bir gezek Firebase-de gpsControl/owner ýazgysynda ownerUid hökmünde şu ID-ni tassyklamaly.",color=muted,style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={copy(context,"Owner UID",ownerUid)},modifier=Modifier.fillMaxWidth()){Text("ID-ni göçür")}
                    Button(onClick={operation{oneTimeCode=cloud.createOwnerCode();ownerRefresh++;ChatRuntime.init(context)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Bir gezeklik kod döret")}
                    oneTimeCode?.takeIf{it.expiresAtMillis>now && ownerGps?.pair?.driverUid.isNullOrBlank()}?.let{code->
                        Text(code.secret,fontWeight=FontWeight.Bold,color=mint)
                        Text("Möhleti: "+stamp(code.expiresAtMillis),color=muted)
                        OutlinedButton(onClick={copy(context,"One-time pairing code",code.secret)},modifier=Modifier.fillMaxWidth()){Text("Kody göçür")}
                    }
                    }
                }
            }}
            item{CardBox {
                Head("Soňky paýlaşylan çykdajy")
                val c=ownerGps?.cost
                if(c==null)Text("Sürüji entek rugsatly hasap ugratmady.",color=muted)
                else {
                    val v=c.share
                    val result=calculateCost(v.distanceKm,v.consumption,v.fuelPrice,v.roadCosts,v.gross.orEmpty())
                    Pill(if(ownerGps?.costFromCache==true||!network.reading.validated)"SOŇKY BELLI" else "KABUL EDILDI",mint)
                    LabelValue("Jemi çykdajy",result?.total?.let{"${it.toPlainString()} ${v.currency}"}?:"—")
                    LabelValue("Arassa girdeji",result?.net?.let{"${it.toPlainString()} ${v.currency}"}?:"—")
                    LabelValue("Hasaplanan wagt",stamp(v.savedAtMillis))
                    LabelValue("Serwerde kabul edildi",stamp(c.receivedAtMillis))
                }
                if(ownerGps?.costError!=null)Text("Çykdajy sinhronlaşmagy tassyklanmady.",color=gold)
            }}
        }
        if(cloud.configured&&!ownerMode){
            item{CardBox(Color(0xFF172A27)) {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(truckName,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                        Text(registration.ifBlank{"Iş sapary"},color=muted)
                    }
                    Pill(if(status.sharing) "GPS açyk" else if(status.starting) "GARAŞ" else "GPS öçük",if(status.sharing)mint else if(status.starting)gold else muted)
                }
                if(binding==null)Text("GPS açmazdan öň aşakda eýe bilen birleş.",color=gold,style=MaterialTheme.typography.bodySmall)
                if(status.sharing||status.starting){
                    LabelValue("Soňky ölçeg",stamp(status.lastSample?.measuredAtMillis))
                    LabelValue("Garaşýan ýazgylar",status.pendingCount.toString())
                    LabelValue("Geçilen ýol",status.lastSample?.distanceMeters?.let{number(it/1000.0)+" km"}?:"—")
                    OutlinedButton(onClick={tracker.pause();consent=false},modifier=Modifier.fillMaxWidth()){Text("GPS öçür")}
                    Button(onClick={tracker.finish();consent=false},modifier=Modifier.fillMaxWidth()){Text("Sapary tamamla")}
                }else{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(consent,{consent=it})
                        Text("Şu iş saparynda ýerleşýän ýerimi eýe bilen paýlaşmaga razy. Tor ýok wagty saklanan nokatlar soň internet gelende iberilip biler.",style=MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick={
                        val b=binding?:return@Button
                        val p=tracker.prerequisites()
                        if(!p.fineLocationGranted||!p.notificationsAllowed){
                            val permissions=mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)
                            if(Build.VERSION.SDK_INT>=33)permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                            startPerms.launch(permissions.toTypedArray())
                        }else if(!p.gpsEnabled)error="Telefonda GPS-i aç."
                        else if(!p.transportReady)error="Howpsuz baglanyşyk tassyklanmady."
                        else if(!(if(status.notice==DriverNotice.PAUSED)tracker.resumeTrip() else tracker.startTrip(b.owner,b.generation)))error="GPS başlanmady. Rugsatlary we baglanyşygy barla."
                    },enabled=binding!=null&&consent&&!busy&&status.initialized,modifier=Modifier.fillMaxWidth()){
                        Text(if(status.notice==DriverNotice.PAUSED)"GPS-i täzeden aç" else "Sapara başla · GPS aç")
                    }
                    if(status.notice==DriverNotice.PAUSED)OutlinedButton(onClick={tracker.finish();consent=false},modifier=Modifier.fillMaxWidth()){Text("Sapary tamamla")}
                    LabelValue("Garaşýan ýazgylar",status.pendingCount.toString())
                    if(status.droppedCount>0)LabelValue("Saklanyp bilmedik",status.droppedCount.toString(),gold)
                }
                Text(driverNotice(status.notice),color=muted,style=MaterialTheme.typography.bodySmall)
                Text("GPS açyk wagty hemişelik Android bildirişi görünýär. Sürüşden daşary gizlin GPS ýok.",color=muted,style=MaterialTheme.typography.bodySmall)
            }}
            item{CardBox {
                Head("Eýe bilen birleşdir")
                val b=binding
                if(b==null){
                    OutlinedTextField(inputCode,{inputCode=it.take(64)},label={Text("Bir gezeklik kod")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                    Button(onClick={operation{
                        cloud.signIn()
                        val result=cloud.claimCode(inputCode.trim())
                        val new=Binding(result.ownerUid,result.driverUid,result.generation)
                        binding=new;store.binding(new);inputCode="";ChatRuntime.init(context);ChatRuntime.onNetworkRestored(context)
                    }},enabled=!busy&&inputCode.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Howpsuz birleşdir")}
                }else{
                    Pill("BIRLEŞDIRILEN ENJAM",mint)
                    Text("Eýe diňe iş saparynda rugsat berlen GPS maglumatlaryny alyp biler.",color=muted)
                    TextButton(onClick={confirmRevoke=true}){Text("Birleşmäni ýatyr",color=red)}
                }
            }}
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick=onChat,modifier=Modifier.weight(1f)){Text("Çat")}
                OutlinedButton(onClick=onSettings,modifier=Modifier.weight(1f)){Text("Sazlamalar")}
            }
        }
        item{Text("Hakyky elýeterlilik mobil operator, ýurt we rugsatlara bagly. Internet ýok wagty eýe diňe öňki nokady görüp biler.",color=muted,style=MaterialTheme.typography.bodySmall)}
    }
    if(confirmRevoke)AlertDialog(onDismissRequest={confirmRevoke=false},title={Text("Baglanyşygy ýatyrmalymy?")},
        text={Text("Täze GPS paýlaşmasy durar. Sürüji ýatyrsa, iberilmedik nokatlar aýrylar.")},
        confirmButton={TextButton(onClick={
            confirmRevoke=false
            if(ownerMode){
                val gen=ownerGps?.pair?.generation
                operation{if(gen!=null)withContext(Dispatchers.IO){ChatRuntime.revoke(context,gen)}
                    cloud.revoke(ownerUid);withContext(Dispatchers.IO){observedStore.clearOther(ownerUid,null)};oneTimeCode=null;ownerRefresh++}
            }
            else {
                val b=binding
                if(b!=null){
                    tracker.revokePair(b.owner,b.generation)
                    app.ioScope.launch{CostStore.get(context).cancelPair(b.owner,b.generation);ChatRuntime.revoke(context,b.generation)}
                }else tracker.revoke()
                consent=false;store.binding(null);binding=null
                if(b!=null)operation{cloud.revoke(b.owner)}
            }
        }){Text("Ýatyr",color=red)}},
        dismissButton={TextButton(onClick={confirmRevoke=false}){Text("Yza")}})
}
private fun driverNotice(notice:DriverNotice):String=when(notice){
    DriverNotice.IDLE->"GPS öçürilen."
    DriverNotice.STARTING->"GPS başlanýar."
    DriverNotice.WAITING_FIX->"GPS nokady garaşylýar."
    DriverNotice.SHARING->"Rugsatly GPS paýlaşylýar."
    DriverNotice.GPS_UNAVAILABLE->"GPS elýeterli däl."
    DriverNotice.PAUSED->"GPS paýlaşmasy duruzylan."
    DriverNotice.FINISHED->"Sapar tamamlandy."
    DriverNotice.REVOKED->"Rugsat ýatyryldy."
    DriverNotice.INTERRUPTED->"GPS kesildi. Öz eliň bilen täzeden aç."
    DriverNotice.UNPAIRED->"Howpsuz birleşme ýok."
    DriverNotice.PERMISSION_REQUIRED->"GPS/bildiriş rugsady gerek."
    DriverNotice.ERROR->"GPS näsazlygy."
}
