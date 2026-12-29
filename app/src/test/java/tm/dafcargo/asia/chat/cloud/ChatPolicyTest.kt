package tm.dafcargo.asia.chat.cloud
import org.junit.Assert.*
import org.junit.Test

class ChatPolicyTest {
    private val now=1_800_000_000_000L
    private val link=ChatLink("owner","driver","a".repeat(64))
    private fun message(p:ChatPayload)=ChatMessage("stable-id","owner","driver",p,now)
    @Test fun exactIdentity(){
        assertEquals("driver",link.peer("owner"));assertEquals("owner",link.peer("driver"));assertNull(link.peer("intruder"))
        assertTrue(link.valid());assertFalse(link.copy(driverUid="owner").valid());assertFalse(link.copy(generation="abc").valid())
    }
    @Test fun textBounds(){
        assertTrue(ChatPolicy.validPayload(ChatPayload(ChatKind.TEXT,text="x".repeat(4000))))
        assertFalse(ChatPolicy.validPayload(ChatPayload(ChatKind.TEXT,text="x".repeat(4001))))
        assertFalse(ChatPolicy.validPayload(ChatPayload(ChatKind.TEXT,text="   ")))
    }
    @Test fun messageSenderAndRecipient(){
        val m=message(ChatPayload(ChatKind.TEXT,text="hello"))
        assertTrue(ChatPolicy.validMessage(link,"owner",m,now))
        assertFalse(ChatPolicy.validMessage(link,"driver",m,now))
        assertFalse(ChatPolicy.validMessage(link,"owner",m.copy(recipientUid="intruder"),now))
    }
    @Test fun messageTimes(){
        val m=message(ChatPayload(ChatKind.TEXT,text="hello"))
        assertFalse(ChatPolicy.validMessage(link,"owner",m.copy(clientCreatedAtMillis=now-ChatPolicy.MAX_AGE_MS),now))
        assertFalse(ChatPolicy.validMessage(link,"owner",m.copy(clientCreatedAtMillis=now+120_001),now))
        assertTrue(ChatPolicy.validMessage(link,"owner",m.copy(clientCreatedAtMillis=now-1000),now))
    }
    @Test fun noLatentLocation(){
        assertFalse(ChatPolicy.validPayload(ChatPayload(ChatKind.TEXT,text="text",lat=0.0,lon=0.0)))
        assertFalse(ChatPolicy.validPayload(ChatPayload(ChatKind.FREIGHT,text="load",lat=0.0)))
    }
    @Test fun explicitCoordinates(){
        val p=ChatPayload(ChatKind.LOCATION,lat=0.0,lon=0.0)
        assertTrue(ChatPolicy.validPayload(p))
        assertFalse(ChatPolicy.validPayload(p.copy(lat=Double.NaN)))
        assertFalse(ChatPolicy.validPayload(p.copy(lon=181.0)))
        assertFalse(ChatPolicy.validPayload(p.copy(lon=null)))
    }
    @Test fun freightBound(){
        assertTrue(ChatPolicy.validPayload(ChatPayload(ChatKind.FREIGHT,text="x".repeat(1500))))
        assertFalse(ChatPolicy.validPayload(ChatPayload(ChatKind.FREIGHT,text="x".repeat(1501))))
    }
    @Test fun attachmentCap(){
        val p=ChatPayload(ChatKind.ATTACHMENT,filename="sample.pdf",mime="application/pdf",bytes=ByteArray(262144))
        assertTrue(ChatPolicy.validPayload(p));assertFalse(ChatPolicy.validPayload(p.copy(bytes=ByteArray(262145))))
        assertFalse(ChatPolicy.validPayload(p.copy(bytes=ByteArray(0))))
    }
    @Test fun safeFileNames(){
        val p=ChatPayload(ChatKind.ATTACHMENT,filename="voice.m4a",mime="audio/mp4",bytes=byteArrayOf(1))
        assertTrue(ChatPolicy.validPayload(p))
        assertFalse(ChatPolicy.validPayload(p.copy(filename="a/voice.m4a")))
        assertFalse(ChatPolicy.validPayload(p.copy(filename="../voice.m4a")))
        assertFalse(ChatPolicy.validPayload(p.copy(filename="voice.exe")))
        assertFalse(ChatPolicy.validPayload(p.copy(mime="text/html")))
    }
    @Test fun validWireBlankCannotWedgeHistory(){
        val p=ChatPayload(ChatKind.TEXT,text="   ")
        assertFalse(ChatPolicy.validPayload(p))
        assertTrue(ChatPolicy.validPayload(p,strictUserText=false))
    }
    @Test fun exactPayloadSame(){
        val p=ChatPayload(ChatKind.ATTACHMENT,filename="x.txt",mime="text/plain",bytes=byteArrayOf(1,2))
        assertTrue(p.same(p.copy(bytes=byteArrayOf(1,2))))
        assertFalse(p.same(p.copy(bytes=byteArrayOf(2,1))))
        assertFalse(p.same(p.copy(bytes=null)))
        assertFalse(p.same(p.copy(filename="y.txt")))
    }
}
