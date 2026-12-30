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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ArrowBack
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
fun ChatPanel(ru:Boolean,modifier:Modifier=Modifier,onBack:()->Unit={},onSettings:()->Unit={}){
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
    var reply by remember(link?.generation){mutableStateOf<String?>(null)}
    var search by remember(link?.generation){mutableStateOf(false)}
    var query by remember(link?.generation){mutableStateOf("")}
    var menu by remember{mutableStateOf(false)}
    var media by remember(link?.generation){mutableStateOf<MediaDraft?>(null)}
    var showAttach by remember{mutableStateOf(false)}
    var showLocation by remember{mutableStateOf(false)}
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
        if(safe&&g!=null&&messages.isNotEmpty()&&query.isBlank()){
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
            if(ok){text="";reply=null;media=null;error=null;ChatRuntime.bump();ChatRuntime.schedule(ctx)}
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
    LaunchedEffect(resumed){
        if(!resumed)return@LaunchedEffect
        while(true){now=System.currentTimeMillis();delay(30_000)}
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
            showAttach=false;showLocation=false;reply=null;query="";search=false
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
    Column(modifier.fillMaxSize().background(Color(0xFF142430)),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth().background(Color(0xFF22323C)).padding(horizontal=6.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.Filled.ArrowBack,tr(ru,"Karta dolan","Назад к карте"))}
            Box(Modifier.size(44.dp).background(Color(0xFF3D7465),RoundedCornerShape(50)),contentAlignment=Alignment.Center){
                Text(if(driverMode)tr(ru,"E","В")else tr(ru,"S","В"),color=Color.White,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.weight(1f).padding(start=9.dp)){
                Text(if(driverMode)tr(ru,"Ulag eýesi","Владелец")else tr(ru,"Sürüji","Водитель"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                val seen=presence?.takeIf{!it.fromCache&&it.error==null}?.lastSeenAtMillis
                val online=feedOnline&&seen!=null&&now-seen in 0..180_000
                Text(if(online)tr(ru,"Ulgamda","В сети")else if(seen!=null)tr(ru,"Soňky işjeňlik: ","Был(а): ")+stamp(seen)else tr(ru,"Ýagdaý tassyklanmady","Статус неизвестен"),color=if(online)mint else muted,style=MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick={search=!search;if(search)limit=ChatLimits.MAX_HISTORY else query=""},enabled=safe){Icon(Icons.Filled.Search,tr(ru,"Habar gözlegi","Поиск"))}
            Box{
                IconButton(onClick={menu=true}){Icon(Icons.Filled.MoreVert,tr(ru,"Çat menýusy","Меню"))}
                DropdownMenu(menu,{menu=false}){
                    DropdownMenuItem(text={Text(tr(ru,"Sazlamalar","Настройки"))},onClick={menu=false;onSettings()})
                    DropdownMenuItem(text={Text(tr(ru,"Täzele","Обновить"))},onClick={menu=false;scope.launch{
                        try{link=ChatRuntime.verify(ctx);ChatRuntime.schedule(ctx);error=null}catch(_:Exception){notifyError(tr(ru,"Internet ýok.","Нет связи."))}
                    }})
                    DropdownMenuItem(text={Text(tr(ru,"Öňki habarlar","Старые сообщения"))},enabled=safe,onClick={menu=false;limit=(limit+80).coerceAtMost(ChatLimits.MAX_HISTORY)})
                    DropdownMenuItem(text={Text(tr(ru,"Ýerli taryhy arassala","Очистить локальную историю"))},enabled=safe,onClick={menu=false;showClear=true})
                    if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                        DropdownMenuItem(text={Text(tr(ru,"Bildiriş rugsady","Разрешить уведомления"))},onClick={menu=false;notifications.launch(Manifest.permission.POST_NOTIFICATIONS)})
                }
            }
        }
        if(!cloud.configured||uid==null||link==null){
            Text(tr(ru,"Çat üçin Karta bölüminde eýe bilen sürüjini birleşdiriň. Firebase sazlamasy bolmasa elýeterli däl.",
                "Сначала подключите водителя и владельца в GPS. Без настроенного Firebase чат недоступен."),color=gold)
            error?.let{Text(it,color=gold)}
            return@Column
        }
        if(driverMode) Text(tr(ru,"Ulag sürýän wagty telefony ulanmaň.","Не пользуйтесь телефоном за рулём."),
            color=gold,style=MaterialTheme.typography.labelSmall)
        if(!safe) return@Column
        if(search)OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth().padding(horizontal=10.dp),singleLine=true,
            placeholder={Text(tr(ru,"Habarlarda gözle…","Поиск сообщений…"))})
        val visible=remember(messages,query){if(query.isBlank())messages else messages.filter{it.text.contains(query,true)||it.filename?.contains(query,true)==true}}
        lazyMessageList(visible,uid,listState,ru,Modifier.weight(1f),::open){m->
            reply=(m.text.ifBlank{m.filename?:tr(ru,"Goşundy","Вложение")}).take(180)
        }
        if(playing)OutlinedButton(onClick={playback.stop();playing=false}){Text(tr(ru,"Sesi duruz","Остановить звук"))}
        media?.let{draft->
            Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(12.dp)).padding(8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text(draft.filename+" · "+draft.bytes.size/1024+" KB",Modifier.weight(1f),color=mint)
                TextButton(onClick={media=null}){Text(tr(ru,"Ýatyr","Отмена"))}
                Button(onClick={enqueue(draft.kind,draft=draft)}){Text(tr(ru,"Ugrat","Отправить"))}
            }
        }
        error?.let{Text(it,color=gold,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=10.dp))}
        reply?.let{quoted->Row(Modifier.fillMaxWidth().background(Color(0xFF254F42)).padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
            Text(tr(ru,"Jogap: ","Ответ: ")+quoted,Modifier.weight(1f),maxLines=2,style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={reply=null}){Text("×")}
        }}
        val body=if(reply==null)text.trim() else "↪ "+reply+"\n"+text.trim()
        Row(Modifier.fillMaxWidth().background(Color(0xFF20313B)).padding(horizontal=6.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
            FilledTonalIconButton(onClick={showAttach=true},modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_attach),tr(ru,"Paýlaş","Вложение"))
            }
            OutlinedTextField(text,{text=it.take(ChatLimits.MAX_TEXT)},modifier=Modifier.weight(1f),maxLines=3,
                placeholder={Text(tr(ru,"Habar ýaz…","Сообщение"),maxLines=1)},shape=RoundedCornerShape(28.dp))
            FilledTonalIconButton(onClick={
                if(recording){media=voice.finish();recording=false}
                else if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)mic.launch(Manifest.permission.RECORD_AUDIO)
                else runCatching{voice.start{scope.launch{if(recording){media=voice.finish();recording=false}}};recording=true}
                    .onFailure{notifyError(tr(ru,"Ses ýazylmady.","Запись не началась."))}
            },modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(if(recording)R.drawable.ic_stop_recording else R.drawable.ic_voice),if(recording)tr(ru,"Sesi duruz","Остановить запись")else tr(ru,"Ses ýaz","Записать голос"),tint=if(recording)gold else mint)
            }
            FilledIconButton(onClick={if(text.isNotBlank()&&ChatLimits.validText(body))enqueue(MessageKind.TEXT,body)},
                enabled=text.isNotBlank()&&ChatLimits.validText(body),modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_send),tr(ru,"Habar ugrat","Отправить сообщение"))
            }
        }
        Text(tr(ru,"Faýl ≤256 KB · Fon bildirişleri gijigip biler.","Файл ≤256 КБ · фоновые уведомления могут задерживаться."),modifier=Modifier.padding(horizontal=8.dp),style=MaterialTheme.typography.labelSmall,color=muted)
    }
    if(showAttach&&safe)AlertDialog(onDismissRequest={showAttach=false},title={Text(tr(ru,"Paýlaş","Поделиться"))},
        text={Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
            OutlinedButton(onClick={showAttach=false;picker.launch(arrayOf("image/jpeg","image/png","application/pdf","text/plain"))},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Surat / PDF / TXT","Фото / PDF / TXT"))}
            OutlinedButton(onClick={showAttach=false;showLocation=true},modifier=Modifier.fillMaxWidth()){Text(tr(ru,"Ýerleşýän ýer","Геолокация"))}
            Text(tr(ru,"Wideo: mugt tarif üçin tassyklanmady.","Видео: не подтверждено для бесплатного тарифа."),color=muted,style=MaterialTheme.typography.bodySmall)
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

@Composable private fun lazyMessageList(messages:List<LocalMessage>,uid:String?,state:androidx.compose.foundation.lazy.LazyListState,ru:Boolean,modifier:Modifier,open:(LocalMessage)->Unit,reply:(LocalMessage)->Unit){
    LazyColumn(modifier.fillMaxWidth().background(Color(0xFF142430)).padding(horizontal=10.dp),
        state=state,verticalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(vertical=12.dp)){
        if(messages.isEmpty())item{Text(tr(ru,"Habar ýok","Сообщений нет"),color=muted,modifier=Modifier.padding(12.dp))}
        items(messages,key={it.id}){m->
            val own=m.senderUid==uid
            Box(Modifier.fillMaxWidth(),contentAlignment=if(own)Alignment.CenterEnd else Alignment.CenterStart){
                Column(Modifier.widthIn(min=90.dp,max=305.dp).background(if(own)Color(0xFF286251) else Color(0xFF2A3C4A),
                    RoundedCornerShape(topStart=15.dp,topEnd=15.dp,bottomStart=if(own)15.dp else 3.dp,bottomEnd=if(own)3.dp else 15.dp)).padding(10.dp)){
                    when(m.kind){
                        MessageKind.TEXT,MessageKind.FREIGHT->{
                            if(m.kind==MessageKind.TEXT&&m.text.startsWith("↪ ")&&m.text.contains('\n')){
                                Text(m.text.substringBefore('\n'),modifier=Modifier.fillMaxWidth().background(Color(0x22000000),RoundedCornerShape(6.dp)).padding(6.dp),style=MaterialTheme.typography.bodySmall,color=Color(0xFFC2E0D5))
                                Spacer(Modifier.height(4.dp));Text(m.text.substringAfter('\n'),modifier=Modifier.clickable{reply(m)},style=MaterialTheme.typography.bodyLarge)
                            }else Text(m.text,modifier=Modifier.clickable{reply(m)},style=MaterialTheme.typography.bodyLarge)
                        }
                        MessageKind.LOCATION->Text(tr(ru,"Ýerleşýän ýer: ","Геолокация: ")+m.lat+", "+m.lon,modifier=Modifier.clickable{reply(m)})
                        MessageKind.PHOTO,MessageKind.FILE,MessageKind.VOICE->Row(Modifier.clickable{open(m)}.padding(3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                            Box(Modifier.size(42.dp).background(Color(0xFF3D7665),RoundedCornerShape(50)),contentAlignment=Alignment.Center){
                                if(m.kind==MessageKind.VOICE)Text("▶",color=Color.White)else Icon(ImageVector.vectorResource(R.drawable.ic_file_open),null,tint=Color.White)
                            }
                            Column{
                                Text(when(m.kind){MessageKind.PHOTO->tr(ru,"Suraty gör","Фото");MessageKind.VOICE->tr(ru,"Sesli habar","Голосовое");else->m.filename?:tr(ru,"Faýl","Файл")},fontWeight=FontWeight.SemiBold)
                                Text(if(m.kind==MessageKind.VOICE)m.durationMs?.let{(it/1000).toString()+" sek"}?:"—" else tr(ru,"Açmak üçin bas","Нажмите, чтобы открыть"),color=muted,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.End),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        Text("↪",modifier=Modifier.clickable{reply(m)}.padding(horizontal=5.dp),color=muted,style=MaterialTheme.typography.labelMedium)
                        Text(stamp(m.serverAt?:m.createdAt),color=muted,style=MaterialTheme.typography.labelSmall)
                        if(own)Text(when(m.receipt){Receipt.QUEUED->"◷";Receipt.SENT->"✓";Receipt.DELIVERED,Receipt.READ->"✓✓";Receipt.FAILED->"!"},color=if(m.receipt==Receipt.READ)mint else muted,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
