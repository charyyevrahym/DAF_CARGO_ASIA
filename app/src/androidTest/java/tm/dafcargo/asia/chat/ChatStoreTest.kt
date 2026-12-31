package tm.dafcargo.asia.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatStoreTest {
    private val g="a".repeat(64)
    private fun withStore(f:(ChatStore)->Unit){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="chat-test-"+java.util.UUID.randomUUID()+".db"
        val store=ChatStore(context,name)
        try{f(store)}finally{store.close();context.deleteDatabase(name)}
    }
    private fun msg(sender:String="driver")=LocalMessage(generation=g,senderUid=sender,kind=MessageKind.TEXT,text="test")
    @Test fun outboxIdempotent()=withStore{s->
        val m=msg();assertTrue(s.enqueue(m));assertFalse(s.enqueue(m));assertEquals(1,s.pending(g,"driver").size)
        s.setReceipt(g,m.id,Receipt.SENT);assertTrue(s.pending(g,"driver").isEmpty())
    }
    @Test fun immutableMergeAndMonotone()=withStore{s->
        val m=msg();assertTrue(s.enqueue(m))
        assertTrue(s.merge(m.copy(serverAt=123,receipt=Receipt.READ)))
        assertTrue(s.merge(m.copy(serverAt=123,receipt=Receipt.SENT)))
        assertEquals(Receipt.READ,s.history(g).single().receipt)
        assertFalse(s.merge(m.copy(serverAt=123,text="changed")))
    }
    @Test fun durableReadIntentOnlyIncoming()=withStore{s->
        val own=msg();assertTrue(s.enqueue(own))
        val incoming=msg("owner").copy(serverAt=123,receipt=Receipt.SENT);assertTrue(s.merge(incoming))
        s.markReadIntent(g,"driver",setOf(incoming.id,own.id))
        assertEquals(listOf(incoming.id),s.readIntents(g,"driver").map{it.id})
        // No fabricated remote read receipt from local intent.
        assertFalse(s.history(g).first{it.id==incoming.id}.readAck)
        s.ack(g,incoming.id,true)
        assertTrue(s.readIntents(g,"driver").isEmpty());assertTrue(s.history(g).first{it.id==incoming.id}.readAck)
    }
    @Test fun mediaQueueAndMetadataRoundTrip()=withStore{s->
        val bytes="%PDF-1.7".toByteArray()
        val m=msg().copy(kind=MessageKind.FILE,text="",mime="application/pdf",filename="doc.pdf",bytes=bytes)
        assertTrue(s.enqueue(m));assertTrue(s.hasPending(g,"driver"));assertArrayEquals(bytes,s.pending(g,"driver").single().bytes)
        assertTrue(s.merge(m.copy(serverAt=123,receipt=Receipt.SENT)))
        assertFalse(s.hasPending(g,"driver"));assertNull(s.awaitingReceipt(g,"driver").single().bytes)
        assertArrayEquals(bytes,s.attachment(g,m.id)!!.bytes)
    }
    @Test fun deletedMessageCannotReturnFromFeed()=withStore{s->
        val m=msg();assertTrue(s.enqueue(m));assertFalse(s.deleteLocal(g,m.id))
        val confirmed=m.copy(serverAt=123,receipt=Receipt.READ)
        assertTrue(s.merge(confirmed));assertTrue(s.deleteLocal(g,m.id))
        assertTrue(s.merge(confirmed));assertTrue(s.history(g).isEmpty())
    }
    @Test fun generationRevokedAndLateWriterDenied()=withStore{s->
        val m=msg();assertTrue(s.enqueue(m));s.revoke(g)
        assertTrue(s.history(g).isEmpty());assertFalse(s.enqueue(msg()))
        assertFalse(s.merge(m.copy(serverAt=123,receipt=Receipt.SENT)))
        assertTrue(s.isRevoked(g))
    }
}
