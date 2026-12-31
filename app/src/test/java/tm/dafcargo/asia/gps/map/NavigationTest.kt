package tm.dafcargo.asia.gps.map

import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    private val a=ObservedPoint("trip",1,1,0.0,0.0,0.0,null)
    private val b=a.copy(seq=2,measured=30001,lon=0.001,distance=111.0)

    @Test fun courseUsesGeographicNorth(){
        assertEquals(90.0,course(a,b)!!,0.001)
        assertEquals(0.0,course(a,b.copy(lat=0.001,lon=0.0))!!,0.001)
        assertEquals(270.0,course(a,b.copy(lon=-0.001))!!,0.001)
    }
    @Test fun noInventedDirection(){
        listOf(b.copy(trip="next"),b.copy(seq=4),b.copy(distance=0.0),b.copy(stop=1),
            b.copy(measured=200000),b.copy(lon=0.000001)).forEach{assertNull(course(a,it))}
        assertNull(course(null,b))
    }
    @Test fun oldOfflineFutureAndPausedNeverLive(){
        assertTrue(freshFix(true,true,1,false,120001))
        assertFalse(freshFix(true,true,1,false,120002))
        assertFalse(freshFix(true,true,1,true,420002))
        assertFalse(freshFix(true,false,1,true,2))
        assertFalse(freshFix(false,true,1,false,2))
        assertFalse(freshFix(true,true,3,false,2))
    }
}
