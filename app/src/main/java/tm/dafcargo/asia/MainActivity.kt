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
private enum class Page{GPS,CHAT,COST,SETTINGS,CALCULATOR,SEARCH,SOURCES,FAVORITES}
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
    val scope=rememberCoroutineScope()
    val snackbar=remember{SnackbarHostState()}
    var ru by rememberSaveable{mutableStateOf(store.russian())}
    val l=L(ru)
    var page by rememberSaveable{mutableStateOf(if(openChat) Page.CHAT else Page.GPS)}
    var previous by rememberSaveable{mutableStateOf(Page.GPS)}
    var profile by remember{mutableStateOf(store.load())}
    var expandedMap by remember{mutableStateOf(false)}
    var gpsControls by remember{mutableStateOf(false)}
    LaunchedEffect(page){if(page!=Page.GPS){expandedMap=false;gpsControls=false}}
    fun settings(){previous=page;page=Page.SETTINGS}
    LaunchedEffect(chatRequest){if(chatRequest>0)page=Page.CHAT}
    LaunchedEffect(page){if(page in listOf(Page.SEARCH,Page.SOURCES,Page.FAVORITES))page=Page.GPS}
    // Preserve the old Room database and previous messages; stop legacy periodic freight alerts.
    LaunchedEffect(Unit){LocalAlerts.disable(context)}
    androidx.activity.compose.BackHandler(page==Page.SETTINGS||page==Page.CALCULATOR){page=if(page==Page.CALCULATOR)Page.COST else previous}
    val navs=listOf(
        Triple(Page.GPS,ImageVector.vectorResource(R.drawable.ic_gps),l.t("Karta","Карта")),
        Triple(Page.CHAT,ImageVector.vectorResource(R.drawable.ic_chat),l.t("Çat","Чат")),
        Triple(Page.COST,ImageVector.vectorResource(R.drawable.ic_calculate),l.t("Hasap","Финансы")))
    Scaffold(containerColor=Bg,snackbarHost={SnackbarHost(snackbar)},contentWindowInsets=WindowInsets.safeDrawing,bottomBar={
        if(page!=Page.SETTINGS&&page!=Page.CALCULATOR&&!(page==Page.GPS&&expandedMap)) NavigationBar(containerColor=Color(0xFF1B2B31),tonalElevation=0.dp){
            navs.forEach{(p,icon,name)->
                NavigationBarItem(modifier=Modifier.testTag("atlas_nav_"+p.name),selected=page==p,onClick={page=p},
                    icon={Icon(icon,null)},label={Text(name,maxLines=1,style=MaterialTheme.typography.labelMedium)},
                    colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF2D5245),selectedIconColor=Mint,selectedTextColor=Mint,unselectedIconColor=Muted,unselectedTextColor=Muted))
            }
        }
    }){pad->
        val m=Modifier.fillMaxSize().padding(pad)
        when(page){
            Page.GPS,Page.SEARCH,Page.SOURCES,Page.FAVORITES->GpsPanel(ru,m,onChat={page=Page.CHAT},onSettings={settings()},initialControls=gpsControls,onExpand={expandedMap=it},truckName=profile.truck.ifBlank{"DAF"},registration=profile.registration)
            Page.CHAT->ChatPanel(ru,m,onBack={page=Page.GPS},onSettings={settings()})
            Page.COST->PrivateLedgerPanel(ru,m,profile.currency,onSettings={settings()},onCalculator={page=Page.CALCULATOR})
            Page.CALCULATOR->Column(m){
                Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){TextButton(onClick={page=Page.COST}){Text("‹ "+l.t("Yza","Назад"))};Title(l.t("Sapar hasaby","Расчёт рейса"))}
                CostPage(l,profile,null,Modifier.weight(1f))
            }
            Page.SETTINGS->Column(m){
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){TextButton(onClick={page=previous}){Text("‹ "+l.t("Yza","Назад"))};Text(l.t("Sazlamalar","Настройки"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)}
                ProfilePage(l,profile,Modifier.weight(1f),onGps={gpsControls=true;page=Page.GPS},onFinance={page=Page.COST},onChat={page=Page.CHAT},onLanguage={ru=!ru;store.language(ru)}){p->
                    profile=p;store.save(p);scope.launch{snackbar.showSnackbar(l.t("Ulag sazlandy","Машина сохранена"))}
                }
            }
        }
    }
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
@Composable private fun ProfilePage(l:L,profile:DriverProfile,modifier:Modifier,onGps:()->Unit,onFinance:()->Unit,onChat:()->Unit,onLanguage:()->Unit,save:(DriverProfile)->Unit){
    var edit by rememberSaveable{mutableStateOf(false)}
    var p by remember(profile){mutableStateOf(profile)}
    val ctx=LocalContext.current
    val prefs=remember{ctx.getSharedPreferences("private_map",android.content.Context.MODE_PRIVATE)}
    var night by remember{mutableStateOf(prefs.getBoolean("night",false))}
    fun androidSettings(intent:Intent){runCatching{ctx.startActivity(intent)}}
    val legal=p.truck.length<=80&&p.registration.length<=40&&
        (p.maxTons.isBlank()||positiveDecimal(p.maxTons)!=null)&&
        (p.consumption.isBlank()||positiveDecimal(p.consumption)!=null)&&
        (p.fuelPrice.isBlank()||nonnegativeDecimal(p.fuelPrice)!=null)&&
        (p.toll.isBlank()||nonnegativeDecimal(p.toll)!=null)
    LazyColumn(modifier.fillMaxSize().testTag("private_settings_list"),contentPadding=PaddingValues(horizontal=15.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Section(Color(0xFF24463A)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(54.dp).background(Color(0xFF396754),RoundedCornerShape(17.dp)),contentAlignment=Alignment.Center){Icon(ImageVector.vectorResource(R.drawable.ic_truck),null,tint=Mint,modifier=Modifier.size(30.dp))}
                Column(Modifier.weight(1f).padding(start=12.dp)){
                    Text(l.t("ŞAHSY ULAG","ЛИЧНАЯ МАШИНА"),color=Muted,style=MaterialTheme.typography.labelSmall)
                    Text(profile.truck.ifBlank{"DAF"},fontWeight=FontWeight.Bold,style=MaterialTheme.typography.headlineSmall)
                    Text(profile.registration.ifBlank{l.t("Döwlet belgi ýok","Госномер не указан")},color=Muted,style=MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick={p=profile;edit=true},modifier=Modifier.testTag("atlas_edit_truck")){Icon(Icons.Filled.Edit,l.t("Ulagy sazla","Редактировать"))}
            }
        }}
        item{Text(l.t("Hasap we birleşme","Учёт и подключение"),color=Muted,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelLarge)}
        item{Section{
            SettingLink(ImageVector.vectorResource(R.drawable.ic_truck),l.t("Ulanyş režimi","Режим работы"),l.t("Ulag eýesi / sürüji","Владелец / водитель"),onGps)
            HorizontalDivider(color=Border)
            SettingLink(ImageVector.vectorResource(R.drawable.ic_gps),l.t("Eýe – sürüji","Владелец – водитель"),l.t("Howpsuz birleşme we GPS razylygy","Безопасная связь и согласие"),onGps)
        }}
        item{Text(l.t("Karta we GPS","Карта и GPS"),color=Muted,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelLarge)}
        item{Section{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                SettingIcon(ImageVector.vectorResource(R.drawable.ic_gps))
                Column(Modifier.weight(1f)){Text(l.t("Gijeki karta","Ночной вид"),fontWeight=FontWeight.SemiBold);Text(l.t("Garaňky raster görnüşi","Затемнение карты"),color=Muted,style=MaterialTheme.typography.bodySmall)}
                Switch(checked=night,onCheckedChange={night=it;prefs.edit().putBoolean("night",it).apply()})
            }
            HorizontalDivider(color=Border)
            SettingLink(ImageVector.vectorResource(R.drawable.ic_gps),l.t("GPS paýlaşmagy","Передача GPS"),l.t("Diňe rugsatly iş saparynda","Только разрешённый рейс"),onGps)
        }}
        item{Text(l.t("Çat we bildirişler","Чат и уведомления"),color=Muted,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelLarge)}
        item{Section{
            SettingLink(ImageVector.vectorResource(R.drawable.ic_chat),l.t("Şahsy çat","Личный чат"),l.t("Habarlar we media","Сообщения и вложения"),onChat)
            HorizontalDivider(color=Border)
            SettingLink(Icons.Filled.Notifications,l.t("Bildirişler we ses","Уведомления и звук"),l.t("Android sazlamalary","Настройки Android"),{androidSettings(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,ctx.packageName))})
            Text(l.t("GPS iş wagty hökmany bildiriş görkezilýär.","Во время GPS обязательно видимое уведомление."),color=Muted,style=MaterialTheme.typography.bodySmall)
        }}
        item{Text(l.t("Maglumatlar we howpsuzlyk","Данные и безопасность"),color=Muted,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelLarge)}
        item{Section{
            NetworkStrip(l.ru)
            HorizontalDivider(color=Border)
            SettingLink(ImageVector.vectorResource(R.drawable.ic_file_open),l.t("Maliýe nusgasy","Копия учёта"),l.t("JSON eksport","Экспорт JSON"),onFinance)
            HorizontalDivider(color=Border)
            SettingLink(Icons.Filled.Info,l.t("Gizlinlik we rugsatlar","Конфиденциальность и разрешения"),l.t("GPS, mikrofon we media","GPS, микрофон и медиа"),{androidSettings(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)))})
            HorizontalDivider(color=Border)
            Box(Modifier.testTag("atlas_language")){SettingLink(ImageVector.vectorResource(R.drawable.ic_language),l.t("Dil","Язык"),l.t("Türkmençe","Русский"),onLanguage)}
        }}
        item{Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Text("DAF CARGO ASIA",fontWeight=FontWeight.Bold,color=Muted)
            Text("PRIVATE EDITION · 0.7.0-alpha",style=MaterialTheme.typography.labelSmall,color=Muted)
        }}
    }
    if(edit)ModalBottomSheet(onDismissRequest={edit=false},containerColor=Panel,modifier=Modifier.testTag("atlas_truck_sheet")){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Title(l.t("Ulag sazlamalary","Настройки машины"))
            Field(l.t("Ulag modeli","Модель тягача"),p.truck){p=p.copy(truck=it.take(80))}
            Field(l.t("Döwlet belgi (islege görä)","Госномер (необязательно)"),p.registration){p=p.copy(registration=it.take(40))}
            Field(l.t("Ýangyç sarp ediş (l/100 km)","Расход топлива (л/100 км)"),p.consumption){p=p.copy(consumption=it)}
            CurrencySelect(p.currency,l){p=p.copy(currency=it,fuelPrice="",toll="")}
            Field(l.t("Ýangyç / l","Топливо / л"),p.fuelPrice){p=p.copy(fuelPrice=it)}
            Field(l.t("Adaty ýol çykdajysy","Обычные дорожные расходы"),p.toll){p=p.copy(toll=it)}
            if(!legal)Text(l.t("Sanlary barla.","Проверьте числа."),color=Red)
            Button(onClick={save(p);edit=false},enabled=legal,modifier=Modifier.fillMaxWidth()){Text(l.t("Sazlamalary sakla","Сохранить настройки"))}
        }
    }
}


@Composable private fun SettingIcon(icon:ImageVector){
    Box(Modifier.size(40.dp).background(Color(0xFF2C3C38),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
        Icon(icon,null,tint=Color(0xFFB2E4CC),modifier=Modifier.size(22.dp))
    }
}
@Composable private fun SettingLink(icon:ImageVector,title:String,detail:String,onClick:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        SettingIcon(icon)
        Column(Modifier.weight(1f)){Text(title,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyMedium);Text(detail,color=Muted,style=MaterialTheme.typography.bodySmall)}
        Text("›",color=Muted,style=MaterialTheme.typography.titleLarge)
    }
}
