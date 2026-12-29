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
    @Test fun movingLocked(){assertFalse(stationaryForChat(true,false,false,70.0,null,1_000,1_100))}
    @Test fun unknownLocked(){assertFalse(stationaryForChat(true,false,false,null,null,null,1_100));assertFalse(stationaryForChat(true,false,false,0.0,null,1_000,1_100))}
    @Test fun parkedVerified(){assertTrue(stationaryForChat(true,false,false,0.0,900,1_000,1_100))}
    @Test fun pausedOrStartLocked(){assertFalse(stationaryForChat(false,true,false,0.0,900,1_000,1_100));assertFalse(stationaryForChat(false,false,true,0.0,900,1_000,1_100))}
    @Test fun lostFixLocksEvenStationary(){assertFalse(stationaryForChat(true,false,false,0.0,900,1_000,1_100,false))}
    @Test fun staleFixLocked(){assertFalse(stationaryForChat(true,false,false,0.0,900,1_000,500_000))}
    @Test fun inactiveRequiresSeparateUiConfirmation(){assertTrue(stationaryForChat(false,false,false,null,null,null,1_100))}
}
