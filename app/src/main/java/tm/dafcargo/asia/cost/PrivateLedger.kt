package tm.dafcargo.asia.cost

import androidx.core.database.sqlite.transaction
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

internal enum class LedgerCategory(val income:Boolean,val tk:String){
    TRIP_INCOME(true,"Sapar girdejisi"),
    OTHER_INCOME(true,"Beýleki girdeji"),
    FUEL(false,"Ýangyç"),ROAD(false,"Ýol çykdajysy"),
    MAINTENANCE(false,"Tehniki hyzmat"),TRIP(false,"Sapar çykdajysy"),
    DRIVER(false,"Sürüjä berlen pul"),
    OTHER(false,"Beýleki çykdajy")
}
internal val ledgerCurrencies=tm.dafcargo.asia.currencies
internal data class LedgerEntry(val id:String,val category:LedgerCategory,val amount:BigDecimal,val currency:String,val date:LocalDate,val note:String,val trip:String="",val litres:BigDecimal?=null)
internal data class LedgerTotals(val income:BigDecimal,val expense:BigDecimal){
    val net:BigDecimal get()=income-expense
    val margin:BigDecimal? get()=if(income.signum()>0)net.multiply(BigDecimal(100)).divide(income,1,RoundingMode.HALF_UP)else null
}
internal fun ledgerAmount(s:String):BigDecimal?=s.trim().replace(',','.').takeIf{it.matches(Regex("[0-9]{1,12}(\\.[0-9]{1,2})?"))}
    ?.toBigDecimalOrNull()?.takeIf{it.signum()>0}
internal fun ledgerPeriod(rows:List<LedgerEntry>,currency:String,date:LocalDate,year:Boolean)=rows.filter{
    it.currency==currency&&it.date.year==date.year&&(year||it.date.month==date.month)
}
internal fun tripReport(rows:List<LedgerEntry>,currency:String,trip:String)=rows.filter{
    trip.isNotBlank() && it.currency==currency && it.trip==trip
}
internal fun ledgerTotals(rows:List<LedgerEntry>)=LedgerTotals(
    rows.filter{it.category.income}.fold(BigDecimal.ZERO){a,v->a+v.amount},
    rows.filter{!it.category.income}.fold(BigDecimal.ZERO){a,v->a+v.amount})
/** Separate, additive device-local ledger. Old cost draft, shares, GPS and freight DBs remain untouched. */
internal class LedgerStore(context:Context, name:String="cargo-ledger.db"):SQLiteOpenHelper(context.applicationContext,name,null,2){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE ledger(id TEXT PRIMARY KEY,category TEXT NOT NULL,amount TEXT NOT NULL,currency TEXT NOT NULL,day TEXT NOT NULL,note TEXT NOT NULL,trip TEXT NOT NULL DEFAULT '',litres TEXT)")
        db.execSQL("CREATE INDEX ledger_period ON ledger(currency,day)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){
        if(oldVersion<2){
            db.execSQL("ALTER TABLE ledger ADD COLUMN trip TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ledger ADD COLUMN litres TEXT")
        }
    }
    private fun values(e:LedgerEntry):ContentValues {
        require(e.currency in ledgerCurrencies && ledgerAmount(e.amount.toPlainString())!=null && e.note.length<=300)
        require(e.id.length in 1..100 && e.trip.length<=80 && e.date.year in 1..9999)
        require(e.litres==null || (e.category==LedgerCategory.FUEL && ledgerAmount(e.litres.toPlainString())!=null))
        return ContentValues().apply{
            put("id",e.id);put("category",e.category.name);put("amount",e.amount.toPlainString())
            put("currency",e.currency);put("day",e.date.toString());put("note",e.note)
            put("trip",e.trip);put("litres",e.litres?.toPlainString())
        }
    }
    @Synchronized fun insert(e:LedgerEntry) { writableDatabase.insertOrThrow("ledger",null,values(e)) }
    @Synchronized fun update(e:LedgerEntry) {
        check(writableDatabase.update("ledger",values(e),"id=?",arrayOf(e.id))==1)
    }
    @Synchronized fun restore(json:String):Int{
        val root=JSONObject(json)
        require(root.getInt("schema") in 1..2)
        val rows=root.getJSONArray("ledger")
        val db=writableDatabase
        return db.transaction {
            var added=0
            for(i in 0 until rows.length()){
                val o=rows.getJSONObject(i)
                val e=LedgerEntry(o.getString("id"),LedgerCategory.valueOf(o.getString("category")),
                    requireNotNull(ledgerAmount(o.getString("amount"))),o.getString("currency"),
                    LocalDate.parse(o.getString("date")),o.getString("note"),o.optString("trip"),
                    if(o.isNull("litres"))null else requireNotNull(ledgerAmount(o.getString("litres"))))
                val record=values(e)
                if(db.insertWithOnConflict("ledger",null,record,SQLiteDatabase.CONFLICT_IGNORE)!=-1L) added++
            }
            added
        }
    }
    @Synchronized fun all():List<LedgerEntry> = readableDatabase.query("ledger",null,null,null,null,null,"day DESC,id DESC").use{c->
        buildList{while(c.moveToNext()){
            val e=runCatching{LedgerEntry(c.getString(0),LedgerCategory.valueOf(c.getString(1)),c.getString(2).toBigDecimal(),c.getString(3),LocalDate.parse(c.getString(4)),c.getString(5),c.getString(6),if(c.isNull(7))null else c.getString(7).toBigDecimal())}.getOrNull()
            if(e!=null)add(e)
        }}
    }
    companion object{
        @Volatile private var instance:LedgerStore?=null
        fun get(context:Context)=instance?:synchronized(this){instance?:LedgerStore(context).also{it.setWriteAheadLoggingEnabled(true);instance=it}}
    }
}
private val ledgerMint=Color(0xFF65DFB5)
private val ledgerMuted=Color(0xFFA9BCB5)
private val ledgerPanel=Color(0xFF1E2D32)
private fun fmt(v:BigDecimal)=v.setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateLedgerPanel(modifier:Modifier=Modifier,defaultCurrency:String="USD",onSettings:()->Unit,onCalculator:()->Unit){
    val ctx=LocalContext.current;val store=remember{LedgerStore.get(ctx)};val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf<List<LedgerEntry>>(emptyList())}
    var ready by remember{mutableStateOf(false)};var err by remember{mutableStateOf<String?>(null)}
    var currency by rememberSaveable{mutableStateOf(defaultCurrency.takeIf{it in ledgerCurrencies}?:"USD")}
    var year by rememberSaveable{mutableStateOf(false)};var date by rememberSaveable{mutableStateOf(LocalDate.now())}
    var add by remember{mutableStateOf<Boolean?>(null)};var chooseCurrency by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf<LedgerEntry?>(null)}
    var trip by rememberSaveable{mutableStateOf("")}
    var tripMenu by remember{mutableStateOf(false)}
    val trips=remember(rows,currency){rows.filter{it.currency==currency}.map{it.trip}.filter{it.isNotEmpty()}.distinct()}
    var loading by remember{mutableStateOf(false)}
    fun reload(){scope.launch{try{rows=withContext(Dispatchers.IO){store.all()};ready=true;err=null}catch(_:Exception){err="Hasap açylmady"}}}
    LaunchedEffect(Unit){reload()}
    val filtered=remember(rows,currency,date,year,trip){if(trip.isNotEmpty())tripReport(rows,currency,trip) else ledgerPeriod(rows,currency,date,year)}
    val totals=remember(filtered){ledgerTotals(filtered)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch{
            val result=runCatching{withContext(Dispatchers.IO){
                val a=JSONArray(); store.all().forEach{e->a.put(JSONObject().put("id",e.id).put("category",e.category.name).put("amount",e.amount.toPlainString()).put("currency",e.currency).put("date",e.date.toString()).put("note",e.note).put("trip",e.trip).put("litres",e.litres?.toPlainString()))}
                val data=JSONObject().put("schema",2).put("ledger",a).toString().toByteArray()
                require(data.size<=16*1024*1024)
                ctx.contentResolver.openOutputStream(uri)?.use{it.write(data)}?:error("Export failed")
            }}
            err=if(result.isSuccess)"Nusga saklandy" else "Eksport başartmady"
        }
    }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("Hasap",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text("Ulagyň maliýe hasabaty",color=ledgerMuted,style=MaterialTheme.typography.labelSmall)
                }
                Box{OutlinedButton(onClick={chooseCurrency=true},contentPadding=PaddingValues(horizontal=10.dp)){Text(currency+" ▾")}
                    DropdownMenu(chooseCurrency,{chooseCurrency=false}){ledgerCurrencies.forEach{c->DropdownMenuItem(text={Text(c)},onClick={trip="";currency=c;chooseCurrency=false})}}}
                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Filled.Settings,"Sazlamalar")}
            }
        }
        if(trips.isNotEmpty())item{Box{
            FilledTonalButton(onClick={tripMenu=true}){Text(if(trip.isEmpty())"Ähli saparlar ▾" else "Sapar · $trip ▾")}
            DropdownMenu(tripMenu,{tripMenu=false}){
                (listOf("")+trips).forEach{v->DropdownMenuItem(text={Text(v.ifEmpty{"Ähli saparlar"})},onClick={trip=v;tripMenu=false})}
            }
        }}
        if(trip.isEmpty())item{SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
            SegmentedButton(selected=!year,onClick={year=false},shape=SegmentedButtonDefaults.itemShape(0,2)){Text("Aýlyk")}
            SegmentedButton(selected=year,onClick={year=true},shape=SegmentedButtonDefaults.itemShape(1,2)){Text("Ýyllyk")}
        }}
        if(trip.isEmpty())item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={date=if(year)date.minusYears(1)else date.minusMonths(1)}){Text("‹")}
            Text(if(year)date.year.toString() else date.toString().take(7),fontWeight=FontWeight.SemiBold)
            TextButton(onClick={date=if(year)date.plusYears(1)else date.plusMonths(1)}){Text("›")}
        }}
        item{Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF24493C),Color(0xFF234137),Color(0xFF20352F))),RoundedCornerShape(18.dp)).border(1.dp,Color(0xFF3F5E50),RoundedCornerShape(18.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text("Arassa peýda",color=ledgerMuted)
            Text(if(ready)fmt(totals.net)+" "+currency else "—",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold,color=if(totals.net.signum()<0)Color(0xFFFFBAA8)else Color(0xFFF4FFF7))
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Peýda paýy · "+(totals.margin?.let{fmt(it)+"%"}?:"—"),color=ledgerMuted,style=MaterialTheme.typography.bodySmall)
                totals.margin?.takeIf{ready&&it.signum()>=0}?.let{margin->
                    LinearProgressIndicator(progress={margin.toFloat().div(100).coerceIn(0f,1f)},modifier=Modifier.weight(1f).height(5.dp),color=ledgerMint)
                }
            }
            HorizontalDivider(color=Color(0xFF46665A))
            Row(Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){Text("Girdeji",color=ledgerMuted);Text(if(ready)fmt(totals.income)else "—",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)}
                Column(Modifier.weight(1f)){Text("Çykdajy",color=ledgerMuted);Text(if(ready)fmt(totals.expense)else "—",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,color=Color(0xFFF4C3AA))}
            }
        }}
        item{Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
            Button(onClick={add=true},enabled=ready,modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=RoundedCornerShape(12.dp)){Text("+ Girdeji goş")}
            FilledTonalButton(onClick={add=false},enabled=ready,modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=RoundedCornerShape(12.dp)){Text("− Çykdajy goş")}
        }}
        item{Column(Modifier.fillMaxWidth().background(ledgerPanel,RoundedCornerShape(20.dp)).padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Çykdajylar",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            val groups=remember(filtered){filtered.filter{!it.category.income}.groupBy{it.category}}
            val litres=groups[LedgerCategory.FUEL].orEmpty().mapNotNull{it.litres}
            if(litres.isNotEmpty())Text("Ýazylan ýangyç · "+fmt(litres.reduce(BigDecimal::add))+" l",color=ledgerMint)
            if(groups.isEmpty())Text("Ýazgy ýok",color=ledgerMuted)
            groups.forEach{(cat,items)->val sum=items.fold(BigDecimal.ZERO){a,e->a+e.amount}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(cat.tk,color=ledgerMuted);Text(fmt(sum))}
                LinearProgressIndicator(progress={if(totals.expense.signum()>0)sum.divide(totals.expense,4,RoundingMode.HALF_UP).toFloat().coerceIn(0f,1f)else 0f},modifier=Modifier.fillMaxWidth(),color=ledgerMint)
            }
        }}
        item{Text("Soňky ýazgylar",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
        if(filtered.isEmpty())item{Text("Bu döwürde ýazgy ýok",color=ledgerMuted)}
        items(filtered,key={it.id}){e->
            Row(Modifier.fillMaxWidth().background(ledgerPanel,RoundedCornerShape(14.dp)).clickable{editing=e;add=e.category.income}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.padding(end=10.dp).size(36.dp).background(Color(0xFF30483F),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center){
                    Text(if(e.category.income)"↗" else "↘",color=if(e.category.income)ledgerMint else Color(0xFFFFBBAB),fontWeight=FontWeight.Bold)
                }
                Column(Modifier.weight(1f)){Text(e.category.tk,fontWeight=FontWeight.SemiBold);Text(listOfNotNull(e.date.toString(),e.trip.ifBlank{null},e.litres?.let{fmt(it)+" l"},e.note.ifBlank{null}).joinToString(" · "),color=ledgerMuted,style=MaterialTheme.typography.bodySmall)}
                Text((if(e.category.income)"+ " else "− ")+fmt(e.amount),color=if(e.category.income)ledgerMint else Color(0xFFFFBBAB),fontWeight=FontWeight.Bold)
                Icon(Icons.Default.Edit,"Üýtget",Modifier.padding(start=10.dp).size(18.dp),tint=ledgerMuted)
            }
        }
        item{OutlinedButton(onClick=onCalculator,modifier=Modifier.fillMaxWidth()){Text("Sapar çykdajysyny hasapla / paýlaş")}}
        item{OutlinedButton(onClick={export.launch("daf-hasap.json")},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Hasap nusgasyny eksport et")}}
        item{Text("Walýutalar garyşdyrylmaýar. Täze ýazgylar diňe şu telefonda; sapar hasaby aýratyn paýlaşylýar.",color=ledgerMuted,style=MaterialTheme.typography.bodySmall);err?.let{Text(it,color=ledgerMuted)}}
    }
    add?.let{income->
        val original=editing
        var cat by remember{mutableStateOf(original?.category?:LedgerCategory.entries.first{it.income==income})}
        var amount by rememberSaveable{mutableStateOf(original?.amount?.toPlainString().orEmpty())}
        var day by rememberSaveable{mutableStateOf((original?.date?:LocalDate.now()).toString())}
        var note by rememberSaveable{mutableStateOf(original?.note.orEmpty())}
        var journey by rememberSaveable{mutableStateOf(original?.trip?:trip)}
        var litres by rememberSaveable{mutableStateOf(original?.litres?.toPlainString().orEmpty())}
        var failed by remember{mutableStateOf(false)}
        val parsed=ledgerAmount(amount)
        val parsedDate=remember(day){runCatching{LocalDate.parse(day)}.getOrNull()?.takeIf{it.year in 1..9999}}
        val fuel=if(cat==LedgerCategory.FUEL)ledgerAmount(litres) else null
        fun close(){add=null;editing=null}
        ModalBottomSheet(onDismissRequest={if(!loading)close()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(if(original!=null)"Ýazgyny üýtget" else if(income)"Girdeji goş" else "Çykdajy goş",style=MaterialTheme.typography.headlineSmall)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    LedgerCategory.entries.filter{it.income==income}.forEach{c->FilterChip(cat==c,{cat=c},{Text(c.tk)})}
                }
                val decimal=KeyboardOptions(keyboardType=KeyboardType.Decimal)
                OutlinedTextField(amount,{amount=it.take(16)},Modifier.fillMaxWidth(),label={Text("Möçber ($currency)")},singleLine=true,keyboardOptions=decimal,isError=amount.isNotBlank()&&parsed==null)
                if(cat==LedgerCategory.FUEL){
                    OutlinedTextField(litres,{litres=it.take(16)},Modifier.fillMaxWidth(),label={Text("Ýangyç (l)")},singleLine=true,keyboardOptions=decimal,isError=litres.isNotBlank()&&fuel==null)
                    if(fuel!=null&&parsed!=null)Text("1 l · "+fmt(parsed.divide(fuel,2,RoundingMode.HALF_UP))+" "+currency)
                }
                OutlinedTextField(journey,{journey=it.take(80)},Modifier.fillMaxWidth(),label={Text("Saparyň ady ýa-da belgisi")},singleLine=true)
                OutlinedTextField(day,{day=it.take(10)},Modifier.fillMaxWidth(),label={Text("Sene · ýyl-aý-gün")},singleLine=true,isError=parsedDate==null)
                OutlinedTextField(note,{note=it.take(300)},Modifier.fillMaxWidth(),label={Text("Bellik")},maxLines=2)
                if(failed)Text("Ýazgy saklanmady",color=MaterialTheme.colorScheme.error)
                Button(modifier=Modifier.fillMaxWidth(),enabled=parsed!=null&&parsedDate!=null&&!loading&&(cat!=LedgerCategory.FUEL||litres.isBlank()||fuel!=null),onClick={
                    val e=LedgerEntry(original?.id?:UUID.randomUUID().toString(),cat,parsed?:return@Button,currency,parsedDate?:return@Button,note,journey.trim(),fuel)
                    loading=true
                    scope.launch{try{
                        withContext(Dispatchers.IO){if(original==null)store.insert(e) else store.update(e)}
                        if(trip.isNotEmpty())trip=e.trip
                        date=e.date;close();reload()
                    }catch(_:Exception){failed=true}finally{loading=false}}
                }){Text("Sakla")}
            }
        }
    }
}
