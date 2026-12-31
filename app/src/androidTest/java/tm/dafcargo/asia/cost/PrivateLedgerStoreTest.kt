package tm.dafcargo.asia.cost
import tm.dafcargo.asia.withTestStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class PrivateLedgerStoreTest {
    @Test fun upgradeRestoreAndEdit(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="ledger-upgrade-test.db";ctx.deleteDatabase(name)
        ctx.openOrCreateDatabase(name,0,null).use{db->
            db.execSQL("CREATE TABLE ledger(id TEXT PRIMARY KEY,category TEXT NOT NULL,amount TEXT NOT NULL,currency TEXT NOT NULL,day TEXT NOT NULL,note TEXT NOT NULL)")
            db.execSQL("INSERT INTO ledger VALUES(?,?,?,?,?,?)",arrayOf("one","FUEL","8","USD","2026-01-01",""))
            db.version=1
        }
        LedgerStore(ctx,name).withTestStore{db->
            val row=db.all().single();assertEquals("",row.trip)
            val changed=row.copy(trip="trip-1",litres=4.toBigDecimal());db.update(changed)
            assertEquals(changed,db.all().single())
            val data="""{"schema":1,"ledger":[{"id":"two","category":"ROAD","amount":"5","date":"2026-02-01","currency":"USD","note":""}]}"""
            assertEquals(1,db.restore(data));assertEquals(0,db.restore(data))
            assertEquals(2,db.all().size)
        }
        ctx.deleteDatabase(name)
    }
    @Test fun persistedEntriesAndLegacyCostRemainSeparate(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="private-ledger-test.db";ctx.deleteDatabase(name)
        val legacy="private-cost-legacy-test.db";ctx.deleteDatabase(legacy)
        val old=CostDraft("old-freight","100","30","1","20","200","USD",true)
        CostStore(ctx,legacy).withTestStore{it.save(old)}
        LedgerStore(ctx,name).withTestStore{db->
            db.insert(LedgerEntry("income",LedgerCategory.TRIP_INCOME,"6.25".toBigDecimal(),"USD",LocalDate.parse("2026-12-01"),""))
            db.insert(LedgerEntry("cost",LedgerCategory.FUEL,"2.00".toBigDecimal(),"USD",LocalDate.parse("2026-12-01"),""))
        }
        LedgerStore(ctx,name).withTestStore{db->
            assertEquals(2,db.all().size);assertEquals("4.25",ledgerTotals(db.all()).net.toPlainString())
        }
        CostStore(ctx,legacy).withTestStore{assertEquals(old,it.load())}
        ctx.deleteDatabase(name);ctx.deleteDatabase(legacy)
    }
}
