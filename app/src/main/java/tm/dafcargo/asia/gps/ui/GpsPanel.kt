package tm.dafcargo.asia.gps.ui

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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowBack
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
    fun mode(owner:Boolean){p.edit().putString("mode",if(owner)"owner" else "driver").apply()}
    fun ownerUid()=p.getString("owner_uid","").orEmpty()
    fun ownerUid(uid:String){p.edit().putString("owner_uid",uid).apply()}
    fun binding():Binding? {
        val o=p.getString("pair_owner",null)?:return null
        val d=p.getString("pair_driver",null)?:return null
        val g=p.getString("pair_generation",null)?:return null
        return Binding(o,d,g)
    }
    fun binding(b:Binding?){
        val edit=p.edit()
        if(b==null)edit.remove("pair_owner").remove("pair_driver").remove("pair_generation")
        else edit.putString("pair_owner",b.owner).putString("pair_driver",b.driver).putString("pair_generation",b.generation)
        edit.apply()
    }
}
private val mint=Color(0xFF49DFAA)
private val gold=Color(0xFFEDC27A)
private val red=Color(0xFFF0A29B)
private val muted=Color(0xFFA1AFB6)
private val panel=Color(0xFF181E22)
private val edge=Color(0xFF2C363C)

@Composable private fun CardBox(tone:Color=panel,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(tone,RoundedCornerShape(16.dp)).border(1.dp,edge,RoundedCornerShape(16.dp)).padding(12.dp),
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
private fun tr(ru:Boolean,tk:String,rus:String)=if(ru)rus else tk
private fun stamp(ms:Long?):String=if(ms==null||ms<=0)"—" else
    runCatching{Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}.getOrDefault("—")
private fun number(v:Double?,digits:Int=1):String=v?.takeIf{it.isFinite()}?.let{String.format(Locale.ROOT,"%.${digits}f",it)}?:"—"
private fun elapsed(ms:Long?,now:Long,ru:Boolean):String {
    if(ms==null||ms<=0||ms>now)return "—"
    val secs=(now-ms)/1000
    return if(secs<60)"$secs "+tr(ru,"sek","сек") else if(secs<3600)"${secs/60} "+tr(ru,"min","мин")
    else "${secs/3600} "+tr(ru,"sag","ч")+" ${secs%3600/60} "+tr(ru,"min","мин")
}
private fun copy(context:Context,label:String,value:String){context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label,value))}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpsPanel(ru:Boolean,modifier:Modifier=Modifier,onChat:()->Unit={},onSettings:()->Unit={},initialControls:Boolean=false,onExpand:(Boolean)->Unit={},truckName:String="DAF",registration:String=""){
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
        error=tr(ru,"Rugsatlary barla, soň «Sapara başla» düwmesine bas.","Проверьте разрешения, затем нажмите «Начать рейс».")
    }
    // Owner listener only while this panel is composed, and only for the owner's own UID.
    LaunchedEffect(ownerMode,ownerUid){ownerGps=null}
    LaunchedEffect(ownerMode,ownerUid,cloud.configured,ownerRefresh,network.revision,foreground){
        ownerGps=ownerGps?.copy(fromCache=true,costFromCache=true,pairFromCache=true)
        if(foreground&&ownerMode&&ownerUid.isNotBlank()&&cloud.configured){
            runCatching{cloud.signIn()}.onSuccess{uid->
                if(uid==ownerUid)cloud.observe(uid).collect { ownerGps=it }
                else{ownerUid="";store.ownerUid("");error=tr(ru,"Eýe enjamy täzeden sazlanmaly.","Нужно заново настроить устройство владельца.")}
            }.onFailure{if(it is kotlinx.coroutines.CancellationException)throw it;error=tr(ru,"Firebase elýeterli däl.","Firebase недоступен.")}
        }
    }
    LaunchedEffect(ownerMode,foreground){
        if(foreground)while(true){now=System.currentTimeMillis();delay(15_000)}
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
            try{action()}catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;error=tr(ru,"Baglanyşyk ýa-da ygtyýar tassyklanmady. Interneti we Firebase sazlamasyny barla.","Связь или разрешение не подтверждены. Проверьте интернет и настройки Firebase.")}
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
    val mapFresh=mapActive&&mapTime!=null&&now-mapTime in 0..(if(mapStop!=null)420_000L else 120_000L)&&
        (if(ownerMode)ownerGps?.fromCache==false&&ownerGps?.error==null&&network.reading.validated else status.gpsAvailable)
    val validMap=mapLat!=null&&mapLon!=null&&mapLat.isFinite()&&mapLon.isFinite()&&mapLat in -85.05112878..85.05112878&&mapLon in -180.0..180.0&&
        (!ownerMode||(historyPair!=null&&ownerSample?.generation==historyPair.generation&&historyPair.ownerUid==ownerUid))
    LaunchedEffect(validMap,showControl){if(!validMap||showControl)fullMap=false}
    val authorizedObserved=if(ownerMode&&historyPair?.generation!=null&&historyPair.generation==observedGeneration)observed else emptyList()
    val trackJson=remember(authorizedObserved,ownerSample?.tripId,ownerMode){if(ownerMode)observedRouteJson(authorizedObserved.filter{it.trip==ownerSample?.tripId})else observedRouteJson(emptyList())}
    if(validMap&&!showControl){
        Column(modifier.fillMaxSize().background(Color(0xFF11181B))){
            if(!fullMap)Row(Modifier.fillMaxWidth().background(Color(0xFF203035)).padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Box(Modifier.size(40.dp).background(Color(0xFF2B463A),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=mint)}
                Column(Modifier.weight(1f)){Text(truckName,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(if(ownerMode)tr(ru,"Ulagyň ýerleşýän ýeri","Местоположение машины")else tr(ru,"Iş sapary","Рабочий рейс"),color=muted,style=MaterialTheme.typography.labelSmall)}
                TextButton(onClick={showControl=true}){Text(if(ownerMode)tr(ru,"Eýe","Владелец")else tr(ru,"Sürüji","Водитель"))}
                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Filled.Settings,tr(ru,"Sazlamalar","Настройки"))}
            }
            Box(Modifier.weight(1f).fillMaxWidth()){
                key(network.revision){OwnerLocationMap(mapLat!!,mapLon!!,Modifier.fillMaxSize(),russian=ru,routeJson=trackJson,large=true,onExpand={fullMap=!fullMap})}
                Box(Modifier.align(Alignment.TopStart).padding(start=10.dp,top=65.dp)){
                    Pill(if(!mapActive)tr(ru,"GPS ÖÇÜK","GPS ВЫКЛ")else if(!mapFresh)tr(ru,"SOŇKY BELLI NOKAT","ПОСЛЕДНЯЯ ТОЧКА")else tr(ru,"GPS AÇYK","GPS ВКЛ"),if(mapFresh)mint else gold)
                }
            }
            if(!fullMap)Column(Modifier.fillMaxWidth().background(Color(0xFF1C292E),RoundedCornerShape(topStart=23.dp,topEnd=23.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text(truckName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge);Text(registration.ifBlank{tr(ru,"Şahsy ulag","Личная машина")},color=muted,style=MaterialTheme.typography.labelSmall)}
                    Pill(if(!mapActive)tr(ru,"GPS ÖÇÜK","GPS ВЫКЛ")else if(!mapFresh)tr(ru,"KÖNE MAGLUMAT","УСТАРЕЛО")else if(mapStop!=null)tr(ru,"Duralga","Стоянка")else if(mapSpeed!=null&&mapSpeed>0)tr(ru,"Hereketde","В движении")else tr(ru,"Ýagdaý näbelli","Состояние неизвестно"),if(mapFresh)mint else gold)
                }
                HorizontalDivider(color=edge)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Column(Modifier.weight(1f)){Text(tr(ru,"Tizlik","Скорость"),color=muted,style=MaterialTheme.typography.labelSmall);Text(if(mapFresh)number(mapSpeed,0)else "—",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.headlineMedium,color=mint);Text("km/h",color=muted,style=MaterialTheme.typography.labelSmall)}
                    Column(Modifier.weight(1f)){Text(tr(ru,"Geçilen ýol","Пробег"),color=muted,style=MaterialTheme.typography.labelSmall);Text(mapDistance?.let{number(it/1000.0,1)}?:"—",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.headlineMedium);Text("km",color=muted,style=MaterialTheme.typography.labelSmall)}
                    Column(Modifier.weight(1f)){Text(tr(ru,"Duralga","Стоянка"),color=muted,style=MaterialTheme.typography.labelSmall);Text(elapsed(mapStop,mapTime?:now,ru),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)}
                }
                Text(tr(ru,"Soňky GPS: ","Последний GPS: ")+stamp(mapTime),color=muted,style=MaterialTheme.typography.bodySmall)
                if(!mapFresh)Text(tr(ru,"Soňky belli nokat; häzirki tizlik görkezilmeýär.","Последняя точка; текущая скорость неизвестна."),color=gold,style=MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton(onClick={if(ownerMode)showHistory=true else showControl=true},modifier=Modifier.weight(1f)){Text(if(ownerMode)tr(ru,"Ýol taryhy","История")else tr(ru,"Sapary sazla","Рейс"))}
                    Button(onClick=onChat,modifier=Modifier.weight(1f)){Text(tr(ru,"Çat aç","Открыть чат"))}
                }
                if(!ownerMode){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton(onClick={tracker.pause();consent=false},modifier=Modifier.weight(1f)){Text(tr(ru,"GPS öçür","Выключить GPS"))}
                    OutlinedButton(onClick={tracker.finish();consent=false},modifier=Modifier.weight(1f)){Text(tr(ru,"Sapar gutar","Завершить рейс"))}
                }}
            }
        }
        if(showHistory&&ownerMode)AlertDialog(onDismissRequest={showHistory=false},title={Text(tr(ru,"Ýol taryhy","История пути"))},text={
            LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                item{Text(tr(ru,"Diňe eýe enjamynda tassyklanyp görülen nokatlar. Ýitiren aralyklar döredilmeýär.","Только подтверждённые точки, полученные владельцем. Пропуски не восстанавливаются."),color=muted,style=MaterialTheme.typography.bodySmall)}
                val groups=authorizedObserved.groupBy{it.trip}.values.sortedByDescending{it.maxOf{p->p.measured}}
                if(groups.isEmpty())item{Text(tr(ru,"Tassyklanan taryh ýok","Нет подтверждённой истории"))}
                groups.take(30).forEach{points->item{
                    val first=points.minBy{it.measured};val last=points.maxBy{it.measured}
                    Text(stamp(first.measured)+" – "+stamp(last.measured),fontWeight=FontWeight.Bold)
                    Text(tr(ru,"Nokatlar: ","Точек: ")+points.size+" · "+number(last.distance/1000.0,1)+" km",color=muted)
                }}
            }
        },confirmButton={TextButton(onClick={showHistory=false}){Text(tr(ru,"Ýap","Закрыть"))}})
        return
    }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                if(validMap&&showControl)IconButton(onClick={showControl=false}){Icon(Icons.Filled.ArrowBack,tr(ru,"Karta dolan","На карту"))}
                Column(Modifier.weight(1f)){Text("DAF",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge);Text(tr(ru,"Şahsy ulag","Личная машина"),color=muted,style=MaterialTheme.typography.labelSmall)}
                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Filled.Settings,tr(ru,"Sazlamalar","Настройки"))}
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
                SegmentedButton(modifier=Modifier.testTag("atlas_owner"),selected=ownerMode,onClick={if(!ownerMode&&!status.sharing&&!status.starting&&!busy){ownerMode=true;store.mode(true);error=null}},shape=SegmentedButtonDefaults.itemShape(0,2),enabled=ownerMode||(!status.sharing&&!status.starting&&!busy)){Text(tr(ru,"Eýe","Владелец"))}
                SegmentedButton(modifier=Modifier.testTag("atlas_driver"),selected=!ownerMode,onClick={if(ownerMode&&!status.sharing&&!status.starting&&!busy){ownerMode=false;store.mode(false);error=null}},shape=SegmentedButtonDefaults.itemShape(1,2),enabled=!ownerMode||(!status.sharing&&!status.starting&&!busy)){Text(tr(ru,"Sürüji","Водитель"))}
            }
            Spacer(Modifier.height(6.dp))
            Text(if(ownerMode)tr(ru,"Ulag gözegçiligi","Контроль машины") else tr(ru,"Iş sapary","Рабочий рейс"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            if(!cloud.configured)Text(tr(ru,"GPS üçin kompaniýanyň Firebase Spark proýekti sazlanmady. Maglumat ýygnalmaýar.","Проект Firebase Spark компании не настроен. GPS не собирается."),color=gold)
            else Text(tr(ru,"GPS diňe iş saparynda, sürüjiniň rugsady bilen.","GPS только в рабочем рейсе с согласия водителя."),color=muted,style=MaterialTheme.typography.bodySmall)
        }
        error?.let{message->item{CardBox{Text(message,color=red)}}}
        if(cloud.configured&&ownerMode){
            item{CardBox{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(truckName,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text(registration.ifBlank{tr(ru,"Soňky GPS maglumatlary","Последние данные GPS")},color=muted,style=MaterialTheme.typography.bodySmall)
                    }
                }
                val state=ownerGps
                val sample=state?.sample
                if(sample==null){
                    Box(Modifier.fillMaxWidth().height(144.dp).background(Color(0xFF1D282B),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
                        Column(Modifier.padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Text(tr(ru,"GPS maglumaty ýok","Нет GPS-данных"),fontWeight=FontWeight.Bold)
                            Text(tr(ru,"Bu ulagyň duran ýerini aňlatmaýar.","Это не означает, что машина стоит."),color=muted,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }else{
                    val ageLimit=if(sample.stoppedSinceMillis!=null)420_000 else 120_000
                    val stale=!network.reading.validated||state?.fromCache==true||now-sample.measuredAtMillis>ageLimit||sample.measuredAtMillis>now+60_000
                    Pill(if(!sample.active)tr(ru,"PAÝLAŞMA OFF","ПЕРЕДАЧА OFF") else if(stale)tr(ru,"KÖNE MAGLUMAT","УСТАРЕВШИЕ ДАННЫЕ") else tr(ru,"PAÝLAŞMA AÇYK","ПЕРЕДАЧА ВКЛЮЧЕНА"),if(stale)gold else if(sample.active)mint else muted)
                    if(sample.active&&!stale&&sample.stoppedSinceMillis!=null)Text(tr(ru,"Ulag dur","Стоянка"),color=gold,style=MaterialTheme.typography.labelMedium)
                    else if(sample.active&&!stale&&(sample.speedKmh?:0.0)>0.0)Text(tr(ru,"Hereketde","В движении"),color=mint,style=MaterialTheme.typography.labelMedium)
                    val lat=sample.lat;val lon=sample.lon
                    if(lat!=null&&lon!=null&&lat.isFinite()&&lon.isFinite()&&lat in -90.0..90.0&&lon in -180.0..180.0){
                        OutlinedButton(onClick={showControl=false},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Kartany aç","Открыть карту"))}
                        LabelValue(tr(ru,"Soňky koordinat","Последняя координата"),"${number(lat,5)}, ${number(lon,5)}")
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Column(Modifier.weight(1f).background(Color(0xFF11171A),RoundedCornerShape(12.dp)).padding(12.dp)){
                            Text(tr(ru,"Tizlik","Скорость"),color=muted)
                            Text(if(stale||!sample.active)"—" else number(sample.speedKmh),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=if(stale)gold else mint)
                            Text("km/h",color=muted,style=MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f).background(Color(0xFF11171A),RoundedCornerShape(12.dp)).padding(12.dp)){
                            Text(tr(ru,"Geçilen ýol","Пробег"),color=muted)
                            Text(number(sample.distanceMeters/1000.0,2),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                            Text("km",color=muted,style=MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(tr(ru,"Tizlik GPS ýa-da iki ölçegiň aralygyndan; ýol GPS boýunça çaklama.","Скорость GPS или оценка по двум точкам; пробег приблизительный."),color=muted,style=MaterialTheme.typography.labelSmall)
                    LabelValue(tr(ru,"Duran wagty","Время стоянки"),elapsed(sample.stoppedSinceMillis,sample.measuredAtMillis,ru))
                    LabelValue(tr(ru,"Soňky GPS","Последний GPS"),if(sample.lat==null) "—" else stamp(sample.measuredAtMillis))
                    LabelValue(tr(ru,"Serwerde kabul edildi","Получено сервером"),stamp(sample.receivedAtMillis))
                    LabelValue(tr(ru,"Takyklyk","Точность"),sample.accuracyMeters?.let{number(it)+" m"}?:"—")
                    Text(tr(ru,"Öňki koordinat GPS öçürilende hem soňky maglumat hökmünde galyp biler. Kartanyň görünmegi internet çeşmesine bagly.","Последняя координата может оставаться после выключения GPS. Карта зависит от доступности сети."),color=muted,style=MaterialTheme.typography.bodySmall)
                }
                if(state?.error!=null)Text(tr(ru,"Firebase baglanyşygy tassyklanmady.","Связь с Firebase не подтверждена."),color=gold)
            }}
            item{CardBox{
                Head(tr(ru,"Eýe enjamy","Устройство владельца"))
                if(ownerUid.isBlank()){
                    Text(tr(ru,"Hasap ýa-da parol gerek däl. Firebase-de bu enjamyň ID-sini kompaniýa bir gezek tassyklamaly.","Без аккаунта и пароля. Компания один раз подтверждает ID устройства в Firebase."),color=muted)
                    Button(onClick={operation{val uid=cloud.signIn();ownerUid=uid;store.ownerUid(uid);ChatRuntime.init(context)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Eýe ID-sini taýýarla","Получить ID владельца"))}
                }else{
                    val pair=ownerGps?.pair
                    if(pair?.driverUid?.isNotBlank()==true){
                        Pill(tr(ru,"SÜRÜJI BIRLEŞDIRILDI","ВОДИТЕЛЬ ПОДКЛЮЧЁН"),mint)
                        TextButton(onClick={confirmRevoke=true}){Text(tr(ru,"Birleşmäni aýyr","Отозвать подключение"),color=red)}
                    }else Text(tr(ru,"Sürüji heniz tassyklanmady.","Водитель пока не подтверждён."),color=gold)
                    val paired=pair?.driverUid?.isNotBlank()==true
                    if(paired)OutlinedButton(onClick={showPairDetails=!showPairDetails},modifier=Modifier.fillMaxWidth()){
                        Text(tr(ru,"Birleşme sazlamalary","Настройки подключения"),Modifier.weight(1f));Text(if(showPairDetails)"−" else "+")
                    }
                    if(!paired||showPairDetails){
                    Text(tr(ru,"Eýe ID (diňe Firebase admin üçin)","ID владельца (только для администратора Firebase)"),color=muted,style=MaterialTheme.typography.labelSmall)
                    Text(ownerUid,style=MaterialTheme.typography.bodySmall)
                    Text(tr(ru,"Bir gezek Firebase-de gpsControl/owner ýazgysynda ownerUid hökmünde şu ID-ni tassyklamaly.","Один раз подтвердите этот ID в Firebase: gpsControl/owner, поле ownerUid."),color=muted,style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={copy(context,"Owner UID",ownerUid)},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"ID-ni göçür","Копировать ID"))}
                    Button(onClick={operation{oneTimeCode=cloud.createOwnerCode();ownerRefresh++;ChatRuntime.init(context)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Bir gezeklik kod döret","Создать одноразовый код"))}
                    oneTimeCode?.takeIf{it.expiresAtMillis>now && ownerGps?.pair?.driverUid.isNullOrBlank()}?.let{code->
                        Text(code.secret,fontWeight=FontWeight.Bold,color=mint)
                        Text(tr(ru,"Möhleti: ","Действует до: ")+stamp(code.expiresAtMillis),color=muted)
                        OutlinedButton(onClick={copy(context,"One-time pairing code",code.secret)},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Kody göçür","Копировать код"))}
                    }
                    }
                }
            }}
            item{CardBox {
                Head(tr(ru,"Soňky paýlaşylan çykdajy","Последний переданный расчёт"))
                val c=ownerGps?.cost
                if(c==null)Text(tr(ru,"Sürüji entek rugsatly hasap ugratmady.","Водитель ещё не отправил расчёт."),color=muted)
                else {
                    val v=c.share
                    val result=calculateCost(v.distanceKm,v.consumption,v.fuelPrice,v.roadCosts,v.gross.orEmpty())
                    Pill(if(ownerGps?.costFromCache==true||!network.reading.validated)tr(ru,"SOŇKY BELLI","ПОСЛЕДНИЕ ДАННЫЕ") else tr(ru,"KABUL EDILDI","ПОЛУЧЕНО"),mint)
                    LabelValue(tr(ru,"Jemi çykdajy","Всего расходы"),result?.total?.let{"${it.toPlainString()} ${v.currency}"}?:"—")
                    LabelValue(tr(ru,"Arassa girdeji","Чистая выручка"),result?.net?.let{"${it.toPlainString()} ${v.currency}"}?:"—")
                    LabelValue(tr(ru,"Hasaplanan wagt","Время расчёта"),stamp(v.savedAtMillis))
                    LabelValue(tr(ru,"Serwerde kabul edildi","Получено сервером"),stamp(c.receivedAtMillis))
                }
                if(ownerGps?.costError!=null)Text(tr(ru,"Çykdajy sinhronlaşmagy tassyklanmady.","Синхронизация расходов не подтверждена."),color=gold)
            }}
        }
        if(cloud.configured&&!ownerMode){
            item{CardBox(Color(0xFF172A27)) {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(truckName,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                        Text(registration.ifBlank{tr(ru,"Iş sapary","Рабочий рейс")},color=muted)
                    }
                    Pill(if(status.sharing) "GPS ON" else if(status.starting) tr(ru,"GARAŞ","ОЖИДАНИЕ") else "GPS OFF",if(status.sharing)mint else if(status.starting)gold else muted)
                }
                if(binding==null)Text(tr(ru,"GPS açmazdan öň aşakda eýe bilen birleş.","Перед запуском GPS подключитесь к владельцу ниже."),color=gold,style=MaterialTheme.typography.bodySmall)
                if(status.sharing||status.starting){
                    LabelValue(tr(ru,"Soňky ölçeg","Последнее измерение"),stamp(status.lastSample?.measuredAtMillis))
                    LabelValue(tr(ru,"Garaşýan ýazgylar","Записи в очереди"),status.pendingCount.toString())
                    LabelValue(tr(ru,"Geçilen ýol","Пробег"),status.lastSample?.distanceMeters?.let{number(it/1000.0)+" km"}?:"—")
                    OutlinedButton(onClick={tracker.pause();consent=false},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"GPS öçür","Выключить GPS"))}
                    Button(onClick={tracker.finish();consent=false},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Sapary tamamla","Завершить рейс"))}
                }else{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(consent,{consent=it})
                        Text(tr(ru,"Şu iş saparynda ýerleşýän ýerimi eýe bilen paýlaşmaga razy. Offline nokatlar soň internet gelende iberilip biler.","Согласен передавать владельцу местоположение в этом рабочем рейсе. Офлайн-точки могут быть отправлены позже."),style=MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick={
                        val b=binding?:return@Button
                        val p=tracker.prerequisites()
                        if(!p.fineLocationGranted||!p.notificationsAllowed){
                            val permissions=mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)
                            if(Build.VERSION.SDK_INT>=33)permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                            startPerms.launch(permissions.toTypedArray())
                        }else if(!p.gpsEnabled)error=tr(ru,"Telefonda GPS-i aç.","Включите GPS на телефоне.")
                        else if(!p.transportReady)error=tr(ru,"Howpsuz baglanyşyk tassyklanmady.","Безопасная связь не подтверждена.")
                        else if(!(if(status.notice==DriverNotice.PAUSED)tracker.resumeTrip() else tracker.startTrip(b.owner,b.generation)))error=tr(ru,"GPS başlanmady. Rugsatlary we baglanyşygy barla.","GPS не запущен. Проверьте разрешения и связь.")
                    },enabled=binding!=null&&consent&&!busy&&status.initialized,modifier=Modifier.fillMaxWidth()){
                        Text(if(status.notice==DriverNotice.PAUSED)tr(ru,"GPS-i täzeden aç","Возобновить GPS") else tr(ru,"Sapara başla · GPS aç","Начать рейс · включить GPS"))
                    }
                    if(status.notice==DriverNotice.PAUSED)OutlinedButton(onClick={tracker.finish();consent=false},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Sapary tamamla","Завершить рейс"))}
                    LabelValue(tr(ru,"Garaşýan ýazgylar","Записи в очереди"),status.pendingCount.toString())
                    if(status.droppedCount>0)LabelValue(tr(ru,"Saklanyp bilmedik","Не сохранено"),status.droppedCount.toString(),gold)
                }
                Text(driverNotice(status.notice,ru),color=muted,style=MaterialTheme.typography.bodySmall)
                Text(tr(ru,"GPS ON wagty hemişelik Android bildirişi görünýär. Sürüşden daşary gizlin GPS ýok.","При включённом GPS видимо постоянное уведомление Android. Скрытого GPS вне рейса нет."),color=muted,style=MaterialTheme.typography.bodySmall)
            }}
            item{CardBox {
                Head(tr(ru,"Eýe bilen birleşdir","Связь с владельцем"))
                val b=binding
                if(b==null){
                    OutlinedTextField(inputCode,{inputCode=it.take(64)},label={Text(tr(ru,"Bir gezeklik kod","Одноразовый код"))},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                    Button(onClick={operation{
                        cloud.signIn()
                        val result=cloud.claimCode(inputCode.trim())
                        val new=Binding(result.ownerUid,result.driverUid,result.generation)
                        binding=new;store.binding(new);inputCode="";ChatRuntime.init(context);ChatRuntime.onNetworkRestored(context)
                    }},enabled=!busy&&inputCode.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Howpsuz birleşdir","Подключить безопасно"))}
                }else{
                    Pill(tr(ru,"BIRLEŞDIRILEN ENJAM","ПОДКЛЮЧЁННОЕ УСТРОЙСТВО"),mint)
                    Text(tr(ru,"Eýe diňe iş saparynda rugsat berlen GPS maglumatlaryny alyp biler.","Владелец получает GPS только в разрешённом рабочем рейсе."),color=muted)
                    TextButton(onClick={confirmRevoke=true}){Text(tr(ru,"Birleşmäni ýatyr","Разорвать связь"),color=red)}
                }
            }}
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick=onChat,modifier=Modifier.weight(1f)){Text(tr(ru,"Çat","Чат"))}
                OutlinedButton(onClick=onSettings,modifier=Modifier.weight(1f)){Text(tr(ru,"Sazlamalar","Настройки"))}
            }
        }
        item{Text(tr(ru,"Hakyky elýeterlilik mobil operator, ýurt we rugsatlara bagly. Internet ýok wagty eýe diňe öňki nokady görüp biler.","Доступность зависит от страны, оператора и разрешений. Без интернета владелец может видеть только последнюю полученную точку."),color=muted,style=MaterialTheme.typography.bodySmall)}
    }
    if(confirmRevoke)AlertDialog(onDismissRequest={confirmRevoke=false},title={Text(tr(ru,"Baglanyşygy ýatyrmalymy?","Разорвать подключение?"))},
        text={Text(tr(ru,"Täze GPS paýlaşmasy durar. Sürüji ýatyrsa, iberilmedik nokatlar aýrylar.","Новая передача GPS прекращается. При отзыве водителем неотправленные точки удаляются."))},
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
        }){Text(tr(ru,"Ýatyr","Отозвать"),color=red)}},
        dismissButton={TextButton(onClick={confirmRevoke=false}){Text(tr(ru,"Yza","Назад"))}})
}
private fun driverNotice(notice:DriverNotice,ru:Boolean):String=when(notice){
    DriverNotice.IDLE->tr(ru,"GPS öçürilen.","GPS выключен.")
    DriverNotice.STARTING->tr(ru,"GPS başlanýar.","GPS запускается.")
    DriverNotice.WAITING_FIX->tr(ru,"GPS nokady garaşylýar.","Ожидание GPS-координаты.")
    DriverNotice.SHARING->tr(ru,"Rugsatly GPS paýlaşylýar.","GPS передаётся с согласия.")
    DriverNotice.GPS_UNAVAILABLE->tr(ru,"GPS elýeterli däl.","GPS недоступен.")
    DriverNotice.PAUSED->tr(ru,"GPS paýlaşmasy duruzylan.","Передача GPS приостановлена.")
    DriverNotice.FINISHED->tr(ru,"Sapar tamamlandy.","Рейс завершён.")
    DriverNotice.REVOKED->tr(ru,"Rugsat ýatyryldy.","Согласие отозвано.")
    DriverNotice.INTERRUPTED->tr(ru,"GPS kesildi. Öz eliň bilen täzeden aç.","GPS прерван. Запустите вручную.")
    DriverNotice.UNPAIRED->tr(ru,"Howpsuz birleşme ýok.","Нет безопасного подключения.")
    DriverNotice.PERMISSION_REQUIRED->tr(ru,"GPS/bildiriş rugsady gerek.","Нужно разрешение GPS/уведомлений.")
    DriverNotice.ERROR->tr(ru,"GPS näsazlygy.","Ошибка GPS.")
}
