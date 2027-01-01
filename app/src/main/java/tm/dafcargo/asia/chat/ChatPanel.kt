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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import tm.dafcargo.asia.Person
import tm.dafcargo.asia.label
import tm.dafcargo.asia.Avatar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import android.widget.VideoView
import android.widget.MediaController
import tm.dafcargo.asia.gps.ui.CargoApplication
import tm.dafcargo.asia.chat.cloud.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val mint=Color(0xFF65DDB4)
private val panel=Color(0xFF181E22)
private val ownBubble=Color(0xFF1D493A)
private val muted=Color(0xFFA1AFB6)
private val gold=Color(0xFFEDC27A)
private fun stamp(ms:Long)=runCatching{Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))}.getOrDefault("—")
private fun dayStamp(ms:Long)=runCatching{Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}.getOrDefault("—")
private fun timeReceipt(r:Receipt)=when(r){
    Receipt.QUEUED->"Nobatda";Receipt.SENT->"Iberildi"
    Receipt.DELIVERED->"Gowuşdy";Receipt.READ->"Okaldy"
    Receipt.FAILED->"Iberilmedi"
}

@Composable
fun ChatPanel(modifier:Modifier=Modifier,onBack:()->Unit={},onSettings:()->Unit={}){
    val ctx=LocalContext.current
    val app=ctx.applicationContext as CargoApplication
    val cloud=remember{ChatCloud(ctx)}
    val store=remember{ChatStore.get(ctx)}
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
    var selected by remember(link?.generation){mutableStateOf<LocalMessage?>(null)}
    var video by remember(link?.generation){mutableStateOf<java.io.File?>(null)}
    var peaks by remember{mutableStateOf(emptyList<Int>())}
    var posting by remember{mutableStateOf(false)}
    var playing by remember{mutableStateOf(false)}
    val voice=remember{VoiceSession(ctx)}
    val playback=remember{VoicePlayback(ctx)}
    LaunchedEffect(recording){
        if(recording){
            peaks=emptyList()
            while(isActive){
                delay(125)
                voice.peak()?.let{peaks=(peaks+it).takeLast(480)}
            }
        }
    }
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
        if(!safeNow||posting||pair.peer(me)==null)return
        posting=true
        val m=LocalMessage(generation=pair.generation,senderUid=me,kind=kind,text=if(kind==MessageKind.VOICE)voiceCaption(peaks,draft?.durationMs?:0)else body,mime=draft?.mime,
            filename=draft?.filename,bytes=draft?.bytes,lat=lat,lon=lon,durationMs=draft?.durationMs)
        scope.launch{
            val ok=runCatching{withContext(Dispatchers.IO){store.enqueue(m)}}.getOrDefault(false)
            posting=false
            if(ok){if(kind==MessageKind.TEXT){text="";reply=null};if(draft!=null)media=null;error=null;ChatRuntime.bump();ChatRuntime.schedule(ctx)}
            else notifyError("Habar saklanmady: çäk ýa-da ygtyýar.")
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
    LaunchedEffect(resumed,rev,network.revision){
        if(!resumed)return@LaunchedEffect
        uid=cloud.currentUid
        val cached=withContext(Dispatchers.IO){ChatRuntime.cachedLink(ctx)}
        if(link==null||cached?.generation!=link?.generation)link=cached
        if(cached==null&&uid!=null&&cloud.configured){
            try{link=ChatRuntime.verify(ctx);withContext(Dispatchers.IO){ChatRuntime.startPeriodicIfPaired(ctx)};if(link!=null)ChatRuntime.schedule(ctx)}
            catch(_:Exception){error="Baglanyşyk ýok, soň gaýtadan synanyşyň."}
        }
    }
    LaunchedEffect(link,resumed,network.revision){
        feedOnline=false;presence=null
        val pair=link?:return@LaunchedEffect
        if(!resumed)return@LaunchedEffect
        withContext(Dispatchers.IO){ChatRuntime.startPeriodicIfPaired(ctx)}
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
            showAttach=false;showLocation=false;selected=null;video=null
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
        if(!granted)notifyError("Bildiriş rugsady berilmedi.")
    }
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){granted->
        if(granted[Manifest.permission.ACCESS_FINE_LOCATION]==true)
            notifyError("GPS rugsady berildi. Ýerleşişi gaýtadan saýlaň.")
        else notifyError("Takyk GPS rugsady ýok. Koordinaty el bilen giriziň.")
    }
    val mic=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(!granted)notifyError("Mikrofona rugsat gerek.")
        else notifyError("Rugsat berildi. Ýazgyny başlaň.")
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val generation=link?.generation
        if(uri!=null&&generation!=null)scope.launch{
            try{val picked=withContext(Dispatchers.IO){ChatMedia.pick(ctx,uri)}
                if(link?.generation==generation && withContext(Dispatchers.IO){!store.isRevoked(generation)})media=picked}
            catch(_:Exception){notifyError("Faýl görnüşi ýa-da ölçegi gabat gelenok (256 KB).")}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        val file=chosenFile;chosenFile=null
        if(uri!=null&&file!=null)scope.launch{
            try{withContext(Dispatchers.IO){ctx.contentResolver.openOutputStream(uri)?.use{it.write(file.bytes?:error("Missing file"))}?:error("No file")}}
            catch(_:Exception){notifyError("Faýl saklanmady.")}
        }
    }
    fun open(m:LocalMessage){
        val pair=link?:return
        if(!safeNow)return
        scope.launch{
            val full=withContext(Dispatchers.IO){store.attachment(pair.generation,m.id)}?:return@launch
            val bytes=full.bytes?:return@launch
            if(!safeNow||link!=pair||!ChatLimits.validMedia(full.mime,bytes)){notifyError("Faýl açylmady.");return@launch}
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
                MessageKind.VOICE->{runCatching{playback.play(bytes){playing=false};playing=true}.onFailure{notifyError("Ses açylmady.")}}
                MessageKind.FILE->if(full.mime=="video/mp4"){
                    runCatching{
                        val f=withContext(Dispatchers.IO){ChatMedia.tempFile(ctx,".mp4").apply{writeBytes(bytes)}}
                        if(safeNow&&link==pair)video=f else f.delete()
                    }.onFailure{notifyError("Wideo açylmady")}
                }else{chosenFile=full;save.launch(full.filename?:"resminama")}
                else->Unit
            }
        }
    }
    Column(modifier.fillMaxSize().imePadding().background(Brush.verticalGradient(listOf(Color(0xFF142632),Color(0xFF12242F)))),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth().background(Color(0xFF223640)).padding(horizontal=6.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Karta dolan")}
            val peer=if(driverMode)Person.OWNER else Person.DRIVER
            if(link!=null)Avatar(peer)
            Column(Modifier.weight(1f).padding(start=9.dp)){
                Text(if(link==null)"Çat" else peer.label(ctx),maxLines=1,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                val seen=presence?.takeIf{!it.fromCache&&it.error==null}?.lastSeenAtMillis
                val online=network.reading.validated&&feedOnline&&seen!=null&&maxOf(now,System.currentTimeMillis())-seen in 0..180_000
                if(link!=null)Text(if(online)"Ulgamda"else if(seen!=null)"Soňky işjeňlik: "+stamp(seen)else "Ýagdaý tassyklanmady",color=if(online)mint else muted,style=MaterialTheme.typography.labelSmall)
            }
            if(link==null)IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Default.Settings,"Sazlamalar")}
            if(link!=null)IconButton(onClick={search=!search;if(search)limit=ChatLimits.MAX_HISTORY else query=""},enabled=safe){Icon(Icons.Filled.Search,"Habar gözlegi")}
            if(cloud.configured)Box{
                IconButton(onClick={menu=true}){Icon(Icons.Filled.MoreVert,"Çat menýusy")}
                DropdownMenu(menu,{menu=false}){
                    DropdownMenuItem(text={Text("Sazlamalar")},onClick={menu=false;onSettings()})
                    DropdownMenuItem(text={Text("Täzele")},onClick={menu=false;scope.launch{
                        try{link=ChatRuntime.verify(ctx);ChatRuntime.schedule(ctx);error=null}catch(_:Exception){notifyError("Internet ýok.")}
                    }})
                    DropdownMenuItem(text={Text("Öňki habarlar")},enabled=safe,onClick={menu=false;limit=(limit+80).coerceAtMost(ChatLimits.MAX_HISTORY)})
                    DropdownMenuItem(text={Text("Ýerli taryhy arassala")},enabled=safe,onClick={menu=false;showClear=true})
                    if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                        DropdownMenuItem(text={Text("Bildiriş rugsady")},onClick={menu=false;notifications.launch(Manifest.permission.POST_NOTIFICATIONS)})
                }
            }
        }
        if(!cloud.configured||uid==null||link==null){
            Column(Modifier.weight(1f).fillMaxWidth().padding(26.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Box(Modifier.size(86.dp).background(Color(0xFF1A3938),CircleShape),contentAlignment=Alignment.Center){
                    Icon(ImageVector.vectorResource(R.drawable.ic_chat),null,Modifier.size(40.dp),tint=mint)
                }
                Spacer(Modifier.height(20.dp))
                Text("Şahsy söhbet",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(if(!cloud.configured)"Bu wersiýada Firebase sazlanmady." else "Eýe bilen sürüjiniň enjamlaryny birikdiriň. Çat üçin GPS gerek däl.",
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=muted)
                Spacer(Modifier.height(18.dp))
                FilledTonalButton(onClick=onSettings){Text("Enjam sazlamalary")}
                error?.let{Text(it,color=gold)}
            }
            return@Column
        }
        if(driverMode)Text("Ulag sürýän wagty telefony ulanmaň.",color=gold,modifier=Modifier.padding(horizontal=14.dp),style=MaterialTheme.typography.labelSmall)
        if(!safe) return@Column
        Text("Diňe birleşdirilen eýe we sürüji",color=muted,style=MaterialTheme.typography.labelSmall,modifier=Modifier.align(Alignment.CenterHorizontally))
        if(search)OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth().padding(horizontal=10.dp),singleLine=true,
            placeholder={Text("Habarlarda gözle…")})
        val visible=remember(messages,query){if(query.isBlank())messages else messages.filter{it.content().contains(query,true)||it.filename?.contains(query,true)==true}}
        LazyMessageList(visible,uid,listState,Modifier.weight(1f),::open){selected=it}
        if(recording) {
            val bars=remember(peaks){readVoiceCaption(voiceCaption(peaks.takeLast(32),1))?.second}
            if(bars!=null)Wave(bars)
        }
        if(playing)OutlinedButton(onClick={playback.stop();playing=false}){Text("Sesi duruz")}
        media?.let{draft->
            Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(12.dp)).padding(8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text(draft.filename+" · "+draft.bytes.size/1024+" KB",Modifier.weight(1f),color=mint)
                TextButton(onClick={media=null}){Text("Ýatyr")}
                Button(onClick={enqueue(draft.kind,draft=draft)}){Text("Ugrat")}
            }
        }
        error?.let{Text(it,color=gold,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=10.dp))}
        reply?.let{quoted->Row(Modifier.fillMaxWidth().background(Color(0xFF254F42)).padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Jogap: "+quoted,Modifier.weight(1f),maxLines=2,style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={reply=null}){Text("×")}
        }}
        val body=if(reply==null)text.trim() else "↪ "+reply+"\n"+text.trim()
        Row(Modifier.fillMaxWidth().background(Color(0xFF223640)).padding(horizontal=6.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
            if(!recording&&media==null)IconButton(onClick={showAttach=true},modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_attach),"Paýlaş")
            }
            BasicTextField(text,{text=it.take(ChatLimits.MAX_TEXT)},enabled=!posting&&!recording,
                modifier=Modifier.weight(1f).heightIn(min=48.dp).background(Color(0xFF304650),RoundedCornerShape(25.dp)),
                textStyle=MaterialTheme.typography.bodyMedium.copy(color=Color.White),cursorBrush=SolidColor(mint),maxLines=3,
                decorationBox={inner->Box(Modifier.padding(horizontal=14.dp,vertical=12.dp),contentAlignment=Alignment.CenterStart){
                    if(text.isEmpty())Text("Habar ýaz…",color=muted,style=MaterialTheme.typography.bodyMedium)
                    inner()
                }})
            if(media==null&&(recording||text.isBlank()))FilledTonalIconButton(onClick={
                if(recording){media=voice.finish();recording=false}
                else if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)mic.launch(Manifest.permission.RECORD_AUDIO)
                else runCatching{voice.start{scope.launch{if(recording){media=voice.finish();recording=false}}};recording=true}
                    .onFailure{notifyError("Ses ýazylmady.")}
            },modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(if(recording)R.drawable.ic_stop_recording else R.drawable.ic_voice),if(recording)"Sesi duruz"else "Ses ýaz",tint=if(recording)gold else mint)
            }
            if(!recording&&media==null&&text.isNotBlank())FilledIconButton(onClick={if(text.isNotBlank()&&ChatLimits.validText(body))enqueue(MessageKind.TEXT,body)},
                enabled=text.isNotBlank()&&ChatLimits.validText(body),modifier=Modifier.size(48.dp)){
                Icon(ImageVector.vectorResource(R.drawable.ic_send),"Habar ugrat")
            }
        }
        if(!network.connected)Text("Tor ýok · habarlar nobatda saklanýar",Modifier.padding(horizontal=12.dp),style=MaterialTheme.typography.labelSmall,color=gold)
    }
    selected?.takeIf{safe}?.let{m->
        var deleting by remember(m.id){mutableStateOf(false)}
        AlertDialog(onDismissRequest={selected=null},title={Text(if(deleting)"Habary şu enjamdan pozmalymy?" else "Habar")},text={
            if(deleting)Text("Beýleki enjamdaky we serwerdäki nusga saklanar.")
            else Column{
                Text(m.content(),maxLines=3,color=muted)
                TextButton(onClick={reply=m.content().replace('\n',' ').take(180);selected=null}){Text("Jogap ber")}
                TextButton(onClick={
                    ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Habar",m.content()))
                    selected=null
                }){Text("Göçür")}
                if(m.receipt!=Receipt.QUEUED)TextButton(onClick={deleting=true}){Text("Şu enjamdan poz",color=MaterialTheme.colorScheme.error)}
            }
        },confirmButton={TextButton(onClick={selected=null}){Text("Ýap")}},
        dismissButton={if(deleting)TextButton(onClick={
            selected=null
            scope.launch{withContext(Dispatchers.IO){store.deleteLocal(m.generation,m.id)};ChatRuntime.bump()}
        }){Text("Poz",color=MaterialTheme.colorScheme.error)}})
    }
    video?.let{file->
        DisposableEffect(file){onDispose{file.delete()}}
        AlertDialog(onDismissRequest={video=null},text={
            AndroidView(factory={c->VideoView(c).apply{
                setMediaController(MediaController(c))
                setOnErrorListener{_,_,_->notifyError("Wideo açylmady");video=null;true}
                setVideoPath(file.path);start()
            }},modifier=Modifier.fillMaxWidth().heightIn(max=360.dp))
        },confirmButton={TextButton(onClick={video=null}){Text("Ýap")}})
    }
    if(showAttach&&safe)AlertDialog(onDismissRequest={showAttach=false},title={Text("Paýlaş")},
        text={Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
            OutlinedButton(onClick={showAttach=false;picker.launch(arrayOf("image/jpeg","image/png","video/mp4","application/pdf","text/plain"))},modifier=Modifier.fillMaxWidth()){Text("Surat · MP4 · PDF · TXT")}
            OutlinedButton(onClick={showAttach=false;showLocation=true},modifier=Modifier.fillMaxWidth()){Text("Ýerleşýän ýer")}
            Text("Goşundy 256 KiB-den uly bolmaly däl.",color=muted,style=MaterialTheme.typography.bodySmall)
        }},confirmButton={TextButton(onClick={showAttach=false}){Text("Ýap")}})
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
        AlertDialog(onDismissRequest={showLocation=false},title={Text("Ýeri el bilen paýlaş")},
            text={Column{
                OutlinedButton(onClick={
                    if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED){
                        fixError=false;requesting=true
                    }else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                },enabled=!requesting,modifier=Modifier.fillMaxWidth()){
                    Text(if(requesting)"GPS garaşylýar…"else "Häzirki ýerimi al")
                }
                if(fixError)Text("GPS nokady alynmady. El bilen girizip bilersiňiz.",color=gold)
                OutlinedTextField(lat,{lat=it.take(24)},label={Text("Giňlik")})
                OutlinedTextField(lon,{lon=it.take(24)},label={Text("Uzynlyk")})
                Text("Diňe saýlan nokadyňyz iberiler.",color=muted)
            }},confirmButton={Button(onClick={enqueue(MessageKind.LOCATION,lat=lat.toDoubleOrNull(),lon=lon.toDoubleOrNull());showLocation=false},
                enabled=ChatLimits.validCoordinate(lat.toDoubleOrNull(),lon.toDoubleOrNull())){Text("Ugrat")}},
            dismissButton={TextButton(onClick={showLocation=false}){Text("Ýatyr")}})
    }
    image?.takeIf{safe}?.let{pic->
        AlertDialog(onDismissRequest={image=null},text={Image(pic,"Surat",Modifier.fillMaxWidth())},
            confirmButton={TextButton(onClick={image=null}){Text("Ýap")}})
    }
    if(showClear&&safe)AlertDialog(onDismissRequest={showClear=false},title={Text("Ýerli okalan taryhy aýyrmalymy?")},
        text={Text("Nobatdaky habarlar saklanar. Serwerdäki nusgalar pozulmaz.")},
        confirmButton={Button(onClick={showClear=false;val pair=link;val me=uid;if(pair!=null&&me!=null)scope.launch{
            withContext(Dispatchers.IO){store.clearHistory(pair.generation,me)};ChatRuntime.bump()
        }}){Text("Aýyr")}},dismissButton={TextButton(onClick={showClear=false}){Text("Ýatyr")}})
}

private fun Modifier.navigatorPattern()=drawWithCache {
    val step=54.dp.toPx()
    val r=9.dp.toPx()
    val path=Path()
    var row=0
    var y=step/2
    while(y<size.height+step){
        var x=step/2+(row%2)*step/2
        while(x<size.width+step){
            path.moveTo(x,y-r);path.lineTo(x+r,y);path.lineTo(x,y+r);path.lineTo(x-r,y);path.close()
            x+=step
        }
        y+=step;row++
    }
    onDrawBehind{drawPath(path,Color(0x143F7180),style=Stroke(1.dp.toPx()))}
}

@Composable private fun LazyMessageList(messages:List<LocalMessage>,uid:String?,state:androidx.compose.foundation.lazy.LazyListState,modifier:Modifier,open:(LocalMessage)->Unit,actions:(LocalMessage)->Unit){
    LazyColumn(modifier.fillMaxWidth().navigatorPattern(),
        state=state,verticalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=12.dp)){
        if(messages.isEmpty())item{Text("Habar ýok",color=muted,modifier=Modifier.padding(12.dp))}
        itemsIndexed(messages,key={_,m->m.id}){index,m->
            val own=m.senderUid==uid
            val date=dayStamp(m.serverAt?:m.createdAt)
            if(index==0||dayStamp(messages[index-1].serverAt?:messages[index-1].createdAt)!=date){
                Box(Modifier.fillMaxWidth().padding(vertical=4.dp),contentAlignment=Alignment.Center){
                    Text(date,Modifier.background(Color(0xFF29404C),CircleShape).padding(horizontal=12.dp,vertical=5.dp),color=muted,style=MaterialTheme.typography.labelSmall)
                }
            }
            Box(Modifier.fillMaxWidth(),contentAlignment=if(own)Alignment.CenterEnd else Alignment.CenterStart){
                Column(Modifier.widthIn(min=90.dp,max=305.dp).clickable{actions(m)}.background(if(own)Color(0xFF285F50) else Color(0xFF293F4C),
                    RoundedCornerShape(topStart=15.dp,topEnd=15.dp,bottomStart=if(own)15.dp else 3.dp,bottomEnd=if(own)3.dp else 15.dp)).padding(10.dp)){
                    when(m.kind){
                        MessageKind.TEXT,MessageKind.FREIGHT->{
                            if(m.kind==MessageKind.TEXT&&m.text.startsWith("↪ ")&&m.text.contains('\n')){
                                Text(m.text.substringBefore('\n'),modifier=Modifier.fillMaxWidth().background(Color(0x22000000),RoundedCornerShape(6.dp)).padding(6.dp),style=MaterialTheme.typography.bodySmall,color=Color(0xFFC2E0D5))
                                Spacer(Modifier.height(4.dp));Text(m.text.substringAfter('\n'),modifier=Modifier.clickable{actions(m)},style=MaterialTheme.typography.bodyLarge)
                            }else Text(m.text,modifier=Modifier.clickable{actions(m)},style=MaterialTheme.typography.bodyLarge)
                        }
                        MessageKind.LOCATION->Text("Ýerleşýän ýer: "+m.lat+", "+m.lon,modifier=Modifier.clickable{actions(m)})
                        MessageKind.PHOTO,MessageKind.FILE,MessageKind.VOICE->Row(Modifier.clickable{open(m)}.padding(3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                            Box(Modifier.size(42.dp).background(Color(0xFF3D7665),RoundedCornerShape(50)),contentAlignment=Alignment.Center){
                                if(m.kind==MessageKind.VOICE)Text("▶",color=Color.White)else Icon(ImageVector.vectorResource(R.drawable.ic_file_open),null,tint=Color.White)
                            }
                            Column{
                                if(m.kind==MessageKind.VOICE)readVoiceCaption(m.text)?.let{Wave(it.second)}
                                Text(when(m.kind){MessageKind.PHOTO->"Suraty gör";MessageKind.VOICE->"Sesli habar";else->if(m.mime=="video/mp4")"Wideo · MP4" else m.filename?:"Faýl"},fontWeight=FontWeight.SemiBold)
                                Text(if(m.kind==MessageKind.VOICE)(m.durationMs?:readVoiceCaption(m.text)?.first)?.let{(it/1000).toString()+" sek"}?:"—" else "Açmak üçin bas",color=muted,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.End),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        Text("•••",modifier=Modifier.clickable{actions(m)}.padding(horizontal=8.dp,vertical=4.dp),color=muted,style=MaterialTheme.typography.labelMedium)
                        Text(stamp(m.serverAt?:m.createdAt).substringAfter(' '),color=muted,style=MaterialTheme.typography.labelSmall)
                        if(own)Text(when(m.receipt){Receipt.QUEUED->"◷";Receipt.SENT->"✓";Receipt.DELIVERED,Receipt.READ->"✓✓";Receipt.FAILED->"Iberilmedi"},modifier=Modifier.semantics{contentDescription=timeReceipt(m.receipt)},color=if(m.receipt==Receipt.READ)mint else muted,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private fun LocalMessage.content()=when(kind){
    MessageKind.LOCATION->"$lat, $lon"
    MessageKind.VOICE->"Sesli habar"
    else->text.ifBlank{filename?:"Goşundy"}
}

@Composable private fun Wave(bars:List<Int>){
    Canvas(Modifier.width(148.dp).height(28.dp).semantics{contentDescription="Ses tolkuny"}){
        val step=size.width/bars.size.coerceAtLeast(1)
        bars.forEachIndexed{i,value->
            val x=step*(i+0.5f)
            val h=size.height*(value+1)/38f
            drawLine(mint,Offset(x,center.y-h),Offset(x,center.y+h),2.5.dp.toPx(),StrokeCap.Round)
        }
    }
}
