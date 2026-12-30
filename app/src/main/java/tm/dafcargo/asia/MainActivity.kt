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
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Bg=Color(0xFF0C1118)
private val Panel=Color(0xFF14202A)
private val Raised=Color(0xFF1D2B36)
private val Border=Color(0xFF30414E)
private val Mint=Color(0xFF78E0C1)
private val Gold=Color(0xFFEAC486)
private val Text=Color(0xFFF0F5F6)
private val Muted=Color(0xFFA3B4BE)
private val Red=Color(0xFFF5A0A4)
private val Dark=darkColorScheme(primary=Mint,onPrimary=Color(0xFF10251F),secondary=Gold,
    background=Bg,onBackground=Text,surface=Panel,onSurface=Text,surfaceVariant=Raised,onSurfaceVariant=Muted,outline=Border,error=Red)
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
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.rgb(12,17,24)))
        setContent { MaterialTheme(colorScheme=Dark) { CargoApp(intent?.getBooleanExtra("open_chat",false)==true,chatRequest) } }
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
    var page by rememberSaveable { mutableStateOf(if(openChat)Page.CHAT else Page.SEARCH) }
    LaunchedEffect(chatRequest){if(chatRequest>0)page=Page.CHAT}
    var profile by remember { mutableStateOf(store.load()) }
    var filter by remember { mutableStateOf(SearchFilter()) }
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
    val matched=remember(active,filter,date){active.filter{it.domain().eligible(filter,date)}}
    val selected=remember(active){active.filter{it.favorite}}
    val navs=listOf(Triple(Page.SEARCH,Icons.Outlined.Search,l.t("Gözleg","Поиск")),
        Triple(Page.GPS,ImageVector.vectorResource(R.drawable.ic_gps),l.t("GPS","GPS")),
        Triple(Page.CHAT,ImageVector.vectorResource(R.drawable.ic_chat),l.t("Çat","Чат")),
        Triple(Page.COST,ImageVector.vectorResource(R.drawable.ic_calculate),l.t("Çykdajy","Расходы")),
        Triple(Page.SETTINGS,Icons.Outlined.Settings,l.t("Sazlama","Настройки")))
    Scaffold(containerColor=Bg,snackbarHost={SnackbarHost(snackbar)},topBar={
        Column {
        Row(Modifier.fillMaxWidth().background(Bg).statusBarsPadding().padding(horizontal=16.dp,vertical=12.dp),
            verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(42.dp).background(Color(0xFF203D36),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
                Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=Mint,modifier=Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(start=11.dp)){
                Text("DAF CARGO ASIA",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                Text(l.t("KOMPANIÝA · LOGISTIKA","КОМПАНИЯ · ЛОГИСТИКА"),style=MaterialTheme.typography.labelSmall,color=Muted)
            }
            TextButton(onClick={ru=!ru;store.language(ru)}) { Text(if(ru)"TM" else "RU",fontWeight=FontWeight.Bold) }
        }
        NetworkStrip(ru)
        }
    },bottomBar={
        NavigationBar(containerColor=Panel,tonalElevation=0.dp){
            navs.forEach{(p,icon,name)->
                NavigationBarItem(selected=page==p||((page==Page.SOURCES||page==Page.FAVORITES)&&p==Page.SEARCH),onClick={page=p},icon={Icon(icon,null)},label={
                    Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                },colors=NavigationBarItemDefaults.colors(indicatorColor=Raised,selectedIconColor=Mint,selectedTextColor=Mint,unselectedIconColor=Muted,unselectedTextColor=Muted))
            }
        }
    }){pad->
        when(page){
            Page.SEARCH->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item {
                    Box(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(18.dp)).border(1.dp,Border,RoundedCornerShape(18.dp)).padding(16.dp)){
                        Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Text(l.t("Halkara ýük gözlegi","Международные грузы"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                                    Text(l.t("Aziýa · Eýran · Täjigistan · Türkmenistan","Азия · Иран · Таджикистан · Туркменистан"),color=Muted,style=MaterialTheme.typography.bodySmall)
                                }
                                BadgeLabel("0/6 API",Gold)
                            }
                            Text(l.t("Hakyky ýükler resmi saýtlarda. Bu programma rugsatsyz maglumat ýygnamaýar.","Реальные грузы на официальных сайтах. Приложение не собирает данные без разрешения."),color=Muted,style=MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                OutlinedButton(onClick={filter=filter.copy(fromCountry="IR",toCountry="TJ",fromCity="",toCity="")},modifier=Modifier.weight(1f)){Text("IR → TJ")}
                                OutlinedButton(onClick={filter=filter.copy(fromCountry="TM",toCountry="UZ",fromCity="",toCity="")},modifier=Modifier.weight(1f)){Text("TM → UZ")}
                            }
                            OutlinedButton(onClick={page=Page.FAVORITES},modifier=Modifier.fillMaxWidth()){
                                Icon(ImageVector.vectorResource(R.drawable.ic_bookmark),null);Spacer(Modifier.width(8.dp));Text(l.t("Saýlanan ýükler","Избранные грузы")+" · "+selected.size)
                            }
                        }
                    }
                }
                item{Section {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Title(l.t("Ugry saýla","Выберите маршрут"),Modifier.weight(1f))
                        IconButton(onClick={filter=filter.reversed()}){Icon(ImageVector.vectorResource(R.drawable.ic_swap_v),l.t("Gaýdyş ugry","Обратный маршрут"),tint=Mint)}
                    }
                    CountrySelect(l.t("Nireden","Откуда"),filter.fromCountry,true,l){filter=filter.copy(fromCountry=it)}
                    Field(l.t("Şäher (islege görä)","Город (необязательно)"),filter.fromCity){filter=filter.copy(fromCity=it)}
                    CountrySelect(l.t("Nirä","Куда"),filter.toCountry,true,l){filter=filter.copy(toCountry=it)}
                    Field(l.t("Şäher (islege görä)","Город (необязательно)"),filter.toCity){filter=filter.copy(toCity=it)}
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Field(l.t("Ýükleniş: başy","Погрузка: с"),filter.pickupFrom,Modifier.weight(1f),"YYYY-MM-DD"){filter=filter.copy(pickupFrom=it)}
                        Field(l.t("Ýükleniş: soňy","Погрузка: до"),filter.pickupTo,Modifier.weight(1f),"YYYY-MM-DD"){filter=filter.copy(pickupTo=it)}
                    }
                    TrailerSelect(filter.trailer,l){filter=filter.copy(trailer=it)}
                    Field(l.t("Maks. agram (t)","Макс. вес (т)"),filter.maxTons){filter=filter.copy(maxTons=it)}
                    Field(l.t("Ýüküň görnüşi","Вид груза"),filter.query){filter=filter.copy(query=it)}
                    if(profile.trailer!=Trailer.ANY || profile.maxTons.isNotBlank()) TextButton(onClick={filter=filter.copy(trailer=profile.trailer,maxTons=profile.maxTons)}){Text(l.t("Ulag sazlamalaryny ulan","Применить параметры машины"))}
                    if(!valid) Text(l.t("Senäni we agramy barla.","Проверьте даты и вес."),color=Red,style=MaterialTheme.typography.bodySmall)
                    Button(onClick={page=Page.SOURCES},enabled=valid,modifier=Modifier.fillMaxWidth().height(48.dp)){Icon(ImageVector.vectorResource(R.drawable.ic_language),null);Spacer(Modifier.width(8.dp));Text(l.t("Resmi saýtlarda gözle","Искать на официальных сайтах"))}
                    OutlinedButton(onClick={filter=filter.reversed()},modifier=Modifier.fillMaxWidth()){Icon(ImageVector.vectorResource(R.drawable.ic_swap_h),null);Spacer(Modifier.width(8.dp));Text(l.t("Gaýdyş ýükleri","Обратные грузы"))}
                }}
                item{Section{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Title(l.t("Ugury yzarlamak","Отслеживание маршрута"))
                            Text(l.t("Diňe täze ýerli ýazgylar; internetde awtomatiki gözleg rugsatsyz öçürilen.","Только новые локальные записи; онлайн-мониторинг без разрешения отключён."),style=MaterialTheme.typography.bodySmall,color=Muted)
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
                item{Row(verticalAlignment=Alignment.CenterVertically){
                    Title(l.t("Ýerli ýazgylar","Локальные записи"),Modifier.weight(1f))
                    BadgeLabel(matched.size.toString(),Mint)
                }}
                if(matched.isEmpty()) item{EmptyCard(l,l.t("Laýyk ýerli ýazgy ýok","Нет подходящих локальных записей"),l.t("Bu resmi biržalarda ýük ýok diýmek däl. Resmi gözlegi aç ýa-da öz rugsatly ýazgyňy goş.","Это не означает, что на биржах нет грузов. Откройте официальный поиск или добавьте разрешённую запись."))}
                items(matched,key={it.id}){r->LoadCard(r,l,onOpen={detail=r},onFavorite={scope.launch{dao.favorite(r.id,!r.favorite)}})}
                item { OutlinedButton(onClick={showAdd=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(8.dp));Text(l.t("Öz rugsatly ýazgym","Добавить свою запись"))}
                    OutlinedButton(onClick={showImport=true},enabled=!importing,modifier=Modifier.fillMaxWidth()){Icon(ImageVector.vectorResource(R.drawable.ic_file_open),null);Spacer(Modifier.width(8.dp));Text(l.t("Kompaniýadan JSON faýly","JSON-файл компании"))}
                }
            }
            Page.SOURCES->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item{Title(l.t("Resmi ýük çeşmeleri","Официальные источники"))}
                item{Section{
                    BadgeLabel(l.t("0 API · 6 resmi saýt","0 API · 6 официальных сайтов"),Gold)
                    Text("${Countries.name(filter.fromCountry,ru).ifBlank{"*"}} → ${Countries.name(filter.toCountry,ru).ifBlank{"*"}}",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text(l.t("Brauzerde barlagy dowam etdir. Filtrleri saýtda tassykla. Diňe YukOn-yň tassyklanan 3 ugry göni açylýar.","Продолжите в браузере. Проверьте фильтры на сайте. Прямые ссылки только для 3 проверенных маршрутов YukOn."),style=MaterialTheme.typography.bodySmall,color=Muted)
                }}
                items(Providers.policies,key={it.id.name}){p->
                    Section{
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Icon(ImageVector.vectorResource(R.drawable.ic_language),null,tint=Mint,modifier=Modifier.size(25.dp))
                            Text(p.id.title,modifier=Modifier.weight(1f).padding(start=10.dp),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                            BadgeLabel(l.t("WEB","САЙТ"),Mint)
                        }
                        Text(if(ru)p.reasonRu else p.reasonTk,color=Muted,style=MaterialTheme.typography.bodySmall)
                        if(p.id==SourceId.COM_STIL) Text(l.t("Saýtda mugt ugur abunalary bar; çeşmäniň öz bildirişini sazlap bolýar.","На сайте есть бесплатные подписки на маршруты; настройте уведомления там."),color=Mint,style=MaterialTheme.typography.bodySmall)
                        if(p.id==SourceId.YUKON) Text(l.t("Eýran → Täjigistan, Türkmenistan ↔ Özbegistan","Иран → Таджикистан, Туркменистан ↔ Узбекистан"),color=Mint,style=MaterialTheme.typography.bodySmall)
                        val allowed=p.id.routeAllowed(filter.fromCountry,filter.toCountry)
                        if(!allowed)Text(l.t("Bu ugur DELLA-nyň ýurt çäklendirmelerine gabat gelmeýär.","Маршрут ограничен правилами DELLA."),color=Red)
                        Button(onClick={if(p.id==SourceId.DELLA)showDella=true else open(p.id.urlFor(filter.fromCountry,filter.toCountry))},
                            enabled=allowed,modifier=Modifier.fillMaxWidth()){
                            Text(l.t("Resmi gözlegi aç","Открыть официальный поиск"),Modifier.weight(1f));Icon(ImageVector.vectorResource(R.drawable.ic_open_external),null)
                        }
                        TextButton(onClick={open(p.docs)}){Text(l.t("API we şertler","API и условия"))}
                    }
                }
            }
            Page.FAVORITES->LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item{Title(l.t("Saýlanan ýükler","Избранные грузы"))}
                item{Text(l.t("Diňe telefonda saklanýar. Möhleti geçen ýazgylar aýrylýar.","Хранятся на телефоне. Просроченные записи удаляются."),color=Muted)}
                if(selected.isEmpty()) item{EmptyCard(l,l.t("Saýlanan ýük ýok","Нет избранных грузов"),l.t("Ýerli ýük kartynyň ýyldyzyna bas.","Нажмите звезду на карточке локального груза."))}
                items(selected,key={it.id}){r->LoadCard(r,l,{detail=r},{scope.launch{dao.favorite(r.id,false)}})}
            }
            Page.GPS->GpsPanel(ru,Modifier.padding(pad))
            Page.CHAT->ChatPanel(ru,Modifier.padding(pad))
            Page.COST->CostPage(l,profile,costFreight,Modifier.padding(pad))
            Page.SETTINGS->ProfilePage(l,profile,Modifier.padding(pad)){p->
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
            onDelete={scope.launch{dao.delete(r.id);detail=null}})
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
@Composable private fun Section(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(16.dp)).border(1.dp,Border,RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun Field(label:String,value:String,modifier:Modifier=Modifier,placeholder:String="",changed:(String)->Unit){
    OutlinedTextField(value,{changed(it.take(1000))},modifier.fillMaxWidth(),label={Text(label)},placeholder={if(placeholder.isNotEmpty())Text(placeholder)},singleLine=true,shape=RoundedCornerShape(11.dp))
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
@Composable private fun LoadCard(r:FreightRecord,l:L,onOpen:()->Unit,onFavorite:()->Unit){val f=r.domain();Section {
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
@Composable private fun FreightDetails(r:FreightRecord,l:L,onClose:()->Unit,onOpen:(String)->Unit,onCalculate:()->Unit,onDelete:()->Unit){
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
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Title(l.t("Ýol çykdajylary","Расходы на рейс"))}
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
            Text(l.t("ÇAKLAMA ARASSA GIRDEJI","РАСЧЁТНАЯ ЧИСТАЯ ВЫРУЧКА"),color=Muted,style=MaterialTheme.typography.labelSmall)
            Text(result?.net?.let{"${it.toPlainString()} ${draft.currency}"}?:"—",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=if((result?.net?.signum()?:0)<0)Red else Mint)
            HorizontalDivider(color=Border)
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

@Composable private fun ProfilePage(l:L,profile:DriverProfile,modifier:Modifier,save:(DriverProfile)->Unit){
    var p by remember(profile){mutableStateOf(profile)}
    val legal=p.truck.length<=80&&p.registration.length<=40&&
        (p.maxTons.isBlank()||positiveDecimal(p.maxTons)!=null)&&
        (p.consumption.isBlank()||positiveDecimal(p.consumption)!=null)&&
        (p.fuelPrice.isBlank()||nonnegativeDecimal(p.fuelPrice)!=null)&&
        (p.toll.isBlank()||nonnegativeDecimal(p.toll)!=null)
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Title(l.t("Meniň ulagym","Моя машина"))}
        item{Section{
            Field(l.t("Ulag modeli","Модель тягача"),p.truck){p=p.copy(truck=it.take(80))}
            Field(l.t("Döwlet belgi (islege görä)","Госномер (необязательно)"),p.registration){p=p.copy(registration=it.take(40))}
            TrailerSelect(p.trailer,l){p=p.copy(trailer=it)}
            Field(l.t("Ýük göterijilik (t)","Грузоподъёмность (т)"),p.maxTons){p=p.copy(maxTons=it)}
            Field(l.t("Ýangyç sarp ediş (l/100 km)","Расход топлива (л/100 км)"),p.consumption){p=p.copy(consumption=it)}
            CurrencySelect(p.currency,l){p=p.copy(currency=it,fuelPrice="",toll="")}
            Field(l.t("Ýangyç / l","Топливо / л"),p.fuelPrice){p=p.copy(fuelPrice=it)}
            Field(l.t("Adaty ýol çykdajysy","Обычные дорожные расходы"),p.toll){p=p.copy(toll=it)}
            if(!legal)Text(l.t("Sanlary barla.","Проверьте числа."),color=Red)
            Button(onClick={save(p)},enabled=legal,modifier=Modifier.fillMaxWidth()){Text(l.t("Sazlamalary sakla","Сохранить настройки"))}
        }}
        item{Section{
            Title(l.t("Howpsuzlyk","Безопасность"))
            DataRow(l.t("Hasap","Аккаунт"),l.t("Gerek däl","Не требуется"))
            DataRow(l.t("Maglumat","Данные"),l.t("Şu telefonda","На этом телефоне"))
            DataRow(l.t("API","API"),l.t("Rugsat ýok · 0/6","Нет разрешения · 0/6"),Gold)
            Text(l.t("Programmada umumy gizlin API açary ýok. Üçünji tarap saýtlarynda olaryň öz giriş düzgünleri bolup biler.","В приложении нет общего секретного API-ключа. На сторонних сайтах действуют их собственные правила входа."),color=Muted,style=MaterialTheme.typography.bodySmall)
        }}
        item{Section{
            Title("DAF CARGO ASIA")
            Text(l.t("Kompaniýanyň içerki programmasy. DAF ýa-da ýük biržalary bilen resmi hyzmatdaşlyk tassyklanmady.","Внутреннее приложение компании. Официальное партнёрство с DAF или грузовыми биржами не подтверждено."),color=Muted,style=MaterialTheme.typography.bodySmall)
            Text("0.4.0-alpha",style=MaterialTheme.typography.labelSmall,color=Muted)
        }}
    }
}
