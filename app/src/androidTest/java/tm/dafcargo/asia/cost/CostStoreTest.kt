package tm.dafcargo.asia.cost
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CostStoreTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val name="cost-test-"+java.util.UUID.randomUUID()+".db"
    private lateinit var store:CostStore
    private val generation="c".repeat(64)
    private val draft=CostDraft("","1200","30","1.2","100","1800","USD",true)
    @Before fun init(){store=CostStore(context,name)}
    @After fun close(){store.close();context.deleteDatabase(name)}
    @Test fun draftPersistsAcrossOpen(){
        store.save(draft);store.close();store=CostStore(context,name);assertEquals(draft,store.load())
    }
    @Test fun duplicateQueueAndAcknowledgement(){
        val now=System.currentTimeMillis()
        assertEquals(CostEnqueue.QUEUED,store.enqueue("owner",generation,"trip",draft,now))
        assertEquals(CostEnqueue.DUPLICATE,store.enqueue("owner",generation,"trip",draft.copy(distance="1200.00"),now+1))
        val row=store.next()!!;store.mark(row.share.id,"SENT")
        assertNull(store.next());assertEquals(1,store.counts.value.sent)
    }
    @Test fun rejectUnconfirmedAndRevoke(){
        val now=System.currentTimeMillis()
        assertEquals(CostEnqueue.INVALID,store.enqueue("owner",generation,null,draft.copy(confirmed=false),now))
        assertEquals(CostEnqueue.QUEUED,store.enqueue("owner",generation,null,draft,now))
        store.save(draft);store.cancelPair("owner",generation);assertNull(store.next());assertEquals(draft,store.load())
    }
}
