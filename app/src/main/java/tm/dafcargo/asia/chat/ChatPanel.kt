package tm.dafcargo.asia.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import tm.dafcargo.asia.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tm.dafcargo.asia.CargoDb
import tm.dafcargo.asia.FreightRecord
import tm.dafcargo.asia.today
import tm.dafcargo.asia.gps.DriverTracker
import tm.dafcargo.asia.gps.ui.CargoApplication
import tm.dafcargo.asia.chat.cloud.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val mint=Color(0xFF49DFAA)
private val panel=Color(0xFF181E22)
private val ownBubble=Color(0xFF1D493A)
private val muted=Color(0xFFA1AFB6)
private val gold=Color(0xFFEDC27A)
private fun tr(ru:Boolean,tk:String,r:String)=if(ru)r else tk
private fun stamp(ms:Long)=runCatching{Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))}.getOrDefault("—")
private fun timeReceipt(r:Receipt,ru:Boolean)=when(r){
    Receipt.QUEUED->tr(ru,"Nobatda","В очереди");Receipt.SENT->tr(ru,"Iberildi","Отправлено")
    Receipt.DELIVERED->tr(ru,"Gowuşdy","Доставлено");Receipt.READ->tr(ru,"Okaldy","Прочитано")
    Receipt.FAILED->tr(ru,"Iberilmedi","Не отправлено")
}

@Composable
fun ChatPanel(ru:Boolean,modifier:Modifier=Modifier,shareFreightId:String?=null,onShareHandled:()->Unit={}){
    val ctx=LocalContext.current
    val app=ctx.applicationContext as CargoApplication
    val cloud=remember{ChatCloud(ctx)}
    val store=remember{ChatStore.get(ctx)}
    val driver=remember{DriverTracker(ctx)}
    val status by driver.status.collectAsStateWithLifecycle()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val scope=rememberCoroutineScope()
    var resumed by remember{mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    var link by remember{mutableStateOf<ChatLink?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var feedOnline by remember{mutableStateOf(false)}
    var presence by remember{mutableStateOf<PeerPresence?>(null)}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    var uid by remember{mutableStateOf(cloud.currentUid)}
    val driverMode=link?.driverUid==uid && uid!=null
    val network by app.connection.state.collectAsStateWithLifecycle()
    val safe=chatAvailable(resumed,uid,link)
    val safeNow by rememberUpdatedState(safe)
    var text by remember(link?.generation){mutableStateOf("")}
    var media by remember(link?.generation){mutableStateOf<MediaDraft?>(null)}
    var showAttach by remember{mutableStateOf(false)}
    var showLocation by remember{mutableStateOf(false)}
    var showFreight by remember{mutableStateOf(false)}
    var showClear by remember{mutableStateOf(false)}
    var chosenFile by remember{mutableStateOf<LocalMessage?>(null)}
    var image by remember{mutableStateOf<ImageBitmap?>(null)}
    var recording by remember{mutableStateOf(false)}
    var playing by remember{mutableStateOf(false)}
    val voice=remember{VoiceSession(ctx)}
    val playback=remember{VoicePlayback(ctx)}
    var limit by remember{mutableIntStateOf(80)}
    var messages by remember{mutableStateOf<List<LocalMessage>>(emptyList())}
    val rev by ChatRuntime.revision.collectAsStateWithLifecycle()
    val listState=rememberLazyListState()
    var openedGeneration by remember{mutableStateOf<String?>(null)}
    LaunchedEffect(link?.generation,safe,messages.size){
        val g=link?.generation
        if(safe&&g!=null&&messages.isNotEmpty()){
            val lastVisible=listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            if(openedGeneration!=g||lastVisible>=messages.lastIndex-3){
                openedGeneration=g
                listState.scrollToItem(messages.lastIndex)
            }
        }
    }
    fun notifyError(t:String){error=t}
    fun enqueue(kind:MessageKind,body:String="",draft:MediaDraft?=null,lat:Double?=null,lon:Double?=null){
        val pair=link?:return
        val me=uid?:return
        if(!safeNow||pair.peer(me)==null)return
        val m=LocalMessage(generation=pair.generation,senderUid=me,kind=kind,text=body,mime=draft?.mime,
            filename=draft?.filename,bytes=draft?.bytes,lat=lat,lon=lon,durationMs=draft?.durationMs)
        scope.launch{
            val ok=withContext(Dispatchers.IO){store.enqueue(m)}
            if(ok){text="";media=null;error=null;ChatRuntime.bump();ChatRuntime.schedule(ctx)}
            else notifyError(tr(ru,"Habar saklanmady: çäk ýa-da ygtyýar.","Не сохранено: лимит или нет разрешения."))
        }
    }
    DisposableEffect(lifecycle){
        val listener=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_RESUME)resumed=true
            if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP){
                resumed=false;ChatRuntime.visibleGeneration=null;recording=false;voice.cancel();playback.stop();playing=false
            }
        }
        lifecycle.addObserver(listener)
        onDispose{lifecycle.removeObserver(listener);voice.cancel();playback.stop();ChatRuntime.visibleGeneration=null}
    }
    LaunchedEffect(resumed,showLocation){
        if(!resumed||!showLocation)return@LaunchedEffect
        while(true){now=System.currentTimeMillis();delay(15_000)}
    }
    LaunchedEffect(resumed,rev){
        if(!resumed)return@LaunchedEffect
        uid=cloud.currentUid
        val cached=withContext(Dispatchers.IO){ChatRuntime.cachedLink(ctx)}
        if(link==null||cached?.generation!=link?.generation)link=cached
        if(cached==null&&uid!=null&&cloud.configured){
            try{link=ChatRuntime.verify(ctx);ChatRuntime.startPeriodicIfPaired(ctx);if(link!=null)ChatRuntime.schedule(ctx)}
            catch(_:Exception){error=tr(ru,"Baglanyşyk ýok, soň gaýtadan synanyşyň.","Связь недоступна, повторите позже.")}
        }
    }
    LaunchedEffect(link,resumed,network.revision){
        feedOnline=false;presence=null
        val pair=link?:return@LaunchedEffect
        if(!resumed)return@LaunchedEffect
        ChatRuntime.startPeriodicIfPaired(ctx)
        launch{
            cloud.observe(pair).collect{feed->
                feedOnline=!feed.fromCache&&feed.error==null
                if(feed.error!=null){
                    try{val verified=ChatRuntime.verify(ctx);if(verified?.generation!=pair.generation){link=verified;messages=emptyList()}}
                    catch(_:Exception){/* offline; retain last authorized cache */}
                }
                else ChatRuntime.mergeFeed(ctx,pair,feed)
            }
        }
        launch { cloud.observePresence(pair).collect{presence=it} }
        launch{
            while(true){runCatching{cloud.publishPresence(pair)};delay(90_000)}
        }
        ChatRuntime.schedule(ctx)
    }
    LaunchedEffect(link,rev,limit){
        val pair=link
        messages=if(pair==null)emptyList() else withContext(Dispatchers.IO){store.history(pair.generation,limit)}
        if(pair!=null&&withContext(Dispatchers.IO){store.isRevoked(pair.generation)}){link=null;messages=emptyList()}
    }
    LaunchedEffect(safe,link){
        ChatRuntime.visibleGeneration=if(safe)link?.generation else null
        if(!safe){
            voice.cancel();recording=false;playback.stop();playing=false;image=null
            showAttach=false;showLocation=false;showFreight=false
        }
    }
    // Only items actually rendered while this foreground conversation is safe are eligible for read.
    LaunchedEffect(link,safe,messages.size){
        val pair=link?:return@LaunchedEffect
        if(!safe)return@LaunchedEffect
        snapshotFlow{listState.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}.toSet()}
            .distinctUntilChanged().collectLatest{visible->
                if(visible.isNotEmpty()){
                    delay(450)
                    if(resumed&&safeNow&&ChatRuntime.visibleGeneration==pair.generation)
                        ChatRuntime.acknowledgeRead(ctx,pair,visible)
                }
            }
    }
    val notifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(!granted)notifyError(tr(ru,"Bildiriş rugsady berilmedi.","Нет разрешения на уведомления."))
    }
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){granted->
        if(granted[Manifest.permission.ACCESS_FINE_LOCATION]==true)
            notifyError(tr(ru,"GPS rugsady berildi. Ýerleşişi gaýtadan saýlaň.","Геолокация разрешена. Выберите её ещё раз."))
        else notifyError(tr(ru,"Takyk GPS rugsady ýok. Koordinaty el bilen giriziň.","Нет точного GPS. Введите координаты вручную."))
    }
    val mic=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(!granted)notifyError(tr(ru,"Mikrofona rugsat gerek.","Нужно разрешение на микрофон."))
        else notifyError(tr(ru,"Rugsat berildi. Ýazgyny başlaň.","Разрешение получено. Нажмите запись."))
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val generation=link?.generation
        if(uri!=null&&generation!=null)scope.launch{
            try{val picked=withContext(Dispatchers.IO){ChatMedia.pick(ctx,uri)}
                if(link?.generation==generation && withContext(Dispatchers.IO){!store.isRevoked(generation)})media=picked}
            catch(_:Exception){notifyError(tr(ru,"Faýl görnüşi ýa-da ölçegi gabat gelenok (256 KB).","Тип или размер файла не подходит (256 КБ)."))}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        val file=chosenFile;chosenFile=null
        if(uri!=null&&file!=null)scope.launch{
            try{withContext(Dispatchers.IO){ctx.contentResolver.openOutputStream(uri)?.use{it.write(file.bytes?:error("Missing file"))}?:error("No file")}}
            catch(_:Exception){notifyError(tr(ru,"Faýl saklanmady.","Файл не сохранён."))}
        }
    }
    fun open(m:LocalMessage){
        val pair=link?:return
        if(!safeNow)return
        scope.launch{
            val full=withContext(Dispatchers.IO){store.attachment(pair.generation,m.id)}?:return@launch
            val bytes=full.bytes?:return@launch
            if(!safeNow||!ChatLimits.validMedia(full.mime,bytes)){notifyError(tr(ru,"Faýl açylmady.","Файл не открыт."));return@launch}
            when(full.kind){
                MessageKind.PHOTO-> image=withContext(Dispatchers.IO){
                    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                    if(bounds.outWidth !in 1..8192||bounds.outHeight !in 1..8192)null
                    else{
                        var sample=1
                        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})?.asImageBitmap()
                    }
                }
                MessageKind.VOICE->{runCatching{playback.play(bytes){playing=false};playing=true}.onFailure{notifyError(tr(ru,"Ses açylmady.","Аудио не открыто."))}}
                MessageKind.FILE->{chosenFile=full;save.launch(full.filename?:"attachment")}
                else->Unit
            }
        }
    }
    Column(modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(42.dp).background(Color(0xFF143329),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
                Text(if(driverMode)tr(ru,"E","В")else tr(ru,"S","В"),color=mint,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.weight(1f).padding(start=10.dp)){
                Text(if(driverMode)tr(ru,"Ulag eýesi","Владелец")else tr(ru,"Sürüji","Водитель"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                Text(if(feedOnline)tr(ru,"Baglanyşdy","Связь установлена")else tr(ru,"Offline / garaşylýar","Офлайн / ожидание"),color=if(feedOnline)mint else gold,style=MaterialTheme.typography.labelSmall)
                presence?.takeIf{!it.fromCache&&it.error==null}?.lastSeenAtMillis?.let{seen->
                    Text(tr(ru,"Soňky işjeňlik: ","Был(а) активен: ")+stamp(seen),style=MaterialTheme.typography.labelSmall,color=muted)
                }
            }
            TextButton(onClick={scope.launch{
                try{link=ChatRuntime.verify(ctx);ChatRuntime.schedule(ctx);error=null}
                catch(_:Exception){notifyError(tr(ru,"Internet ýok.","Нет связи."))}
            }}){Text(tr(ru,"Täzele","Обновить"))}
        }
        if(!cloud.configured||uid==null||link==null){
            Text(tr(ru,"Çat üçin GPS bölüminde eýe bilen sürüjini birleşdiriň. Firebase sazlamasy bolmasa elýeterli däl.",
                "Сначала подключите водителя и владельца в GPS. Без настроенного Firebase чат недоступен."),color=gold)
            error?.let{Text(it,color=gold)}
            return@Column
        }
        if(driverMode) Text(tr(ru,"Ulag sürýän wagty telefony ulanmaň.","Не пользуйтесь телефоном за рулём."),
            color=gold,style=MaterialTheme.typography.labelSmall)
        if(!safe) return@Column
        var menu by remember{mutableStateOf(false)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Text(tr(ru,"Şahsy çat","Личный чат"),color=muted,style=MaterialTheme.typography.labelMedium)
            Box{
                TextButton(onClick={menu=true}){Text("⋮",style=MaterialTheme.typography.titleLarge)}
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    DropdownMenuItem(text={Text(tr(ru,"Öňki habarlar","Старые сообщения"))},onClick={menu=false;limit=(limit+80).coerceAtMost(ChatLimits.MAX_HISTORY)})
                    DropdownMenuItem(text={Text(tr(ru,"Ýerli taryhy arassala","Очистить локальную историю"))},onClick={menu=false;showClear=true})
                    if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                        DropdownMenuItem(text={Text(tr(ru,"Bildiriş rugsady","Разрешить уведомления"))},onClick={menu=false;notifications.launch(Manifest.permission.POST_NOTIFICATIONS)})
                }
            }
        }
        lazyMessageList(messages,uid,listState,ru,Modifier.weight(1f),::open)
        if(playing)OutlinedButton(onClick={playback.stop();playing=false}){Text(tr(ru,"Sesi duruz","Остановить звук"))}
        media?.let{draft->
            Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(12.dp)).padding(8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text(draft.filename+" · "+draft.bytes.size/1024+" KB",Modifier.weight(1f),color=mint)
                TextButton(onClick={media=null}){Text(tr(ru,"Ýatyr","Отмена"))}
                Button(onClick={enqueue(draft.kind,draft=draft)}){Text(tr(ru,"Ugrat","Отправить"))}
            }
        }
        error?.let{Text(it,color=gold,style=MaterialTheme.typography.bodySmall)}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            FilledTonalIconButton(onClick={showAttach=true},modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_attach),tr(ru,"Paýlaş","Вложение"))
            }
            OutlinedTextField(text,{text=it.take(ChatLimits.MAX_TEXT)},modifier=Modifier.weight(1f),maxLines=3,
                placeholder={Text(tr(ru,"Habar","Сообщение"),maxLines=1)},shape=RoundedCornerShape(14.dp))
            FilledTonalIconButton(onClick={
                if(recording){media=voice.finish();recording=false}
                else if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)mic.launch(Manifest.permission.RECORD_AUDIO)
                else runCatching{voice.start{scope.launch{if(recording){media=voice.finish();recording=false}}};recording=true}
                    .onFailure{notifyError(tr(ru,"Ses ýazylmady.","Запись не началась."))}
            },modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(if(recording)R.drawable.ic_stop_recording else R.drawable.ic_voice),if(recording)tr(ru,"Sesi duruz","Остановить запись")else tr(ru,"Ses ýaz","Записать голос"),tint=if(recording)gold else mint)
            }
            FilledIconButton(onClick={if(ChatLimits.validText(text))enqueue(MessageKind.TEXT,text.trim())},
                enabled=ChatLimits.validText(text),modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_send),tr(ru,"Habar ugrat","Отправить сообщение"))
            }
        }
        Text(tr(ru,"Faýl ≤256 KB · Fon bildirişleri gijigip biler.","Файл ≤256 КБ · фоновые уведомления могут задерживаться."),
            style=MaterialTheme.typography.labelSmall,color=muted)
    }
    if(showAttach&&safe)AlertDialog(onDismissRequest={showAttach=false},title={Text(tr(ru,"Paýlaş","Поделиться"))},
        text={Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
            OutlinedButton(onClick={showAttach=false;picker.launch(arrayOf("image/jpeg","image/png","application/pdf","text/plain"))},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Surat / PDF / TXT","Фото / PDF / TXT"))}
            OutlinedButton(onClick={showAttach=false;showLocation=true},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Ýerleşýän ýer","Геолокация"))}
            OutlinedButton(onClick={showAttach=false;showFreight=true},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Saýlanan ýük","Выбранный груз"))}
        }},confirmButton={TextButton(onClick={showAttach=false}){Text(tr(ru,"Ýap","Закрыть"))}})
    if(showLocation&&safe){
        var lat by remember{mutableStateOf("")};var lon by remember{mutableStateOf("")}
        var requesting by remember{mutableStateOf(false)}
        var fixError by remember{mutableStateOf(false)}
        LaunchedEffect(requesting){
            if(requesting){
                val point=currentChatPoint(ctx)
                if(point!=null){lat=point.first.toString();lon=point.second.toString()}
                else fixError=true
                requesting=false
            }
        }
        AlertDialog(onDismissRequest={showLocation=false},title={Text(tr(ru,"Ýeri el bilen paýlaş","Отправить точку вручную"))},
            text={Column{
                val sample=status.lastSample
                if(driverMode&&status.sharing&&sample!=null&&sample.active&&now-sample.measuredAtMillis in 0..120_000&&ChatLimits.validCoordinate(sample.lat,sample.lon)){
                    Button(onClick={lat=sample.lat.toString();lon=sample.lon.toString()}){Text(tr(ru,"Soňky GPS nokady","Последняя точка GPS"))}
                }
                OutlinedButton(onClick={
                    if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED){
                        fixError=false;requesting=true
                    }else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                },enabled=!requesting,modifier=Modifier.fillMaxWidth()){
                    Text(if(requesting)tr(ru,"GPS garaşylýar…","Ожидание GPS…")else tr(ru,"Häzirki ýerimi al","Получить мою геопозицию"))
                }
                if(fixError)Text(tr(ru,"GPS nokady alynmady. El bilen girizip bilersiňiz.","Не получена GPS-точка. Можно ввести вручную."),color=gold)
                OutlinedTextField(lat,{lat=it.take(24)},label={Text(tr(ru,"Giňlik","Широта"))})
                OutlinedTextField(lon,{lon=it.take(24)},label={Text(tr(ru,"Uzynlyk","Долгота"))})
                Text(tr(ru,"Diňe saýlan nokadyňyz iberiler.","Отправляется только выбранная точка."),color=muted)
            }},confirmButton={Button(onClick={enqueue(MessageKind.LOCATION,lat=lat.toDoubleOrNull(),lon=lon.toDoubleOrNull());showLocation=false},
                enabled=ChatLimits.validCoordinate(lat.toDoubleOrNull(),lon.toDoubleOrNull())){Text(tr(ru,"Ugrat","Отправить"))}},
            dismissButton={TextButton(onClick={showLocation=false}){Text(tr(ru,"Ýatyr","Отмена"))}})
    }
    if(shareFreightId!=null&&safe){
        val rows by remember{CargoDb.get(ctx).freight().observe()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val row=rows.firstOrNull{it.id==shareFreightId&&!it.domain().expired(today())}
        AlertDialog(onDismissRequest=onShareHandled,title={Text(tr(ru,"Ýüki paýlaş","Поделиться грузом"))},
            text={Text(row?.let(::freightSummary)?:tr(ru,"Ýazgy garaşylýar ýa-da möhleti geçdi.","Ожидание записи или истёк срок."))},
            confirmButton={Button(onClick={row?.takeUnless{it.domain().expired(today())}?.let{enqueue(MessageKind.FREIGHT,freightSummary(it))};onShareHandled()},enabled=row!=null){Text(tr(ru,"Ugrat","Отправить"))}},
            dismissButton={TextButton(onClick=onShareHandled){Text(tr(ru,"Ýatyr","Отмена"))}})
    }
    if(showFreight&&safe){
        val rows by remember{CargoDb.get(ctx).freight().observe()}.collectAsStateWithLifecycle(initialValue=emptyList())
        AlertDialog(onDismissRequest={showFreight=false},title={Text(tr(ru,"Ýerli ýük saýlaň","Выберите локальный груз"))},
            text={LazyColumn(Modifier.heightIn(max=300.dp)){items(rows.filter{!it.domain().expired(today())}){r->
                OutlinedButton(onClick={enqueue(MessageKind.FREIGHT,freightSummary(r));showFreight=false},modifier=Modifier.fillMaxWidth()){
                    Text(r.fromCity+" → "+r.toCity+" · "+r.cargo)
                }
            }}},confirmButton={TextButton(onClick={showFreight=false}){Text(tr(ru,"Ýap","Закрыть"))}})
    }
    image?.takeIf{safe}?.let{pic->
        AlertDialog(onDismissRequest={image=null},text={Image(pic,tr(ru,"Surat","Фото"),Modifier.fillMaxWidth())},
            confirmButton={TextButton(onClick={image=null}){Text(tr(ru,"Ýap","Закрыть"))}})
    }
    if(showClear&&safe)AlertDialog(onDismissRequest={showClear=false},title={Text(tr(ru,"Ýerli okalan taryhy aýyrmalymy?","Удалить прочитанную локальную историю?"))},
        text={Text(tr(ru,"Iberilmedik habarlar saklanar. Bulutdaky habarlar täzeden görünip biler.","Неотправленные сообщения сохранятся. Облачные сообщения могут появиться снова."))},
        confirmButton={Button(onClick={showClear=false;val pair=link;val me=uid;if(pair!=null&&me!=null)scope.launch{
            withContext(Dispatchers.IO){store.clearHistory(pair.generation,me)};ChatRuntime.bump()
        }}){Text(tr(ru,"Aýyr","Удалить"))}},dismissButton={TextButton(onClick={showClear=false}){Text(tr(ru,"Ýatyr","Отмена"))}})
}

@Composable private fun lazyMessageList(messages:List<LocalMessage>,uid:String?,state:androidx.compose.foundation.lazy.LazyListState,ru:Boolean,modifier:Modifier,open:(LocalMessage)->Unit){
    LazyColumn(modifier.fillMaxWidth().background(Color(0xFF11171B),RoundedCornerShape(14.dp)).padding(8.dp),
        state=state,verticalArrangement=Arrangement.spacedBy(8.dp)){
        if(messages.isEmpty())item{Text(tr(ru,"Habar ýok","Сообщений нет"),color=muted,modifier=Modifier.padding(12.dp))}
        items(messages,key={it.id}){m->
            val own=m.senderUid==uid
            Box(Modifier.fillMaxWidth(),contentAlignment=if(own)Alignment.CenterEnd else Alignment.CenterStart){
                Column(Modifier.fillMaxWidth(.85f).background(if(own)ownBubble else Color(0xFF222C33),RoundedCornerShape(12.dp)).padding(10.dp)){
                    when(m.kind){
                        MessageKind.TEXT,MessageKind.FREIGHT->Text(m.text)
                        MessageKind.LOCATION->Text(tr(ru,"Ýerleşýän ýer: ","Геолокация: ")+m.lat+", "+m.lon)
                        MessageKind.PHOTO,MessageKind.FILE,MessageKind.VOICE->OutlinedButton(onClick={open(m)}){
                            Text(when(m.kind){MessageKind.PHOTO->tr(ru,"Suraty gör","Фото");MessageKind.VOICE->tr(ru,"Sesi diňle","Прослушать");else->tr(ru,"Faýly sakla: ","Сохранить: ")+m.filename})
                        }
                    }
                    Text(stamp(m.serverAt?:m.createdAt)+(if(own)" · "+timeReceipt(m.receipt,ru)else ""),
                        color=if(own&&m.receipt==Receipt.READ)mint else muted,style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
private fun freightSummary(f:FreightRecord):String=buildString{
    append(f.fromCountry+" "+f.fromCity+" → "+f.toCountry+" "+f.toCity)
    append("\n"+f.cargo);f.tons?.let{append(" · "+it+" t")}
    f.price?.let{append("\n"+it+" "+f.currency.orEmpty())}
    f.pickupDate?.let{append("\n"+it)}
    append("\n"+f.sourceLabel)
}.take(1500)
