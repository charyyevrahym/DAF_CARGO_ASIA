package tm.dafcargo.asia.cost

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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

internal enum class LedgerCategory(val income:Boolean,val tk:String,val ru:String){
    TRIP_INCOME(true,"Sapar girdejisi","Доход от рейса"),
    OTHER_INCOME(true,"Beýleki girdeji","Другой доход"),
    FUEL(false,"Ýangyç","Топливо"),ROAD(false,"Ýol çykdajysy","Дорожные расходы"),
    MAINTENANCE(false,"Tehniki hyzmat","Обслуживание"),TRIP(false,"Sapar çykdajysy","Расходы рейса"),
    OTHER(false,"Beýleki çykdajy","Другие расходы")
}
internal val ledgerCurrencies=listOf("USD","TMT","EUR","RUB","CNY","TRY","AZN","UZS","TJS","KGS","IRR")
internal data class LedgerEntry(val id:String,val category:LedgerCategory,val amount:BigDecimal,val currency:String,val date:LocalDate,val note:String)
internal data class LedgerTotals(val income:BigDecimal,val expense:BigDecimal){
    val net:BigDecimal get()=income-expense
    val margin:BigDecimal? get()=if(income.signum()>0)net.multiply(BigDecimal(100)).divide(income,1,RoundingMode.HALF_UP)else null
}
internal fun ledgerAmount(s:String):BigDecimal?=s.trim().replace(',','.').takeIf{it.matches(Regex("[0-9]{1,12}(\\.[0-9]{1,2})?"))}
    ?.toBigDecimalOrNull()?.takeIf{it.signum()>0}
internal fun ledgerPeriod(rows:List<LedgerEntry>,currency:String,date:LocalDate,year:Boolean)=rows.filter{
    it.currency==currency&&it.date.year==date.year&&(year||it.date.month==date.month)
}
internal fun ledgerTotals(rows:List<LedgerEntry>)=LedgerTotals(
    rows.filter{it.category.income}.fold(BigDecimal.ZERO){a,v->a+v.amount},
    rows.filter{!it.category.income}.fold(BigDecimal.ZERO){a,v->a+v.amount})
/** Separate, additive device-local ledger. Old cost draft, shares, GPS and freight DBs remain untouched. */
internal class LedgerStore(context:Context, name:String="cargo-ledger.db"):SQLiteOpenHelper(context.applicationContext,name,null,1){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE ledger(id TEXT PRIMARY KEY,category TEXT NOT NULL,amount TEXT NOT NULL,currency TEXT NOT NULL,day TEXT NOT NULL,note TEXT NOT NULL)")
        db.execSQL("CREATE INDEX ledger_period ON ledger(currency,day)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){error("Ledger migration required")}
    @Synchronized fun insert(e:LedgerEntry){
        require(e.currency in ledgerCurrencies&&ledgerAmount(e.amount.toPlainString())!=null&&e.note.length<=300)
        writableDatabase.insertOrThrow("ledger",null,ContentValues().apply{
            put("id",e.id);put("category",e.category.name);put("amount",e.amount.toPlainString());put("currency",e.currency);put("day",e.date.toString());put("note",e.note)
        })
    }
    @Synchronized fun all():List<LedgerEntry> = readableDatabase.query("ledger",null,null,null,null,null,"day DESC,id DESC").use{c->
        buildList{while(c.moveToNext()){
            val e=runCatching{LedgerEntry(c.getString(0),LedgerCategory.valueOf(c.getString(1)),c.getString(2).toBigDecimal(),c.getString(3),LocalDate.parse(c.getString(4)),c.getString(5))}.getOrNull()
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
private val ledgerPanel=Color(0xFF202D30)
private fun fmt(v:BigDecimal)=v.setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateLedgerPanel(ru:Boolean,modifier:Modifier=Modifier,defaultCurrency:String="USD",onSettings:()->Unit,onCalculator:()->Unit){
    fun tr(t:String,r:String)=if(ru)r else t
    val ctx=LocalContext.current;val store=remember{LedgerStore.get(ctx)};val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf<List<LedgerEntry>>(emptyList())}
    var ready by remember{mutableStateOf(false)};var err by remember{mutableStateOf<String?>(null)}
    var currency by remember{mutableStateOf(defaultCurrency.takeIf{it in ledgerCurrencies}?:"USD")}
    var year by remember{mutableStateOf(false)};var date by remember{mutableStateOf(LocalDate.now())}
    var add by remember{mutableStateOf<Boolean?>(null)};var chooseCurrency by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(false)}
    fun reload(){scope.launch{try{rows=withContext(Dispatchers.IO){store.all()};ready=true;err=null}catch(_:Exception){err=tr("Hasap açylmady","Не удалось открыть учёт")}}}
    LaunchedEffect(Unit){reload()}
    val filtered=remember(rows,currency,date,year){ledgerPeriod(rows,currency,date,year)}
    val totals=remember(filtered){ledgerTotals(filtered)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch{
            val result=runCatching{withContext(Dispatchers.IO){
                val a=JSONArray(); store.all().forEach{e->a.put(JSONObject().put("id",e.id).put("category",e.category.name).put("amount",e.amount.toPlainString()).put("currency",e.currency).put("date",e.date.toString()).put("note",e.note))}
                ctx.contentResolver.openOutputStream(uri)?.use{it.write(JSONObject().put("schema",1).put("ledger",a).toString(2).toByteArray())}?:error("Export failed")
            }}
            err=if(result.isSuccess)tr("Nusga saklandy","Копия сохранена") else tr("Eksport başartmady","Экспорт не выполнен")
        }
    }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(tr("Hasap","Финансы"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text(tr("Ulagyň ýerli maliýe hasabaty","Локальный учёт машины"),color=ledgerMuted,style=MaterialTheme.typography.bodySmall)
                }
                Box{OutlinedButton(onClick={chooseCurrency=true},contentPadding=PaddingValues(horizontal=10.dp)){Text(currency+" ▾")}
                    DropdownMenu(chooseCurrency,{chooseCurrency=false}){ledgerCurrencies.forEach{c->DropdownMenuItem(text={Text(c)},onClick={currency=c;chooseCurrency=false})}}}
                IconButton(onClick=onSettings,modifier=Modifier.testTag("private_settings")){Icon(Icons.Filled.Settings,tr("Sazlamalar","Настройки"))}
            }
        }
        item{SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
            SegmentedButton(selected=!year,onClick={year=false},shape=SegmentedButtonDefaults.itemShape(0,2)){Text(tr("Aýlyk","Месяц"))}
            SegmentedButton(selected=year,onClick={year=true},shape=SegmentedButtonDefaults.itemShape(1,2)){Text(tr("Ýyllyk","Год"))}
        }}
        item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={date=if(year)date.minusYears(1)else date.minusMonths(1)}){Text("‹")}
            Text(if(year)date.year.toString() else date.toString().take(7),fontWeight=FontWeight.SemiBold)
            TextButton(onClick={date=if(year)date.plusYears(1)else date.plusMonths(1)}){Text("›")}
        }}
        item{Column(Modifier.fillMaxWidth().background(Color(0xFF24473A),RoundedCornerShape(24.dp)).padding(18.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(tr("Arassa peýda","Чистая прибыль"),color=ledgerMuted)
            Text(if(ready)fmt(totals.net)+" "+currency else "—",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold,color=if(totals.net.signum()<0)Color(0xFFFFBAA8)else Color(0xFFF4FFF7))
            Text(tr("Peýda paýy","Маржа")+" · "+(totals.margin?.let{fmt(it)+"%"}?:"—"),color=ledgerMuted,style=MaterialTheme.typography.bodySmall)
            HorizontalDivider(color=Color(0xFF46665A))
            Row(Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){Text(tr("Girdeji","Доход"),color=ledgerMuted);Text(if(ready)fmt(totals.income)else "—",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)}
                Column(Modifier.weight(1f)){Text(tr("Çykdajy","Расход"),color=ledgerMuted);Text(if(ready)fmt(totals.expense)else "—",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,color=Color(0xFFF4C3AA))}
            }
        }}
        item{Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
            Button(onClick={add=true},enabled=ready,modifier=Modifier.weight(1f)){Text("+ "+tr("Girdeji","Доход"))}
            OutlinedButton(onClick={add=false},enabled=ready,modifier=Modifier.weight(1f)){Text("− "+tr("Çykdajy","Расход"))}
        }}
        item{Column(Modifier.fillMaxWidth().background(ledgerPanel,RoundedCornerShape(20.dp)).padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Çykdajylar","Расходы"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            val groups=filtered.filter{!it.category.income}.groupBy{it.category}
            if(groups.isEmpty())Text(tr("Ýazgy ýok","Нет записей"),color=ledgerMuted)
            groups.forEach{(cat,items)->val sum=items.fold(BigDecimal.ZERO){a,e->a+e.amount}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(if(ru)cat.ru else cat.tk,color=ledgerMuted);Text(fmt(sum))}
                LinearProgressIndicator(progress={if(totals.expense.signum()>0)sum.divide(totals.expense,4,RoundingMode.HALF_UP).toFloat().coerceIn(0f,1f)else 0f},modifier=Modifier.fillMaxWidth(),color=ledgerMint)
            }
        }}
        item{Text(tr("Ýazgylar","Операции"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
        if(filtered.isEmpty())item{Text(tr("Bu döwürde ýazgy ýok","Нет операций за период"),color=ledgerMuted)}
        items(filtered,key={it.id}){e->
            Row(Modifier.fillMaxWidth().background(ledgerPanel,RoundedCornerShape(14.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text(if(ru)e.category.ru else e.category.tk,fontWeight=FontWeight.SemiBold);Text(e.date.toString()+if(e.note.isBlank())"" else " · "+e.note,color=ledgerMuted,style=MaterialTheme.typography.bodySmall)}
                Text((if(e.category.income)"+ " else "− ")+fmt(e.amount),color=if(e.category.income)ledgerMint else Color(0xFFFFBBAB),fontWeight=FontWeight.Bold)
            }
        }
        item{OutlinedButton(onClick=onCalculator,modifier=Modifier.fillMaxWidth()){Text(tr("Sapar çykdajysyny hasapla / paýlaş","Расчёт рейса / передача"))}}
        item{OutlinedButton(onClick={export.launch("daf-hasap.json")},enabled=ready,modifier=Modifier.fillMaxWidth()){Text(tr("Hasap nusgasyny eksport et","Экспорт учёта"))}}
        item{Text(tr("Walýutalar garyşdyrylmaýar. Täze ýazgylar diňe şu telefonda; sapar hasaby aýratyn paýlaşylýar.","Валюты не смешиваются. Записи локальные; расчёт рейса передаётся отдельно."),color=ledgerMuted,style=MaterialTheme.typography.bodySmall);err?.let{Text(it,color=ledgerMuted)}}
    }
    add?.let{income->
        var cat by remember(income){mutableStateOf(LedgerCategory.entries.first{it.income==income})}
        var amount by remember{mutableStateOf("")};var day by remember{mutableStateOf(LocalDate.now().toString())};var note by remember{mutableStateOf("")}
        val parsed=ledgerAmount(amount);val parsedDate=remember(day){runCatching{LocalDate.parse(day)}.getOrNull()}
        AlertDialog(onDismissRequest={if(!loading)add=null},title={Text(if(income)tr("Girdeji goş","Добавить доход")else tr("Çykdajy goş","Добавить расход"))},text={
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                LedgerCategory.entries.filter{it.income==income}.forEach{c->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=cat==c,onClick={cat=c});Text(if(ru)c.ru else c.tk)}}
                OutlinedTextField(amount,{amount=it.take(16)},label={Text(tr("Möçber","Сумма")+" ($currency)")},singleLine=true)
                OutlinedTextField(day,{day=it.take(10)},label={Text(tr("Sene","Дата")+" YYYY-MM-DD")},singleLine=true)
                OutlinedTextField(note,{note=it.take(300)},label={Text(tr("Bellik","Заметка"))},maxLines=2)
            }
        },confirmButton={Button(enabled=parsed!=null&&parsedDate!=null&&!loading,onClick={
            val a=parsed?:return@Button;val d=parsedDate?:return@Button;val e=LedgerEntry(UUID.randomUUID().toString(),cat,a,currency,d,note)
            loading=true
            scope.launch{try{withContext(Dispatchers.IO){store.insert(e)};add=null;reload()}catch(_:Exception){err=tr("Ýazgy saklanmady","Запись не сохранена")}finally{loading=false}}
        }){Text(tr("Sakla","Сохранить"))}},dismissButton={TextButton(onClick={if(!loading)add=null}){Text(tr("Ýatyr","Отмена"))}})
    }
}
