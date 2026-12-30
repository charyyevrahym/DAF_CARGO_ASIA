package tm.dafcargo.asia

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tm.dafcargo.asia.gps.ui.GpsPanel
import tm.dafcargo.asia.gps.ui.CargoApplication
import tm.dafcargo.asia.gps.DriverTracker
import tm.dafcargo.asia.cost.*
import tm.dafcargo.asia.network.NetworkStrip
import tm.dafcargo.asia.chat.ChatPanel
import tm.dafcargo.asia.chat.ChatRuntime
import tm.dafcargo.asia.chat.currentChatPoint
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Bg=Color(0xFF0E1215)
private val Panel=Color(0xFF181E22)
private val Raised=Color(0xFF232B30)
private val Border=Color(0xFF2C363C)
private val Mint=Color(0xFF49DFAA)
private val Gold=Color(0xFFEDC27A)
private val Text=Color(0xFFF2F6F7)
private val Muted=Color(0xFFA1AFB6)
private val Red=Color(0xFFF0A29B)
private val Dark=darkColorScheme(primary=Mint,onPrimary=Color(0xFF0B241A),secondary=Gold,
    background=Bg,onBackground=Text,surface=Panel,onSurface=Text,surfaceVariant=Raised,onSurfaceVariant=Muted,outline=Border,error=Red,primaryContainer=Color(0xFF143329),onPrimaryContainer=Mint,secondaryContainer=Raised,onSecondaryContainer=Text)
private class L(val ru:Boolean){fun t(tk:String,rus:String)=if(ru)rus else tk}
private enum class Page{SEARCH,SOURCES,GPS,CHAT,FAVORITES,COST,SETTINGS}
class MainActivity:ComponentActivity(){
    private var chatRequest by mutableIntStateOf(0)
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        if(intent.getBooleanExtra("open_chat",false))chatRequest++
    }
    override fun onStart(){
        super.onStart();ChatRuntime.refreshOnForeground(this)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.rgb(14,18,21)))
        setContent { MaterialTheme(colorScheme=Dark, shapes=Shapes(extraSmall=RoundedCornerShape(6.dp),small=RoundedCornerShape(10.dp),medium=RoundedCornerShape(14.dp),large=RoundedCornerShape(16.dp),extraLarge=RoundedCornerShape(20.dp))) { CargoApp(intent?.getBooleanExtra("open_chat",false)==true,chatRequest) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CargoApp(openChat:Boolean=false,chatRequest:Int=0){
    val context=LocalContext.current
    val store=remember{DriverStore(context)}
    val dao=remember{CargoDb.get(context).freight()}
    val scope=rememberCoroutineScope()
    val snackbar=remember { SnackbarHostState() }
    var ru by rememberSaveable { mutableStateOf(store.russian()) }
    val l=L(ru)
    var page by rememberSaveable { mutableStateOf(if(openChat)Page.CHAT else Page.GPS) }
    LaunchedEffect(chatRequest){if(chatRequest>0)page=Page.CHAT}
    var profile by remember { mutableStateOf(store.load()) }
    var filter by remember { mutableStateOf(SearchFilter()) }
    var offerFilter by remember{mutableStateOf(LocalOfferFilter())}
    var near by remember{mutableStateOf<NearPickup?>(null)}
    var nearExpired by remember{mutableStateOf(false)}
    var nearLoading by remember{mutableStateOf(false)}
    var nearDistances by remember{mutableStateOf<Map<String,Double>>(emptyMap())}
    var locating by remember{mutableStateOf(false)}
    var nearJob by remember{mutableStateOf<Job?>(null)}
    var nearRadius by remember{mutableStateOf("200")}
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val foreground=lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val driverSearchMode=remember(page){context.getSharedPreferences("cargo_gps_ui",android.content.Context.MODE_PRIVATE).getString("mode","driver")!="owner"}
    var shareId by remember{mutableStateOf<String?>(null)}
    LaunchedEffect(page){if(page!=Page.CHAT)shareId=null}
    DisposableEffect(page,foreground){
        onDispose{nearJob?.cancel();nearJob=null;near=null;nearExpired=false;locating=false;nearDistances=emptyMap()}
    }
    LaunchedEffect(near){
        val n=near?:return@LaunchedEffect
        delay((n.expiresAt-System.currentTimeMillis()).coerceAtLeast(0L))
        nearExpired=true;nearDistances=emptyMap()
    }
    val gpsPerm=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        scope.launch{snackbar.showSnackbar(l.t("GPS rugsadyny barla; golaý ýük düwmesine täzeden bas.","Проверьте разрешение GPS и снова нажмите поиск рядом."))}
    }
    var extraFilters by rememberSaveable { mutableStateOf(false) }
    val all by dao.observe().collectAsStateWithLifecycle(initialValue=emptyList())
    val watch by dao.watchFlow().collectAsStateWithLifecycle(initialValue=null)
    var showAdd by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<FreightRecord?>(null) }
    var costFreight by remember { mutableStateOf<Freight?>(null) }
    var showDella by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val importPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) scope.launch {
            importing=true
            val result=runCatching {
                val records=withContext(Dispatchers.IO){
                    val txt=context.contentResolver.openInputStream(uri)?.use { CompanyImport.read(it) }
                        ?:throw IllegalArgumentException("File unavailable")
                    CompanyImport.parse(txt,true,today(),System.currentTimeMillis()).map { FreightRecord.from(it) }
                }
                val inserted=dao.insertBatch(records).count { it!=-1L }
                if(inserted>0 && dao.watch()?.enabled==true)LocalAlerts.check(context)
                inserted
            }
            importing=false
            snackbar.showSnackbar(result.fold(
                {l.t("Täze ýazgy: $it","Новых записей: $it")},
                {l.t("Faýl nädogry ýa-da möhleti geçen ýazgy bar. Hiç zat goşulmady.","Неверный файл или просроченная запись. Ничего не добавлено.")}
            ))
        }
    }
    val notification=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(!granted) scope.launch{snackbar.showSnackbar(l.t("Bildiriş rugsady berilmedi","Разрешение на уведомления не дано"))}
        else LocalAlerts.check(context)
    }
    fun open(url:String){
        val valid=safeHttpsUrl(url)?:return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(valid))) }.onFailure{
            scope.launch{snackbar.showSnackbar(l.t("Brauzer açylmady","Не удалось открыть браузер"))}
        }
    }
    LaunchedEffect(Unit){
        dao.purge(today().toString())
        if(dao.watch()?.enabled==true)LocalAlerts.schedule(context)
    }
    val valid=filter.valid()
    val date=today()
    val active=remember(all,date){all.filter{!it.domain().expired(date)}}
    LaunchedEffect(near,active,nearExpired){
        nearDistances=emptyMap();nearLoading=false
        val point=near?:return@LaunchedEffect
        if(nearExpired||!point.valid(System.currentTimeMillis()))return@LaunchedEffect
        nearLoading=true
        try{
        nearDistances=withContext(Dispatchers.IO){
            val indices=mutableMapOf<String,CityIndex?>()
            active.mapNotNull{row->
                val index=if(indices.containsKey(row.fromCountry))indices[row.fromCountry] else {
                    val loaded=if(row.fromCountry in listOf("TM","IR","TJ","UZ","KZ","KG","AF","PK","CN","AZ","TR"))runCatching{
                        context.assets.open("geonames/"+row.fromCountry+".tsv").use{stream->CityIndex.read(stream.reader(Charsets.UTF_8))}
                    }.getOrNull() else null
                    indices[row.fromCountry]=loaded;loaded
                }
                index?.find(row.fromCity)?.let{point.point.kmTo(it)}?.let{row.id to it}
            }.toMap()
        }
        }finally{nearLoading=false}
    }
    val radius=nearRadius.toDoubleOrNull()?.takeIf{it.isFinite()&&it in 1.0..500.0}
    val matched=remember(active,filter,date,offerFilter,near,nearDistances,radius,nearExpired){
        val rows=active.filter{row->row.domain().let{it.eligible(filter,date)&&offerFilter.accepts(it)}}
        if(near==null)rows else if(nearExpired)emptyList() else rows.filter{row->radius!=null&&(nearDistances[row.id]?:Double.POSITIVE_INFINITY)<=radius}.sortedBy{nearDistances[it.id]}
    }
    val selected=remember(active){active.filter{it.favorite}}
    val navs=listOf(Triple(Page.SEARCH,Icons.Outlined.Search,l.t("Gözleg","Поиск")),
        Triple(Page.GPS,ImageVector.vectorResource(R.drawable.ic_gps),l.t("GPS","GPS")),
        Triple(Page.CHAT,ImageVector.vectorResource(R.drawable.ic_chat),l.t("Çat","Чат")),
        Triple(Page.COST,ImageVector.vectorResource(R.drawable.ic_calculate),l.t("Çykdajy","Расходы")),
        Triple(Page.SETTINGS,Icons.Outlined.Settings,l.t("Sazlama","Настройки")))
    Scaffold(containerColor=Bg,snackbarHost={SnackbarHost(snackbar)},topBar={
        Column {
        Row(Modifier.fillMaxWidth().background(Bg).statusBarsPadding().padding(horizontal=16.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(36.dp).background(Color(0xFF1B3D33),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
                Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=Mint,modifier=Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(start=11.dp)){
                Text("DAF CARGO ASIA",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                Text(l.t("Ulag dolandyryşy","Управление рейсом"),style=MaterialTheme.typography.labelSmall,color=Muted)
            }
            TextButton(onClick={ru=!ru;store.language(ru)},modifier=Modifier.testTag("atlas_language")) { Text(if(ru)"TM" else "RU",fontWeight=FontWeight.Bold) }
        }
        NetworkStrip(ru)
        }
    },bottomBar={
        NavigationBar(containerColor=Color(0xFF151C21),tonalElevation=0.dp){
            navs.forEach{(p,icon,name)->
                NavigationBarItem(modifier=Modifier.testTag("atlas_nav_"+p.name),selected=page==p||((page==Page.SOURCES||page==Page.FAVORITES)&&p==Page.SEARCH),onClick={page=p},icon={Icon(icon,null)},label={
                    Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                },colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF1B3D33),selectedIconColor=Mint,selectedTextColor=Mint,unselectedIconColor=Muted,unselectedTextColor=Muted))
            }
        }
    }){pad->
        when(page){
            Page.SEARCH->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                item {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Text(l.t("Ýük gözlegi","Поиск грузов"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                            Text(l.t("Resmi çeşmeler · ýerli ýazgylar","Официальные источники · локальные записи"),color=Muted,style=MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick={page=Page.FAVORITES},modifier=Modifier.testTag("atlas_favorites")){Icon(ImageVector.vectorResource(R.drawable.ic_bookmark),l.t("Saýlanan ýükler","Избранные грузы"),tint=Mint)}
                    }
                }
                item{Section {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Title(l.t("Ugry saýla","Выберите маршрут"),Modifier.weight(1f))
                        IconButton(onClick={filter=filter.reversed()}){Icon(ImageVector.vectorResource(R.drawable.ic_swap_v),l.t("Gaýdyş ugry","Обратный маршрут"),tint=Mint)}
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("IR" to "TJ","TM" to "UZ","UZ" to "TM").forEach{(from,to)->
                            OutlinedButton(onClick={filter=filter.copy(fromCountry=from,toCountry=to,fromCity="",toCity="")},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=3.dp)){Text("$from → $to",style=MaterialTheme.typography.labelMedium)}
                        }
                    }
                    CountrySelect(l.t("Nireden","Откуда"),filter.fromCountry,true,l){filter=filter.copy(fromCountry=it)}
                    Field(l.t("Şäher (islege görä)","Город (необязательно)"),filter.fromCity){filter=filter.copy(fromCity=it)}
                    CountrySelect(l.t("Nirä","Куда"),filter.toCountry,true,l){filter=filter.copy(toCountry=it)}
                    Field(l.t("Şäher (islege görä)","Город (необязательно)"),filter.toCity){filter=filter.copy(toCity=it)}
                    OutlinedButton(onClick={extraFilters=!extraFilters},modifier=Modifier.fillMaxWidth().testTag("atlas_filters")){
                        val activeExtras=listOf(filter.pickupFrom,filter.pickupTo,filter.maxTons,filter.query,offerFilter.minPrice).count{it.isNotBlank()}+(if(filter.trailer!=Trailer.ANY)1 else 0)+(if(offerFilter.requireContact)1 else 0)
                        Text(l.t("Goşmaça filtrler","Дополнительные фильтры")+(if(activeExtras>0)" · $activeExtras" else ""),Modifier.weight(1f));Text(if(extraFilters)"−" else "+")
                    }
                    if(extraFilters||!valid||!offerFilter.valid()){
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Field(l.t("Ýükleniş: başy","Погрузка: с"),filter.pickupFrom,Modifier.weight(1f),"YYYY-MM-DD"){filter=filter.copy(pickupFrom=it)}
                        Field(l.t("Ýükleniş: soňy","Погрузка: до"),filter.pickupTo,Modifier.weight(1f),"YYYY-MM-DD"){filter=filter.copy(pickupTo=it)}
                    }
                    TrailerSelect(filter.trailer,l){filter=filter.copy(trailer=it)}
                    Field(l.t("Maks. agram (t)","Макс. вес (т)"),filter.maxTons){filter=filter.copy(maxTons=it)}
                    Field(l.t("Ýüküň görnüşi","Вид груза"),filter.query){filter=filter.copy(query=it)}
                    Field(l.t("Iň az baha (ýerli)","Мин. ставка (локально)"),offerFilter.minPrice){offerFilter=offerFilter.copy(minPrice=it)}
                    if(offerFilter.minPrice.isNotBlank())CurrencySelect(offerFilter.currency,l){offerFilter=offerFilter.copy(currency=it)}
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(offerFilter.requireContact,{offerFilter=offerFilter.copy(requireContact=it)})
                        Text(l.t("Diňe aragatnaşykly ýerli ýazgylar","Только локальные записи с контактом"),style=MaterialTheme.typography.bodySmall)
                    }
                    if(!offerFilter.valid())Text(l.t("Bahany barla.","Проверьте ставку."),color=Red)
                    if(profile.trailer!=Trailer.ANY || profile.maxTons.isNotBlank()) TextButton(onClick={filter=filter.copy(trailer=profile.trailer,maxTons=profile.maxTons)}){Text(l.t("Ulag sazlamalaryny ulan","Применить параметры машины"))}
                    }
                    if(!valid) Text(l.t("Senäni we agramy barla.","Проверьте даты и вес."),color=Red,style=MaterialTheme.typography.bodySmall)
                    Button(onClick={page=Page.SOURCES},enabled=valid,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Icon(ImageVector.vectorResource(R.drawable.ic_language),null);Spacer(Modifier.width(8.dp));Text(l.t("Resmi saýtlarda gözle","Искать на официальных сайтах"))}
                    OutlinedButton(onClick={filter=filter.reversed()},modifier=Modifier.fillMaxWidth()){Icon(ImageVector.vectorResource(R.drawable.ic_swap_h),null);Spacer(Modifier.width(8.dp));Text(l.t("Gaýdyş ýükleri","Обратные грузы"))}
                    if(extraFilters||near!=null||locating){
                    Field(l.t("Golaýlyk radiusy (km)","Радиус рядом (км)"),nearRadius){nearRadius=it.take(7)}
                    OutlinedButton(onClick={
                        if(androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                            gpsPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                        }else{
                            near=null;nearExpired=false;nearDistances=emptyMap();locating=true
                            nearJob=scope.launch{
                                try{
                                    val point=currentChatPoint(context)
                                    if(point==null)snackbar.showSnackbar(l.t("Täze takyk GPS nokady ýok.","Нет свежей точной GPS-позиции."))
                                    else{
                                        val now=System.currentTimeMillis()
                                        near=NearPickup(GeoPoint(point.first,point.second),now-30_000L,now+90_000L)
                                    }
                                }finally{locating=false}
                            }
                        }
                    },enabled=driverSearchMode&&foreground&&!locating&&radius!=null,modifier=Modifier.fillMaxWidth()){
                        Text(if(locating)l.t("GPS garaşylýar…","Ожидание GPS…")else l.t("GPS boýunça golaý ýerli ýükler","Локальные грузы рядом по GPS"))
                    }
                    if(!driverSearchMode)Text(l.t("Golaýlyk gözlegi sürüjiniň telefonynda işleýär.","Поиск рядом работает на телефоне водителя."),color=Gold,style=MaterialTheme.typography.labelSmall)
                    Text(l.t("Bir gezeklik GPS; koordinat iberilmeýär. GeoNames şäher merkezine göni aralyk, ýol aralygy däl. Nämälim şäherler goşulmaýar.","Разовый GPS; координаты не отправляются. GeoNames: расстояние по прямой до центра города, не дорожное. Неизвестные города исключаются."),color=Muted,style=MaterialTheme.typography.labelSmall)
                    if(near!=null){
                        Text(if(nearExpired)l.t("GPS nokady köne. Täzeden bas.","GPS-позиция устарела. Повторите поиск.")else if(nearLoading)l.t("Şäherler hasaplanýar…","Расчёт городов…")else l.t("GPS filtri işjeň · 90 sekunt","GPS-фильтр активен · 90 секунд"),color=if(nearExpired)Gold else Mint,style=MaterialTheme.typography.labelSmall)
                        TextButton(onClick={near=null;nearExpired=false;nearDistances=emptyMap()}){Text(l.t("Golaýlyk filtrini aýyr","Снять фильтр рядом"))}
                    }
                    }
                }}
                item{Row(verticalAlignment=Alignment.CenterVertically){
                    Title(l.t("Ýerli ýazgylar","Локальные записи"),Modifier.weight(1f))
                    BadgeLabel(matched.size.toString(),Mint)
                }}
                if(nearLoading)item{Text(l.t("Golaý şäherler barlanýar…","Проверяются ближайшие города…"),color=Muted)}
                else if(matched.isEmpty()) item{EmptyCard(l,l.t("Laýyk ýerli ýazgy ýok","Нет подходящих локальных записей"),l.t("Bu resmi biržalarda ýük ýok diýmek däl. Resmi gözlegi aç ýa-da öz rugsatly ýazgyňy goş.","Это не означает, что на биржах нет грузов. Откройте официальный поиск или добавьте разрешённую запись."))}
                items(matched,key={it.id}){r->LoadCard(r,l,onOpen={detail=r},onFavorite={scope.launch{dao.favorite(r.id,!r.favorite)}},nearKm=nearDistances[r.id].takeIf{near!=null})}
                item{Section{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Title(l.t("Ugury yzarlamak","Отслеживание маршрута"))
                            Text(l.t("Diňe ugur filtrleri boýunça täze ýerli ýazgylar. GPS/baha/kontakt filtrleri bildirişe degişli däl; internet gözlegi öçürilen.","Только новые локальные записи по маршруту. GPS/цена/контакт в уведомлениях не учитываются; онлайн-поиск отключён."),style=MaterialTheme.typography.bodySmall,color=Muted)
                        }
                        BadgeLabel(if(watch?.enabled==true)"ON" else "OFF",if(watch?.enabled==true)Mint else Muted)
                    }
                    Button(onClick={
                        scope.launch{
                            dao.changeWatch(WatchRoute.from(filter,System.currentTimeMillis()))
                            LocalAlerts.schedule(context);LocalAlerts.check(context)
                            if(Build.VERSION.SDK_INT>=33)notification.launch(Manifest.permission.POST_NOTIFICATIONS)
                            snackbar.showSnackbar(l.t("Ýerli ugruňyz saklandy","Локальный маршрут сохранён"))
                        }
                    },enabled=valid&&(filter.fromCountry.isNotBlank()||filter.toCountry.isNotBlank()),modifier=Modifier.fillMaxWidth()){
                        Text(l.t("Şu ugur üçin bildiriş","Уведомления для маршрута"))
                    }
                    watch?.takeIf{it.enabled}?.let{w->
                        Text("${Countries.name(w.fromCountry,ru).ifBlank{"*"}} → ${Countries.name(w.toCountry,ru).ifBlank{"*"}}",color=Mint,style=MaterialTheme.typography.bodySmall)
                        TextButton(onClick={scope.launch{dao.changeWatch(w.copy(enabled=false));LocalAlerts.disable(context)}}){Text(l.t("Yzarlamagy duruz","Отключить"),color=Gold)}
                    }
                }}
                item { OutlinedButton(onClick={showAdd=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(8.dp));Text(l.t("Öz rugsatly ýazgym","Добавить свою запись"))}
                    OutlinedButton(onClick={showImport=true},enabled=!importing,modifier=Modifier.fillMaxWidth()){Icon(ImageVector.vectorResource(R.drawable.ic_file_open),null);Spacer(Modifier.width(8.dp));Text(l.t("Kompaniýadan JSON faýly","JSON-файл компании"))}
                }
            }
            Page.SOURCES->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                item{Title(l.t("Resmi ýük çeşmeleri","Официальные источники"))}
                item{Section{
                    BadgeLabel(l.t("${Providers.authorizedCount} resmi API · ${Providers.policies.size} çeşme","${Providers.authorizedCount} официальный API · ${Providers.policies.size} источников"),Gold)
                    Text("${Countries.name(filter.fromCountry,ru).ifBlank{"*"}} → ${Countries.name(filter.toCountry,ru).ifBlank{"*"}}",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text(l.t("Bijack programmadaky hakyky gözleg. Beýleki çeşmeler brauzerde; filtrleri saýtda tassykla.","Bijack: реальные грузы в приложении. Остальные источники — в браузере; проверьте фильтры."),style=MaterialTheme.typography.bodySmall,color=Muted)
                }}
                items(Providers.policies,key={it.id.name}){p->
                    Section{
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Icon(ImageVector.vectorResource(R.drawable.ic_language),null,tint=Mint,modifier=Modifier.size(25.dp))
                            Text(p.id.title,modifier=Modifier.weight(1f).padding(start=10.dp),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                            BadgeLabel(if(p.access==ProviderAccess.PUBLIC_READ_ONLY_MCP)"MCP" else l.t("WEB","САЙТ"),Mint)
                        }
                        Text(if(ru)p.reasonRu else p.reasonTk,color=Muted,style=MaterialTheme.typography.bodySmall)
                        if(p.id==SourceId.COM_STIL) Text(l.t("Saýtda mugt ugur abunalary bar; çeşmäniň öz bildirişini sazlap bolýar.","На сайте есть бесплатные подписки на маршруты; настройте уведомления там."),color=Mint,style=MaterialTheme.typography.bodySmall)
                        if(p.id==SourceId.YUKON) Text(l.t("Eýran → Täjigistan, Türkmenistan ↔ Özbegistan","Иран → Таджикистан, Туркменистан ↔ Узбекистан"),color=Mint,style=MaterialTheme.typography.bodySmall)
                        val allowed=p.id.routeAllowed(filter.fromCountry,filter.toCountry)
                        if(!allowed)Text(l.t("Bu ugur DELLA-nyň ýurt çäklendirmelerine gabat gelmeýär.","Маршрут ограничен правилами DELLA."),color=Red)
                        if(p.id==SourceId.BIJACK)BijackSourceContent(l,filter,offerFilter,near!=null,::open)
                        else Button(onClick={if(p.id==SourceId.DELLA)showDella=true else open(p.id.urlFor(filter.fromCountry,filter.toCountry))},
                            enabled=allowed,modifier=Modifier.fillMaxWidth()){
                            Text(l.t("Resmi gözlegi aç","Открыть официальный поиск"),Modifier.weight(1f));Icon(ImageVector.vectorResource(R.drawable.ic_open_external),null)
                        }
                        TextButton(onClick={open(p.docs)}){Text(l.t("API we şertler","API и условия"))}
                    }
                }
            }
            Page.FAVORITES->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                item{Title(l.t("Saýlanan ýükler","Избранные грузы"))}
                item{Text(l.t("Diňe telefonda saklanýar. Möhleti geçen ýazgylar aýrylýar.","Хранятся на телефоне. Просроченные записи удаляются."),color=Muted)}
                if(selected.isEmpty()) item{EmptyCard(l,l.t("Saýlanan ýük ýok","Нет избранных грузов"),l.t("Ýerli ýük kartynyň ýyldyzyna bas.","Нажмите звезду на карточке локального груза."))}
                items(selected,key={it.id}){r->LoadCard(r,l,{detail=r},{scope.launch{dao.favorite(r.id,false)}})}
            }
            Page.GPS->GpsPanel(ru,Modifier.padding(pad),onChat={page=Page.CHAT},onSearch={page=Page.SEARCH},truckName=profile.truck.ifBlank{"DAF"},registration=profile.registration)
            Page.CHAT->ChatPanel(ru,Modifier.padding(pad),shareFreightId=shareId,onShareHandled={shareId=null})
            Page.COST->CostPage(l,profile,costFreight,Modifier.padding(pad))
            Page.SETTINGS->ProfilePage(l,profile,Modifier.padding(pad),onGps={page=Page.GPS},onSources={page=Page.SOURCES},onChat={page=Page.CHAT},onLanguage={ru=!ru;store.language(ru)}){p->
                profile=p;store.save(p);scope.launch{snackbar.showSnackbar(l.t("Ulag sazlandy","Машина сохранена"))}
            }
        }
    }
    if(showAdd)FreightEditor(l,filter,{showAdd=false}){input->
        scope.launch{
            val result=runCatching {
                val f=input.toFreight(today(),System.currentTimeMillis())
                dao.insert(FreightRecord.from(f))!=-1L
            }
            result.onSuccess { inserted ->
                showAdd=false
                if(inserted && dao.watch()?.enabled==true)LocalAlerts.check(context)
                snackbar.showSnackbar(if(inserted)l.t("Ýazgy saklandy","Запись сохранена") else l.t("Bu ýazgy öňden bar","Такая запись уже есть"))
            }.onFailure { snackbar.showSnackbar(l.t("Ýazgy saklanmady. Maglumatlary barla.","Запись не сохранена. Проверьте данные.")) }
        }
    }
    detail?.let{old->
        val r=all.firstOrNull{it.id==old.id}
        if(r==null || r.domain().expired(today())){LaunchedEffect(old.id){detail=null}}
        else FreightDetails(r,l,onClose={detail=null},onOpen={open(it)},onCalculate={costFreight=r.domain();detail=null;page=Page.COST},
            onShare={shareId=r.id;detail=null;page=Page.CHAT},onDelete={scope.launch{dao.delete(r.id);detail=null}})
    }
    if(showImport)AlertDialog(onDismissRequest={showImport=false},title={Text(l.t("Kompaniýanyň faýly","Файл компании"))},
        text={Text(l.t("Diňe öz kompaniýaňyň rugsatly ýük faýlyny saýla. Birža maglumatlaryny rugsatsyz göçürme. 1 MB / 250 ýazga çenli JSON.","Выберите только разрешённый файл грузов своей компании. Не копируйте данные бирж без разрешения. JSON до 1 МБ / 250 записей."))},
        confirmButton={TextButton(onClick={showImport=false;importPicker.launch(arrayOf("application/json","text/plain","application/octet-stream"))}){Text(l.t("Rugsadym bar · Saýla","Есть разрешение · Выбрать"))}},
        dismissButton={TextButton(onClick={showImport=false}){Text(l.t("Ýatyr","Отмена"))}})
    if(showDella)AlertDialog(onDismissRequest={showDella=false},title={Text("DELLA")},
        text={Text(l.t("DELLA Eýran, Owganystan, Belarus, Russiýa we başga çäklendirilen ýurtlarda ýaşaýan ýa-da iş alyp barýan ulanyjylara rugsat bermeýär. Diňe hyzmatyň şertlerine laýyk bolsaň aç.","DELLA недоступна пользователям, проживающим или ведущим бизнес в Иране, Афганистане, Беларуси, России и других ограниченных странах. Открывайте только если условия разрешают."))},
        confirmButton={TextButton(onClick={showDella=false;open(SourceId.DELLA.website)}){Text(l.t("Şertlere laýyk · aç","Условия соблюдены · открыть"))}},
        dismissButton={TextButton(onClick={showDella=false}){Text(l.t("Ýatyr","Отмена"))}})
}

@Composable private fun Title(t:String,modifier:Modifier=Modifier){Text(t,modifier,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
@Composable private fun BadgeLabel(t:String,c:Color){Box(Modifier.background(c.copy(alpha=.12f),RoundedCornerShape(7.dp)).padding(horizontal=9.dp,vertical=5.dp)){Text(t,color=c,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelSmall)}}
@Composable private fun Section(tone:Color=Panel,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(tone,RoundedCornerShape(16.dp)).border(1.dp,Border,RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun Field(label:String,value:String,modifier:Modifier=Modifier,placeholder:String="",changed:(String)->Unit){
    OutlinedTextField(value,{changed(it.take(1000))},modifier.fillMaxWidth(),label={Text(label)},placeholder={if(placeholder.isNotEmpty())Text(placeholder)},singleLine=true,shape=RoundedCornerShape(10.dp),colors=OutlinedTextFieldDefaults.colors(focusedContainerColor=Color(0xFF11171B),unfocusedContainerColor=Color(0xFF11171B)))
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CountrySelect(label:String,code:String,any:Boolean,l:L,changed:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    ExposedDropdownMenuBox(expanded,{expanded=it}){
        OutlinedTextField(Countries.name(code,l.ru).ifBlank{if(any)l.t("Ähli ýurtlar","Все страны") else ""},
            {},Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),readOnly=true,label={Text(label)},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},shape=RoundedCornerShape(11.dp))
        ExposedDropdownMenu(expanded,{expanded=false}){
            if(any)DropdownMenuItem(text={Text(l.t("Ähli ýurtlar","Все страны"))},onClick={changed("");expanded=false})
            Countries.items.forEach{c->DropdownMenuItem(text={Text(if(l.ru)c.ru else c.tk)},onClick={changed(c.code);expanded=false})}
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TrailerSelect(value:Trailer,l:L,changed:(Trailer)->Unit){
    var expanded by remember{mutableStateOf(false)}
    ExposedDropdownMenuBox(expanded,{expanded=it}){
        OutlinedTextField(if(l.ru)value.ru else value.tk,{},Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            readOnly=true,label={Text(l.t("Tirkeg görnüşi","Тип прицепа"))},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},shape=RoundedCornerShape(11.dp))
        ExposedDropdownMenu(expanded,{expanded=false}){Trailer.entries.forEach{v->DropdownMenuItem(text={Text(if(l.ru)v.ru else v.tk)},onClick={changed(v);expanded=false})}}
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CurrencySelect(value:String,l:L,changed:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    ExposedDropdownMenuBox(expanded,{expanded=it}){
        OutlinedTextField(value,{},Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),readOnly=true,label={Text(l.t("Walýuta","Валюта"))},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},shape=RoundedCornerShape(11.dp))
        ExposedDropdownMenu(expanded,{expanded=false}){currencies.forEach{v->DropdownMenuItem(text={Text(v)},onClick={changed(v);expanded=false})}}
    }
}
@Composable private fun EmptyCard(l:L,title:String,body:String){Section{
    Icon(ImageVector.vectorResource(R.drawable.ic_inventory),null,tint=Muted,modifier=Modifier.size(28.dp))
    Title(title)
    Text(body,color=Muted,style=MaterialTheme.typography.bodySmall)
}}
@Composable private fun DataRow(lab:String,value:String,col:Color=Text){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Text(lab,Modifier.weight(1f),color=Muted,style=MaterialTheme.typography.bodySmall)
    Text(value,Modifier.weight(1f),color=col,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodySmall)
}}
@Composable private fun BijackSourceContent(l:L,filter:SearchFilter,offer:LocalOfferFilter,near:Boolean,onOpen:(String)->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val foreground=lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val query=bijackQuery(filter)
    val unsupported=bijackUnsupportedFilters(filter,offer,near)
    var rows by remember(filter,offer,near){mutableStateOf<List<BijackCargo>>(emptyList())}
    var status by remember(filter,offer,near){mutableStateOf("")}
    var busy by remember(filter,offer,near){mutableStateOf(false)}
    var fetchedAt by remember(filter,offer,near){mutableLongStateOf(0L)}
    var job by remember{mutableStateOf<Job?>(null)}
    DisposableEffect(foreground,filter,offer,near){onDispose{job?.cancel();job=null;rows=emptyList();busy=false;fetchedAt=0L;status=""}}
    LaunchedEffect(fetchedAt){
        if(fetchedAt>0){delay(120_000);rows=emptyList();status="STALE"}
    }
    if(query==null)Text(l.t("Eýran ↔ TM/TJ/UZ/KZ/KG/AF/PK/AZ/TR ugurlary üçin ýurtlary saýla.","Выберите маршрут Иран ↔ TM/TJ/UZ/KZ/KG/AF/PK/AZ/TR."),color=Muted,style=MaterialTheme.typography.bodySmall)
    if(unsupported)Text(l.t("Bu çeşmede agram, ýükleniş senesi, baha, kontakt we GPS filtri tassyklanmaýar. Ol filtrleri aýyr.","Источник не подтверждает вес, дату погрузки, ставку, контакт и GPS-фильтр. Снимите эти фильтры."),color=Gold,style=MaterialTheme.typography.bodySmall)
    Button(onClick={
        val q=query?:return@Button
        rows=emptyList();status="";busy=true;fetchedAt=0
        job=scope.launch{
            try{
                val found=BijackClient.public().search(q)
                val matched=withContext(Dispatchers.IO){
                    val indices=mutableMapOf<String,CityIndex>()
                    for(country in bijackCountries.keys+"IR"+"CN"){
                        runCatching{ctx.assets.open("geonames/"+country+".tsv").use{CityIndex.read(it.reader(Charsets.UTF_8))}}.getOrNull()?.let{indices[country]=it}
                    }
                    if(indices.size!=11)throw BijackFailure("CITY_INDEX")
                    found.filter{bijackMatches(it,filter,indices)}
                }
                rows=matched;fetchedAt=System.currentTimeMillis();status=if(matched.isEmpty())"EMPTY" else "OK"
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:BijackFailure){status=if(e.code=="RATE")"RATE:${e.waitSeconds?:30}" else e.code}
            catch(_:Exception){status="NETWORK"}
            finally{busy=false}
        }
    },enabled=query!=null&&filter.valid()&&!unsupported&&foreground&&!busy,modifier=Modifier.fillMaxWidth()){
        Text(if(busy)l.t("Gözlenýär…","Поиск…")else l.t("Hakyky ýükleri gözle","Найти реальные грузы"))
    }
    Text(l.t("Diňe resmi MCP-den 20-e çenli netije. Şäherler GeoNames bilen barlanýar; näbelli ýerler görkezilmeýär. Maglumat saklanmaýar, awtomatiki gözleg ýok.","До 20 результатов из официального MCP. Города проверяются по GeoNames; неизвестные исключаются. Без сохранения и фонового поиска."),color=Muted,style=MaterialTheme.typography.labelSmall)
    if(status.isNotBlank())Text(when{
        status=="OK"->l.t("Tassyklanan ugur: ${rows.size} · 2 min","Совпало по маршруту: ${rows.size} · 2 мин")
        status=="EMPTY"->l.t("Bu jogapda laýyk ýazgy ýok. Bu tutuş bazarda ýük ýok diýmek däl.","В этом ответе нет совпадений; это не означает отсутствия грузов на бирже.")
        status=="STALE"->l.t("Maglumat köne. Täzeden gözle.","Данные устарели. Повторите поиск.")
        status.startsWith("RATE:")->l.t("Çäk: ${status.substringAfter(":")} sek garaş.","Лимит: подождите ${status.substringAfter(":")} сек.")
        else->l.t("Çeşme jogaby tassyklanmady ($status).","Ответ источника не подтверждён ($status).")
    },color=if(status=="OK")Mint else Gold,style=MaterialTheme.typography.bodySmall)
    for(c in rows){
        HorizontalDivider(color=Border)
        Text(bijackDisplayCity(c.origin,l.ru)+" → "+bijackDisplayCity(c.destination,l.ru),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        Text(c.origin+" → "+c.destination,color=Muted,style=MaterialTheme.typography.labelSmall)
        DataRow(l.t("Ýük","Груз"),bijackDisplayGoods(c.goods,l.ru))
        val trailer=bijackTrailer(c.loader)
        DataRow(l.t("Tirkeg","Кузов"),if(trailer==Trailer.OTHER)c.loader else if(l.ru)trailer.ru else trailer.tk)
        DataRow(l.t("Ýerleşdirilen wagty","Опубликовано"),c.announced.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
        Text(l.t("Agram, baha we kontakt: näbelli. Asyl sahypada tassykla.","Вес, ставка и контакт: не указаны. Проверьте на оригинальной странице."),color=Muted,style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={onOpen(c.url)},modifier=Modifier.fillMaxWidth()){Text(l.t("Asyl ýük sahypasy","Оригинальное объявление"))}
    }
    TextButton(onClick={onOpen("https://bijack.ir/loadboard/international/")}){Text(l.t("Resmi web gözlegi","Официальный веб-поиск"))}
}

@Composable private fun LoadCard(r:FreightRecord,l:L,onOpen:()->Unit,onFavorite:()->Unit,nearKm:Double?=null){val f=r.domain();Section {
    Row(verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            BadgeLabel(l.t("ÝERLI · TASSYKLAMALY","ЛОКАЛЬНО · ПРОВЕРИТЬ"),Gold)
            Text("${f.fromCity} → ${f.toCity}",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            Text("${Countries.name(f.fromCountry,l.ru)} → ${Countries.name(f.toCountry,l.ru)}",color=Muted,style=MaterialTheme.typography.bodySmall)
        }
        IconButton(onClick=onFavorite){Icon(if(r.favorite)Icons.Filled.Star else ImageVector.vectorResource(R.drawable.ic_star_outline),l.t("Saýlanan","Избранное"),tint=if(r.favorite)Gold else Muted)}
    }
    Text(f.cargo,fontWeight=FontWeight.SemiBold)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        BadgeLabel(f.tons?.let{"$it t"}?:"—",Muted)
        BadgeLabel(if(l.ru)f.trailer.ru else f.trailer.tk,Muted)
    }
    DataRow(l.t("Ýükleniş","Погрузка"),f.pickupDate?:"—")
    DataRow(l.t("Baha","Цена"),f.price?.let{"$it ${f.currency}"}?:"—",Mint)
    DataRow(l.t("Km başyna","За км"),f.grossPerKm()?.let{"${it.toPlainString()} ${f.currency}/km"}?:"—")
    nearKm?.let{DataRow(l.t("Ýüklenýän şähere göni aralyk","По прямой до города погрузки"),"${it.toInt()} km",Mint)}
    DataRow(l.t("Çeşme","Источник"),f.sourceLabel)
    OutlinedButton(onClick=onOpen,modifier=Modifier.fillMaxWidth()){Text(l.t("Doly maglumat","Подробнее"))}
}}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FreightEditor(l:L,filter:SearchFilter,onClose:()->Unit,onSave:(FreightInput)->Unit){
    var input by remember{mutableStateOf(FreightInput(fromCountry=filter.fromCountry,fromCity=filter.fromCity,toCountry=filter.toCountry,toCity=filter.toCity,trailer=filter.trailer))}
    var attempted by remember{mutableStateOf(false)}
    val errors=input.errors(today())
    ModalBottomSheet(onDismissRequest=onClose,containerColor=Panel){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Title(l.t("Öz rugsatly ýük ýazgym","Моя разрешённая запись"))
            Text(l.t("Diňe öz kompaniýaňyň ýa-da saklamaga rugsat berlen maglumatlaryny giriz. Biržanyň goragly maglumatlaryny göçürme.","Введите только данные своей компании или данные, которые вам разрешено хранить. Не копируйте защищённые данные бирж."),color=Gold,style=MaterialTheme.typography.bodySmall)
            CountrySelect(l.t("Nireden","Откуда"),input.fromCountry,false,l){input=input.copy(fromCountry=it)}
            Field(l.t("Ýüklenýän şäher","Город погрузки"),input.fromCity){input=input.copy(fromCity=it)}
            CountrySelect(l.t("Nirä","Куда"),input.toCountry,false,l){input=input.copy(toCountry=it)}
            Field(l.t("Eltmeli şäher","Город выгрузки"),input.toCity){input=input.copy(toCity=it)}
            Field(l.t("Ýüküň görnüşi","Вид груза"),input.cargo){input=input.copy(cargo=it)}
            TrailerSelect(input.trailer,l){input=input.copy(trailer=it)}
            Field(l.t("Agram (t)","Вес (т)"),input.tons){input=input.copy(tons=it)}
            Field(l.t("Ýüklenýän sene","Дата погрузки"),input.pickupDate,placeholder="YYYY-MM-DD"){input=input.copy(pickupDate=it)}
            Field(l.t("Möhleti","Действует до"),input.expiresDate,placeholder="YYYY-MM-DD"){input=input.copy(expiresDate=it)}
            Field(l.t("Jemi baha (islege görä)","Общая ставка (необязательно)"),input.price){input=input.copy(price=it)}
            CurrencySelect(input.currency,l){input=input.copy(currency=it)}
            Field(l.t("Ýoluň uzynlygy (km)","Расстояние (км)"),input.distanceKm){input=input.copy(distanceKm=it)}
            Field(l.t("Rugsatly aragatnaşyk","Разрешённый контакт"),input.contact){input=input.copy(contact=it)}
            Field(l.t("Çeşme (mysal: kompaniýa ady)","Источник (например, компания)"),input.sourceLabel){input=input.copy(sourceLabel=it)}
            Field(l.t("Asyl HTTPS salgysy (islege görä)","Ссылка HTTPS (необязательно)"),input.originalUrl){input=input.copy(originalUrl=it)}
            Row(Modifier.clickable{input=input.copy(authorized=!input.authorized)},verticalAlignment=Alignment.CenterVertically){
                Checkbox(input.authorized,{input=input.copy(authorized=it)})
                Text(l.t("Bu maglumatlary telefonda saklamaga rugsadym bar.","У меня есть разрешение на хранение этих данных."),style=MaterialTheme.typography.bodySmall)
            }
            if(attempted && errors.isNotEmpty()){
                val msg=errors.map{when(it){
                    "permission"->l.t("Rugsady tassykla","Подтвердите разрешение")
                    "country"->l.t("Ýurtlary saýla","Выберите страны")
                    "required"->l.t("Şäherleri we ýüki doldur","Укажите города и груз")
                    "source"->l.t("Çeşmäni ýaz","Укажите источник")
                    "date"->l.t("Sene YYYY-MM-DD bolmaly","Дата должна быть YYYY-MM-DD")
                    "expired"->l.t("Möhleti geçen ýazgy","Просроченная запись")
                    "url"->l.t("Diňe dogry HTTPS salgy","Только корректный HTTPS URL")
                    "number"->l.t("Sanlary barla","Проверьте числа")
                    "currency"->l.t("Walýutany saýla","Выберите валюту")
                    else->l.t("Ýazgy gaty uzyn","Запись слишком длинная")
                }}
                Text(msg.joinToString(" · "),color=Red,style=MaterialTheme.typography.bodySmall)
            }
            Button(onClick={attempted=true;if(errors.isEmpty())onSave(input)},modifier=Modifier.fillMaxWidth()){Text(l.t("Sakla","Сохранить"))}
            OutlinedButton(onClick=onClose,modifier=Modifier.fillMaxWidth()){Text(l.t("Ýatyr","Отмена"))}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FreightDetails(r:FreightRecord,l:L,onClose:()->Unit,onOpen:(String)->Unit,onCalculate:()->Unit,onShare:()->Unit,onDelete:()->Unit){
    val f=r.domain()
    var confirmDelete by remember{mutableStateOf(false)}
    ModalBottomSheet(onDismissRequest=onClose,containerColor=Panel){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            BadgeLabel(l.t("ÝERLI ÝAZGY · TASSYKLAMALY","ЛОКАЛЬНАЯ ЗАПИСЬ · ПРОВЕРИТЬ"),Gold)
            Text("${f.fromCity} → ${f.toCity}",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            DataRow(l.t("Ýük","Груз"),f.cargo)
            DataRow(l.t("Agram","Вес"),f.tons?.let{"$it t"}?:"—")
            DataRow(l.t("Tirkeg","Прицеп"),if(l.ru)f.trailer.ru else f.trailer.tk)
            DataRow(l.t("Ýükleniş","Погрузка"),f.pickupDate?:"—")
            DataRow(l.t("Möhleti","Действует до"),f.expiresDate?:l.t("Näbelli","Неизвестно"))
            DataRow(l.t("Jemi baha","Общая ставка"),f.price?.let{"$it ${f.currency}"}?:"—",Mint)
            DataRow(l.t("Aralyk","Расстояние"),f.distanceKm?.let{"$it km"}?:"—")
            DataRow(l.t("Km başyna","За км"),f.grossPerKm()?.let{"${it.toPlainString()} ${f.currency}/km"}?:"—")
            DataRow(l.t("Aragatnaşyk","Контакт"),f.contact?:l.t("Girizilmedi","Не указан"))
            DataRow(l.t("Çeşme","Источник"),f.sourceLabel)
            DataRow(l.t("Goşulan wagty","Добавлено"),Instant.ofEpochMilli(f.addedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
            Text(l.t("Ýüküň we aragatnaşygyň hakyky ýagdaýyny sargytçy bilen özüň tassykla.","Самостоятельно подтвердите актуальность груза и контакта у заказчика."),color=Muted,style=MaterialTheme.typography.bodySmall)
            if(f.originalUrl!=null)OutlinedButton(onClick={onOpen(f.originalUrl)},modifier=Modifier.fillMaxWidth()){Text(l.t("Asyl salgyny aç","Открыть исходную ссылку"));Spacer(Modifier.width(6.dp));Icon(ImageVector.vectorResource(R.drawable.ic_open_external),null)}
            Button(onClick=onCalculate,modifier=Modifier.fillMaxWidth()){Text(l.t("Çykdajyny hasapla","Рассчитать расходы"))}
            OutlinedButton(onClick=onShare,modifier=Modifier.fillMaxWidth()){Text(l.t("Çatda paýlaş","Поделиться в чате"))}
            TextButton(onClick={confirmDelete=true},modifier=Modifier.align(Alignment.End)){Text(l.t("Ýazgyny aýyr","Удалить запись"),color=Red)}
        }
    }
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text(l.t("Ýazgyny aýyrmalymy?","Удалить запись?"))},
        text={Text(l.t("Ýerli ýazgy we saýlanan belligi aýrylar.","Локальная запись и отметка избранного будут удалены."))},
        confirmButton={TextButton(onClick={confirmDelete=false;onDelete()}){Text(l.t("Aýyr","Удалить"),color=Red)}},
        dismissButton={TextButton(onClick={confirmDelete=false}){Text(l.t("Ýatyr","Отмена"))}})
}

@Composable private fun CostPage(l:L,p:DriverProfile,freight:Freight?,modifier:Modifier){
    val context=LocalContext.current
    val app=context.applicationContext as CargoApplication
    val store=remember{CostStore.get(context)}
    val scope=rememberCoroutineScope()
    val freightId=freight?.id.orEmpty()
    val initial=CostDraft(freightId,freight?.distanceKm.orEmpty(),p.consumption,p.fuelPrice,p.toll,
        freight?.price.orEmpty(),freight?.currency?:p.currency,freight?.currency==null||freight.currency==p.currency)
    var draft by remember(freightId){mutableStateOf(initial)}
    var loaded by remember(freightId){mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var confirmShare by remember{mutableStateOf(false)}
    val counts by store.counts.collectAsStateWithLifecycle()
    val latestDraft=rememberUpdatedState(draft)
    val loadFlag=rememberUpdatedState(loaded)
    LaunchedEffect(freightId){
        val saved=withContext(Dispatchers.IO){store.refreshCounts();store.load()}
        if(saved!=null&&(freightId.isEmpty()||saved.freightId==freightId))draft=saved
        loaded=true
    }
    LaunchedEffect(draft,loaded){
        if(loaded){delay(450);withContext(Dispatchers.IO){store.save(draft)}}
    }
    // A user leaving immediately after editing still saves the latest local draft.
    DisposableEffect(freightId){onDispose{if(loadFlag.value){val value=latestDraft.value;app.ioScope.launch{runCatching{store.save(value)}}}}}
    val result=if(draft.confirmed)calculateCost(draft.distance,draft.consumption,draft.fuelPrice,draft.road,draft.gross)else null
    val paired=app.gpsCloud.cachedDriverLink()
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Text(l.t("Ýol çykdajylary","Расходы на рейс"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        }
        item{Section(Color(0xFF172923)){
            Text(l.t("ÇAKLAMA ARASSA GIRDEJI","РАСЧЁТНАЯ ЧИСТАЯ ВЫРУЧКА"),color=Muted,style=MaterialTheme.typography.labelMedium)
            Text(result?.net?.let{"${it.toPlainString()} ${draft.currency}"}?:"—",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold,color=if((result?.net?.signum()?:0)<0)Red else Mint)
            DataRow(l.t("Arassa / km","Чистыми / км"),result?.netPerKm?.let{"${it.toPlainString()} ${draft.currency}/km"}?:"—",Mint)
            DataRow(l.t("Jemi çykdajy","Всего расходы"),result?.total?.let{"${it.toPlainString()} ${draft.currency}"}?:"—")
        }}
        item{Section {
            if(freight!=null)Text("${freight.fromCity} → ${freight.toCity}",fontWeight=FontWeight.Bold)
            Text(l.t("Aralygy hakyky ugur boýunça giriz. Walýuta awtomatiki öwrülmeýär. Hasap telefonda saklanýar.","Введите фактическое расстояние. Валюта не конвертируется. Расчёт сохраняется на телефоне."),color=Muted,style=MaterialTheme.typography.bodySmall)
            Field(l.t("Jemi ýol (km)","Общий пробег (км)"),draft.distance){draft=draft.copy(distance=it)}
            Field(l.t("Sarp ediş (l/100 km)","Расход (л/100 км)"),draft.consumption){draft=draft.copy(consumption=it)}
            CurrencySelect(draft.currency,l){draft=draft.copy(currency=it,confirmed=false)}
            Field(l.t("Ýangyç bahasy (1 l)","Цена топлива (1 л)"),draft.fuelPrice){draft=draft.copy(fuelPrice=it)}
            Field(l.t("Ýol / beýleki çykdajy","Дорога / прочие расходы"),draft.road){draft=draft.copy(road=it)}
            Field(l.t("Jemi girdeji","Общая выручка"),draft.gross){draft=draft.copy(gross=it)}
            if(!draft.confirmed)Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(draft.confirmed,{draft=draft.copy(confirmed=it)})
                Text(l.t("Ähli bahalary saýlanan bir walýutada girizdim.","Все суммы введены в одной выбранной валюте."),style=MaterialTheme.typography.bodySmall,color=Gold)
            }
        }}
        item{Section {
            Title(l.t("Hasabyň jemleri","Детали расчёта"))
            DataRow(l.t("Ýangyç","Топливо"),result?.fuel?.let{"${it.toPlainString()} ${draft.currency}"}?:"—")
            DataRow(l.t("Ýol we beýleki","Дорога и прочие"),result?.road?.let{"${it.toPlainString()} ${draft.currency}"}?:"—")
            DataRow(l.t("Jemi çykdajy","Всего расходы"),result?.total?.let{"${it.toPlainString()} ${draft.currency}"}?:"—",Gold)
            DataRow(l.t("Arassa / km","Чистыми / км"),result?.netPerKm?.let{"${it.toPlainString()} ${draft.currency}/km"}?:"—",Mint)
            if(result==null)Text(l.t("Dogry aralyk, sarp ediş we çykdajylary giriz. Nul bahany 0 diýip ýaz.","Введите расстояние, расход и затраты. Нулевые затраты обозначьте 0."),color=Muted,style=MaterialTheme.typography.bodySmall)
            Text(l.t("Diňe girizen sanlaryň boýunça çaklama.","Расчёт только по вашим данным."),color=Muted,style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={scope.launch{withContext(Dispatchers.IO){store.save(draft)};notice=l.t("Telefonda saklandy","Сохранено на телефоне")}},enabled=loaded,modifier=Modifier.fillMaxWidth()){Text(l.t("Hasaby sakla","Сохранить расчёт"))}
            if(paired!=null)Button(onClick={confirmShare=true},enabled=result!=null&&loaded,modifier=Modifier.fillMaxWidth()){Text(l.t("Eýe bilen paýlaş","Передать владельцу"))}
            Text(l.t("Hasap diňe «Eýe bilen paýlaş» saýlansa Firebase-e iberiler.","Расчёт отправляется в Firebase только по кнопке «Передать владельцу»."),color=Muted,style=MaterialTheme.typography.bodySmall)
            DataRow(l.t("Iberilmegine garaşýar","В очереди"),counts.pending.toString())
            DataRow(l.t("Iberildi","Отправлено"),counts.sent.toString(),Mint)
            if(counts.rejected>0)DataRow(l.t("Kabul edilmedi","Отклонено"),counts.rejected.toString(),Gold)
            if(notice.isNotEmpty())Text(notice,color=Mint)
        }}
    }
    if(confirmShare)AlertDialog(onDismissRequest={confirmShare=false},title={Text(l.t("Çykdajyny eýe bilen paýlaşmalymy?","Передать расчёт владельцу?"))},
        text={Text(l.t("Diňe şu hasap birleşdirilen eýe enjamyna iberiler. Internet ýok bolsa nobatda galar.","Только этот расчёт будет передан подключённому владельцу. Без интернета он останется в очереди."))},
        confirmButton={TextButton(onClick={confirmShare=false;scope.launch{
            val link=app.gpsCloud.cachedDriverLink()
            if(link==null){notice=l.t("Birleşme ýok","Нет подключения");return@launch}
            val status=withContext(Dispatchers.IO){
                val trip=DriverTracker(context).status.value.takeIf{it.ownerUid==link.ownerUid&&it.generation==link.generation}?.tripId
                store.enqueue(link.ownerUid,link.generation,trip,draft,System.currentTimeMillis())
            }
            notice=when(status){
                CostEnqueue.QUEUED->{CostUploadWorker.schedule(context);l.t("Nobata goýuldy","Поставлено в очередь")}
                CostEnqueue.DUPLICATE->l.t("Bu hasap öň paýlaşylan ýa-da nobatda","Этот расчёт уже отправлен или в очереди")
                CostEnqueue.FULL->l.t("Nobat doly","Очередь заполнена")
                CostEnqueue.INVALID->l.t("Maglumat nädogry","Некорректные данные")
            }
        }}){Text(l.t("Paýlaş","Передать"))}},
        dismissButton={TextButton(onClick={confirmShare=false}){Text(l.t("Ýatyr","Отмена"))}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ProfilePage(l:L,profile:DriverProfile,modifier:Modifier,onGps:()->Unit,onSources:()->Unit,onChat:()->Unit,onLanguage:()->Unit,save:(DriverProfile)->Unit){
    var edit by rememberSaveable{mutableStateOf(false)}
    var p by remember(profile){mutableStateOf(profile)}
    val legal=p.truck.length<=80&&p.registration.length<=40&&
        (p.maxTons.isBlank()||positiveDecimal(p.maxTons)!=null)&&
        (p.consumption.isBlank()||positiveDecimal(p.consumption)!=null)&&
        (p.fuelPrice.isBlank()||nonnegativeDecimal(p.fuelPrice)!=null)&&
        (p.toll.isBlank()||nonnegativeDecimal(p.toll)!=null)
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{Text(l.t("Sazlamalar","Настройки"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)}
        item{Section{
            Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(46.dp).background(Color(0xFF143329),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=Mint)}
                Column(Modifier.weight(1f).padding(start=12.dp)){
                    Text(profile.truck.ifBlank{"DAF"},fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                    Text(profile.registration.ifBlank{l.t("Döwlet belgi ýok","Госномер не указан")},color=Muted)
                }
            }
            DataRow(l.t("Tirkeg","Прицеп"),if(l.ru)profile.trailer.ru else profile.trailer.tk)
            DataRow(l.t("Ýük göterijilik","Грузоподъёмность"),profile.maxTons.ifBlank{"—"})
            Button(onClick={p=profile;edit=true},modifier=Modifier.fillMaxWidth().testTag("atlas_edit_truck")){Text(l.t("Ulagy sazla","Настроить машину"))}
        }}
        item{Section{
            Title(l.t("Programma","Приложение"))
            OutlinedButton(onClick=onGps,modifier=Modifier.fillMaxWidth()){Text(l.t("Eýe / sürüji · birleşme","Владелец / водитель · подключение"))}
            OutlinedButton(onClick=onChat,modifier=Modifier.fillMaxWidth()){Text(l.t("Çat we bildirişler","Чат и уведомления"))}
            OutlinedButton(onClick=onLanguage,modifier=Modifier.fillMaxWidth()){Text(l.t("Dil · Türkmençe","Язык · Русский"))}
            OutlinedButton(onClick=onSources,modifier=Modifier.fillMaxWidth()){Text(l.t("Ýük çeşmeleri","Источники грузов"))}
        }}
        item{Section{
            Title(l.t("Howpsuzlyk","Безопасность"))
            DataRow(l.t("Hasap","Аккаунт"),l.t("Gerek däl","Не требуется"))
            DataRow(l.t("Maglumat","Данные"),l.t("Şu telefonda","На этом телефоне"))
            DataRow(l.t("API","API"),l.t("Bijack mugt MCP · ${Providers.authorizedCount}/${Providers.policies.size}","Bijack бесплатный MCP · ${Providers.authorizedCount}/${Providers.policies.size}"),Gold)
            Text(l.t("Programmada umumy gizlin API açary ýok. Üçünji tarap saýtlarynda olaryň öz giriş düzgünleri bolup biler.","В приложении нет общего секретного API-ключа. На сторонних сайтах действуют их собственные правила входа."),color=Muted,style=MaterialTheme.typography.bodySmall)
        }}
        item{Section{
            Title("DAF CARGO ASIA")
            Text(l.t("Kompaniýanyň içerki programmasy. DAF ýa-da ýük biržalary bilen resmi hyzmatdaşlyk tassyklanmady.","Внутреннее приложение компании. Официальное партнёрство с DAF или грузовыми биржами не подтверждено."),color=Muted,style=MaterialTheme.typography.bodySmall)
            Text("ATLAS · 0.6.1-alpha",style=MaterialTheme.typography.labelSmall,color=Muted)
        }}
    }
    if(edit)ModalBottomSheet(onDismissRequest={edit=false},containerColor=Panel,modifier=Modifier.testTag("atlas_truck_sheet")){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Title(l.t("Ulag sazlamalary","Настройки машины"))
            Field(l.t("Ulag modeli","Модель тягача"),p.truck){p=p.copy(truck=it.take(80))}
            Field(l.t("Döwlet belgi (islege görä)","Госномер (необязательно)"),p.registration){p=p.copy(registration=it.take(40))}
            TrailerSelect(p.trailer,l){p=p.copy(trailer=it)}
            Field(l.t("Ýük göterijilik (t)","Грузоподъёмность (т)"),p.maxTons){p=p.copy(maxTons=it)}
            Field(l.t("Ýangyç sarp ediş (l/100 km)","Расход топлива (л/100 км)"),p.consumption){p=p.copy(consumption=it)}
            CurrencySelect(p.currency,l){p=p.copy(currency=it,fuelPrice="",toll="")}
            Field(l.t("Ýangyç / l","Топливо / л"),p.fuelPrice){p=p.copy(fuelPrice=it)}
            Field(l.t("Adaty ýol çykdajysy","Обычные дорожные расходы"),p.toll){p=p.copy(toll=it)}
            if(!legal)Text(l.t("Sanlary barla.","Проверьте числа."),color=Red)
            Button(onClick={save(p);edit=false},enabled=legal,modifier=Modifier.fillMaxWidth()){Text(l.t("Sazlamalary sakla","Сохранить настройки"))}
        }
    }
}
