package tm.dafcargo.asia.network
import org.junit.Assert.*
import org.junit.Test

class ConnectionStateTest {
    private val none=LinkReading(null,LinkKind.NONE,false,false,true,null,false)
    private val wifi=LinkReading(1,LinkKind.WIFI,true,true,false,10000,false)
    private val mobile=LinkReading(2,LinkKind.MOBILE,true,true,true,2500,false)
    private val vpn=LinkReading(3,LinkKind.VPN,true,true,true,2000,true)
    @Test fun offlineNotReconnect(){val initial=ConnectionState();assertFalse(initial.update(none).shouldReconnect(initial))}
    @Test fun regainInternet(){val initial=ConnectionState();val next=initial.update(wifi);assertTrue(next.connected);assertTrue(next.shouldReconnect(initial))}
    @Test fun wifiToMobile(){val a=ConnectionState().update(wifi);assertTrue(a.update(mobile).shouldReconnect(a))}
    @Test fun mobileToWifi(){val a=ConnectionState().update(mobile);assertTrue(a.update(wifi).shouldReconnect(a))}
    @Test fun vpnOn(){val a=ConnectionState().update(mobile);val b=a.update(vpn);assertTrue(b.reading.vpn);assertTrue(b.shouldReconnect(a))}
    @Test fun vpnOff(){val a=ConnectionState().update(vpn);val b=a.update(mobile);assertFalse(b.reading.vpn);assertTrue(b.shouldReconnect(a))}
    @Test fun sameHandleChangedRoute(){val a=ConnectionState().update(mobile);assertTrue(a.update(mobile.copy(routeFingerprint=9)).shouldReconnect(a))}
    @Test fun duplicateCallback(){val a=ConnectionState().update(wifi);assertFalse(a.update(wifi).shouldReconnect(a));assertEquals(a.revision,a.update(wifi).revision)}
    @Test fun slowEstimateNoRestart(){val a=ConnectionState().update(mobile);assertFalse(a.update(mobile.copy(estimatedDownKbps=64)).shouldReconnect(a))}
    @Test fun validatedChange(){val a=ConnectionState().update(vpn.copy(validated=false));assertTrue(a.needsServiceVerification);val b=a.update(vpn);assertTrue(b.shouldReconnect(a));assertFalse(b.needsServiceVerification)}
    @Test fun lossDoesNotSend(){val a=ConnectionState().update(wifi);val b=a.update(none);assertFalse(b.connected);assertFalse(b.shouldReconnect(a));assertTrue(b.update(mobile).shouldReconnect(b))}
    @Test fun unknownNetworkNoFakeInternet(){val a=ConnectionState().update(LinkReading(2,LinkKind.OTHER,false,false,true,null,false));assertFalse(a.connected)}
}
