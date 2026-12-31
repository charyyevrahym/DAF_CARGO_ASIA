package tm.dafcargo.asia

import androidx.core.content.edit
import android.content.Context
import android.graphics.BitmapFactory
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import tm.dafcargo.asia.chat.*
import tm.dafcargo.asia.cost.*
import tm.dafcargo.asia.gps.ui.CargoApplication

internal enum class Person(val title:String) { OWNER("Eýe"), DRIVER("Sürüji") }
private fun Context.profiles() = getSharedPreferences("local_profiles", Context.MODE_PRIVATE)
internal fun Person.label(ctx:Context) = ctx.profiles().getString(name,null).orEmpty().ifBlank { title }
private fun Person.photo(ctx:Context) = ctx.filesDir.resolve("avatar-$name.jpg")

@Composable internal fun Avatar(person:Person, revision:Int = 0) {
    val ctx=LocalContext.current
    val image by produceState<ImageBitmap?>(null,person,revision) {
        value=withContext(Dispatchers.IO) {
            val file=person.photo(ctx)
            if(file.exists()) BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=2})?.asImageBitmap() else null
        }
    }
    Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center) {
        image?.let { Image(it,person.title,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) }
            ?: Text(person.label(ctx).take(1).uppercase(),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleLarge)
    }
}

@Composable internal fun ProfileSettings() {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var edit by rememberSaveable { mutableStateOf<Person?>(null) }
    var failure by remember { mutableStateOf(false) }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri ->
        val person=edit
        if(uri!=null && person!=null) scope.launch {
            failure=runCatching { withContext(Dispatchers.IO) {
                val draft=ChatMedia.pick(ctx,uri)
                require(draft.kind==MessageKind.PHOTO)
                val tmp=java.io.File.createTempFile("avatar",".tmp",ctx.filesDir)
                try { tmp.writeBytes(draft.bytes);check(tmp.renameTo(person.photo(ctx))) } finally { tmp.delete() }
            }}.isFailure
            revision++
        }
    }
    Person.entries.forEach { person ->
        Row(Modifier.fillMaxWidth().clickable { edit=person;failure=false }.padding(vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Avatar(person,revision)
            Column(Modifier.weight(1f)){
                Text(person.title,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ctx.profiles().getString(person.name,null).orEmpty().ifBlank { "Adyny giriziň" })
            }
            Icon(Icons.Default.Edit,"Profili üýtget",tint=MaterialTheme.colorScheme.primary)
        }
    }
    edit?.let { person ->
        var name by rememberSaveable(person){mutableStateOf(ctx.profiles().getString(person.name,null).orEmpty())}
        AlertDialog(onDismissRequest={edit=null},title={Text(person.title)},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Avatar(person,revision)
                    TextButton(onClick={pick.launch(arrayOf("image/jpeg","image/png"))}){Text("Suraty çalyş")}
                    if(person.photo(ctx).exists()) TextButton(onClick={failure=!person.photo(ctx).delete();revision++}){Text("Aýyr")}
                }
                OutlinedTextField(name,{name=it.take(56)},singleLine=true,label={Text("Ady")})
                Text("Profil diňe şu enjamda görünýär. Surat derrew üýtgeýär.",style=MaterialTheme.typography.bodySmall)
                if(failure) Text("Surat üýtgedilmedi",color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={TextButton(onClick={ctx.profiles().edit { putString(person.name,name.trim()) };revision++;edit=null}){Text("Sakla")}})
    }
}

@Composable internal fun DeviceStatus(){
    val ctx=LocalContext.current
    val app=ctx.applicationContext as CargoApplication
    var gps by remember { mutableStateOf(false) }
    var peer by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    LifecycleResumeEffect(ctx) {
        gps=runCatching{ctx.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)}.getOrDefault(false)
        val job=scope.launch {peer=withContext(Dispatchers.IO){ ChatRuntime.cachedLink(ctx)?.peer(app.gpsCloud.currentUid.orEmpty()) }}
        onPauseOrDispose{job.cancel()}
    }
    Text(if(gps)"Enjamyň GPS-i açyk" else "Enjamyň GPS-i öçük",style=MaterialTheme.typography.bodyMedium)
    Text(peer?.let{"Soňky tassyklanan enjam · …"+it.takeLast(6)}?:"Birikdirilen enjam tassyklanmady",style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun BackupLink(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var info by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<android.net.Uri?>(null) }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){pending=it}
    TextButton(onClick={pick.launch(arrayOf("application/json","text/plain"))}){Text("Hasaby nusgadan dikelt")}
    if(info.isNotEmpty()) Text(info)
    pending?.let { uri ->
        AlertDialog(onDismissRequest={pending=null},title={Text("Hasaby dikeltmelimi?")},
            text={Text("Diňe ýetmeýän ýazgylar goşular. Bar bolan ýazgylar üýtgemez.")},
            confirmButton={TextButton(onClick={
                pending=null
                scope.launch {
                    info=runCatching{withContext(Dispatchers.IO){
                        val data=ctx.contentResolver.openInputStream(uri)!!.use{ChatMedia.bounded(it,16*1024*1024)}
                        "Goşulan ýazgylar · "+LedgerStore.get(ctx).restore(data.decodeToString())
                    }}.getOrDefault("Nusga okalmady ýa-da nädogry")
                }
            }){Text("Dikelt")}},dismissButton={TextButton(onClick={pending=null}){Text("Ýatyr")}})
    }
}
