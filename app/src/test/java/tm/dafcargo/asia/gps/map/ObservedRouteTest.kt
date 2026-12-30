package tm.dafcargo.asia.gps.map
import org.junit.Assert.*
import org.junit.Test
import tm.dafcargo.asia.gps.cloud.*
class ObservedRouteTest{
    private val now=1_000_000L
    private val pair=PairLink("owner","driver","generation")
    private fun point(seq:Long)=CloudGpsSample("owner","driver","generation","trip",seq,now-10_000,now-9_000,37.0,58.0,50.0,5.0,2000.0,null,true,null,now)
    @Test fun verifiedAndFreshOnly(){
        assertTrue(validObserved(pair,point(1),now))
        assertFalse(validObserved(pair,point(1).copy(generation="other"),now))
        assertFalse(validObserved(pair,point(1).copy(active=false),now))
        assertFalse(validObserved(pair,point(1).copy(measuredAtMillis=now-130_000),now))
        assertFalse(validObserved(pair,point(1).copy(lat=Double.NaN),now))
        assertFalse(validObserved(pair,point(1).copy(measuredAtMillis=now+1),now))
    }
    @Test fun noGapInterpolation(){
        fun p(n:Long,t:Long,trip:String="trip")=ObservedPoint(trip,n,t,37.0+n/100.0,58.0,0.0,null)
        val j=observedRouteJson(listOf(p(1,1000),p(2,2000),p(4,3000),p(5,700_000),p(8,710_000,"other")))
        assertEquals(1,Regex("LineString").findAll(j).count())
        assertTrue(j.contains("[58.0,37.01]"))
        assertFalse(j.contains("37.04"))
        assertEquals("""{"type":"FeatureCollection","features":[]}""",observedRouteJson(listOf(p(1,1000),p(3,2000))))
    }
}
