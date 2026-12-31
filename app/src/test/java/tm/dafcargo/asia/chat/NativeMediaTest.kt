package tm.dafcargo.asia.chat

import org.junit.Assert.*
import org.junit.Test
import tm.dafcargo.asia.chat.cloud.*

class NativeMediaTest {
    @Test fun boundedVideo(){
        val bytes=ByteArray(262144)
        "ftyp".toByteArray().copyInto(bytes,4)
        val payload=ChatPayload(ChatKind.ATTACHMENT,filename="route.mp4",mime="video/mp4",bytes=bytes)
        assertTrue(ChatLimits.validMedia(payload.mime,bytes))
        assertTrue(ChatPolicy.validPayload(payload))
        assertFalse(ChatPolicy.validPayload(payload.copy(filename="route.pdf")))
        assertFalse(ChatPolicy.validPayload(payload.copy(bytes=ByteArray(262145))))
        assertFalse(ChatLimits.validMedia(payload.mime,ByteArray(33)))
    }
    @Test fun measuredVoicePeaks(){
        assertNull(readVoiceCaption("DAF1:60001:f"))
        assertNull(readVoiceCaption(""))
        assertEquals(1000L to listOf(0,15),readVoiceCaption(voiceCaption(listOf(0,32767),1000)))
        assertTrue(readVoiceCaption(voiceCaption(List(480){321},60000))!!.second.size<=32)
    }
}
