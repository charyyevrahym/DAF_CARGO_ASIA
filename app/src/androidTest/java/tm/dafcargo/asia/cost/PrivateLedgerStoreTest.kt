package tm.dafcargo.asia.cost
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class PrivateLedgerStoreTest {
    @Test fun persistedEntriesAndLegacyCostRemainSeparate(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="private-ledger-test.db";ctx.deleteDatabase(name)
        val legacy="private-cost-legacy-test.db";ctx.deleteDatabase(legacy)
        val old=CostDraft("old-freight","100","30","1","20","200","USD",true)
        CostStore(ctx,legacy).use{it.save(old)}
        LedgerStore(ctx,name).use{db->
            db.insert(LedgerEntry("income",LedgerCategory.TRIP_INCOME,"6.25".toBigDecimal(),"USD",LocalDate.parse("2026-12-01"),""))
            db.insert(LedgerEntry("cost",LedgerCategory.FUEL,"2.00".toBigDecimal(),"USD",LocalDate.parse("2026-12-01"),""))
        }
        LedgerStore(ctx,name).use{db->
            assertEquals(2,db.all().size);assertEquals("4.25",ledgerTotals(db.all()).net.toPlainString())
        }
        CostStore(ctx,legacy).use{assertEquals(old,it.load())}
        ctx.deleteDatabase(name);ctx.deleteDatabase(legacy)
    }
}
