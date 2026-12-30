package tm.dafcargo.asia.chat

import org.junit.Assert.*
import org.junit.Test
import tm.dafcargo.asia.chat.cloud.*

class ChatLocalTest {
    private val g="a".repeat(64)
    private fun text(body:String)=LocalMessage(generation=g,senderUid="driver",kind=MessageKind.TEXT,text=body)
    @Test fun nonemptyText(){assertTrue(ChatLimits.valid(text("Salam")));assertFalse(ChatLimits.valid(text("   ")))}
    @Test fun textBound(){assertTrue(ChatLimits.valid(text("a".repeat(2000))));assertFalse(ChatLimits.valid(text("a".repeat(2001))))}
    @Test fun coordinateRanges(){assertTrue(ChatLimits.validCoordinate(0.0,0.0));assertFalse(ChatLimits.validCoordinate(90.1,0.0));assertFalse(ChatLimits.validCoordinate(1.0,Double.NaN))}
    @Test fun invalidGeneration(){assertFalse(ChatLimits.valid(text("a").copy(generation="bad")))}
    @Test fun mediaLimit(){assertFalse(ChatLimits.validMedia("text/plain",ByteArray(ChatLimits.MAX_MEDIA+1){65}));assertTrue(ChatLimits.validMedia("text/plain",ByteArray(ChatLimits.MAX_MEDIA){65}))}
    @Test fun mediaMimeSpoof(){assertFalse(ChatLimits.validMedia("image/jpeg","not image".toByteArray()));assertFalse(ChatLimits.validMedia("application/pdf","not PDF".toByteArray()))}
    @Test fun utf8AndBinary(){assertTrue(ChatLimits.validMedia("text/plain","Türkmençe".toByteArray()));assertFalse(ChatLimits.validMedia("text/plain",byteArrayOf(0,1)));assertFalse(ChatLimits.validMedia("text/plain",byteArrayOf(0xc3.toByte(),0x28)))}
    @Test fun pathName(){val name=ChatLimits.safeName("../../résumé..pdf");assertFalse(name.contains("/"));assertFalse(name.contains(".."));assertTrue(name.matches(Regex("[A-Za-z0-9_-][A-Za-z0-9._ -]*")))}
    @Test fun receiptNeverRegresses(){assertEquals(Receipt.READ,ChatLimits.advance(Receipt.READ,Receipt.SENT));assertEquals(Receipt.DELIVERED,ChatLimits.advance(Receipt.DELIVERED,Receipt.FAILED))}
    @Test fun receiptFailedAndRecovered(){assertEquals(Receipt.FAILED,ChatLimits.advance(Receipt.QUEUED,Receipt.FAILED));assertEquals(Receipt.SENT,ChatLimits.advance(Receipt.FAILED,Receipt.SENT))}
    @Test fun roleIdentity(){val link=ChatLink("owner","driver",g);val m=text("Hi");assertEquals("owner",m.cloudMessage(link).recipientUid);assertEquals(m.id,m.cloudMessage(link).id)}
    @Test fun localIncomingImmutable(){val link=ChatLink("owner","driver",g);val m=text("Hi");val remote=m.cloudMessage(link).copy(sentAtMillis=1,deliveredAtMillis=2,readAtMillis=3)
        val local=remote.toLocal(g,"owner");assertEquals(Receipt.READ,local.receipt);assertTrue(local.deliveredAck);assertTrue(local.readAck);assertEquals(m.text,local.text)}
    @Test fun localIncomingNoFabricatedAck(){val m=text("Hi").cloudMessage(ChatLink("owner","driver",g)).copy(sentAtMillis=1)
        val local=m.toLocal(g,"owner");assertEquals(Receipt.SENT,local.receipt);assertFalse(local.deliveredAck);assertFalse(local.readAck)}
    @Test fun driverChatIndependentOfGps(){assertTrue(chatAvailable(true,"driver",ChatLink("owner","driver",g)))}
    @Test fun ownerChatAvailable(){assertTrue(chatAvailable(true,"owner",ChatLink("owner","driver",g)))}
    @Test fun backgroundCannotReadOrRecord(){assertFalse(chatAvailable(false,"driver",ChatLink("owner","driver",g)))}
    @Test fun noPairDenied(){assertFalse(chatAvailable(true,"driver",null))}
    @Test fun wrongUserDenied(){assertFalse(chatAvailable(true,"other",ChatLink("owner","driver",g)))}
    @Test fun malformedPairDenied(){assertFalse(chatAvailable(true,"driver",ChatLink("owner","driver","bad")))}
    @Test fun noUidDenied(){assertFalse(chatAvailable(true,null,ChatLink("owner","driver",g)))}
    @Test fun supportedMediaHeaders(){
        assertTrue(ChatLimits.validMedia("image/jpeg",byteArrayOf(-1,-40,-1,0)))
        assertTrue(ChatLimits.validMedia("image/png",byteArrayOf(-119,80,78,71,13,10,26,10)))
        assertTrue(ChatLimits.validMedia("application/pdf","%PDF-1.7".toByteArray()))
        assertTrue(ChatLimits.validMedia("audio/mp4",byteArrayOf(0,0,0,24,102,116,121,112,0,0,0,0,0)))
        assertFalse(ChatLimits.validMedia("audio/mp4",ByteArray(20)))
    }
}
