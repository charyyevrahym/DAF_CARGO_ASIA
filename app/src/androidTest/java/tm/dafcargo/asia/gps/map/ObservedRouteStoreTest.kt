package tm.dafcargo.asia.gps.map
import tm.dafcargo.asia.withTestStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import tm.dafcargo.asia.gps.cloud.*
@RunWith(AndroidJUnit4::class)
class ObservedRouteStoreTest{
    @Test fun duplicateAndRevokedGeneration(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="private-route-test.db";ctx.deleteDatabase(name)
        val p=PairLink("owner","driver","g1")
        val t=System.currentTimeMillis()
        fun sample(seq:Long,gen:String="g1")=CloudGpsSample("owner","driver",gen,"trip",seq,t-1000,t-1000,37.95,58.38,40.0,5.0,450.0,null,true,null,t)
        ObservedRouteStore(ctx,name).withTestStore{db->
            db.record(p,sample(1),t);db.record(p,sample(1),t)
            db.record(p,sample(2,"wrong"),t)
            assertEquals(1,db.history(p).size)
            assertTrue(db.history(p.copy(generation="g2")).isEmpty())
        }
        ObservedRouteStore(ctx,name).withTestStore{db->
            assertEquals(1,db.history(p).size)
            db.clearOther("owner","g2");assertTrue(db.history(p).isEmpty())
        }
        ctx.deleteDatabase(name)
    }
}
