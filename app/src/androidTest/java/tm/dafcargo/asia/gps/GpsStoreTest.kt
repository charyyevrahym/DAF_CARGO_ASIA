package tm.dafcargo.asia.gps

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class GpsStoreTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val name="gps-test-"+UUID.randomUUID()+".db"
    private lateinit var db:GpsStore
    private val now=1_800_000_000_000L
    @Before fun init(){db=GpsStore(context,name)}
    @After fun close(){db.close();context.deleteDatabase(name)}
    private fun a(offset:Long)=Accumulated(Fix(10_000+offset,now+offset,37.95,58.38,4.0,10.0,.2),36.0,offset.toDouble(),null,Motion.MOVING,true)
    @Test fun fifoAndPairGeneration(){
        val s=db.start("owner","gen1",now)
        val point=db.append("owner","gen1",s.sample.tripId,a(30_000),now+30_000)!!
        assertNull(db.append("owner","gen2",s.sample.tripId,a(60_000),now+60_000))
        db.append("owner","gen1",s.sample.tripId,a(60_000),now+60_000)
        val first=db.next(now+60_000)!!
        assertEquals("gen1",first.generation);assertEquals(point,first.sample)
        db.remove(first.id)
        assertEquals(2L,db.next(now+60_000)!!.sample.seq)
    }
    @Test fun pauseResumeAndFinishKeepId(){
        val s=db.start("owner","gen",now)
        val trip=s.sample.tripId
        db.append("owner","gen",trip,a(30_000),now+30_000)
        val paused=db.terminate("owner","gen",trip,"PAUSED",now+31_000)!!
        assertFalse(paused.active);assertEquals(now+30_000,paused.measuredAtMillis)
        assertNull(db.append("owner","gen",trip,a(60_000),now+60_000))
        assertEquals(trip,db.resume("owner","gen").sample.tripId)
        val resumed=db.append("owner","gen",trip,a(90_000),now+90_000)!!
        assertEquals(3L,resumed.seq)
        val finished=db.terminate("owner","gen",trip,"FINISHED",now+91_000)!!
        assertEquals("FINISHED",finished.terminalReason);assertFalse(db.session()!!.tracking)
    }
    @Test fun revokePurgesCoordinates(){
        val s=db.start("owner","gen",now)
        db.append("owner","gen",s.sample.tripId,a(30_000),now+30_000)
        val r=db.terminate("owner","gen",s.sample.tripId,"REVOKED",now+31_000)!!
        assertNull(r.lat);assertNull(r.lon);assertEquals(0.0,r.distanceMeters,0.0)
        assertEquals(1,db.counts().pending);assertEquals(r,db.next(now+31_000)!!.sample)
    }
    @Test fun terminalWithoutFixDoesNotInventCoordinates(){
        val s=db.start("owner","gen",now)
        val r=db.terminate("owner","gen",s.sample.tripId,"FINISHED",now+1000)!!
        assertNull(r.lat);assertNull(r.lon);assertNull(r.speedKmh);assertFalse(r.active)
    }
    @Test fun oldGenerationCannotDeleteNewGeneration(){
        val old=db.start("owner","g1",now)
        db.terminate("owner","g1",old.sample.tripId,"FINISHED",now+1000)
        val newer=db.start("owner","g2",now+2000)
        db.append("owner","g2",newer.sample.tripId,a(30_000),now+30_000)
        db.forget("owner","g1",now+31_000)
        assertEquals("g2",db.session()!!.generation);assertEquals(1,db.counts().pending)
    }
}
