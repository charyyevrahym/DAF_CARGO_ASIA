package tm.dafcargo.asia.gps

import org.junit.Assert.*
import org.junit.Test

class GpsModelTest {
    private val wall=1_800_000_000_000L
    private val elapsed=10_000_000L
    private fun fix(offset:Long,latitude:Double=37.95,longitude:Double=58.38,speed:Double?=10.0,accuracy:Double=5.0,speedAccuracy:Double?=.3)=
        Fix(elapsed+offset,wall+offset,latitude,longitude,accuracy,speed,speedAccuracy)
    private fun GpsAccumulator.feed(f:Fix)=accept(f,f.measuredAtMillis,f.elapsedMillis)!!
    @Test fun firstFixIsDueAndSpeedConverted(){
        val a=GpsAccumulator().feed(fix(0))
        assertTrue(a.due);assertEquals(36.0,a.speedKmh!!,1e-10);assertEquals(0.0,a.distanceMeters,0.0);assertNull(a.stoppedSinceMillis)
    }
    @Test fun movingCadence30Seconds(){
        val g=GpsAccumulator()
        val a=g.feed(fix(0));g.markEmitted(a)
        assertFalse(g.feed(fix(29_000,latitude=37.9502)).due)
        assertTrue(g.feed(fix(30_000,latitude=37.9504)).due)
    }
    @Test fun stationaryCadenceFiveMinutesAfterConfirmation(){
        val g=GpsAccumulator();val first=g.feed(fix(0,speed=0.0));g.markEmitted(first)
        assertEquals(Motion.UNKNOWN,first.motion)
        val still=g.feed(fix(30_000,speed=0.0))
        assertEquals(Motion.STILL,still.motion);assertEquals(wall,still.stoppedSinceMillis);assertTrue(still.due);g.markEmitted(still)
        for(i in 2..10)assertFalse(g.feed(fix(i*30_000L,speed=0.0)).due)
        assertTrue(g.feed(fix(330_000,speed=0.0)).due)
    }
    @Test fun movementTransitionPublishesImmediately(){
        val g=GpsAccumulator();g.markEmitted(g.feed(fix(0,speed=0.0)))
        val stop=g.feed(fix(30_000,speed=0.0));g.markEmitted(stop)
        val move=g.feed(fix(60_000,latitude=37.951,speed=15.0))
        assertEquals(Motion.MOVING,move.motion);assertTrue(move.due);assertNull(move.stoppedSinceMillis);assertTrue(move.distanceMeters>100)
    }
    @Test fun movingToStationaryNeedsConfirmation(){
        val g=GpsAccumulator();g.feed(fix(0,speed=8.0))
        val slowing=g.feed(fix(30_000,speed=0.0))
        assertEquals(Motion.UNKNOWN,slowing.motion);assertNull(slowing.stoppedSinceMillis)
        val still=g.feed(fix(60_000,speed=0.0))
        assertEquals(Motion.STILL,still.motion);assertEquals(wall+30_000,still.stoppedSinceMillis)
    }
    @Test fun unknownSpeedNeverInventsStop(){
        val g=GpsAccumulator();g.markEmitted(g.feed(fix(0,speed=null)))
        val a=g.feed(fix(30_000,speed=null))
        assertNull(a.speedKmh);assertNull(a.stoppedSinceMillis);assertEquals(Motion.UNKNOWN,a.motion);assertTrue(a.due)
    }
    @Test fun highSpeedAccuracyUntrusted(){
        val a=GpsAccumulator().feed(fix(0,speed=10.0,speedAccuracy=9.0))
        assertNull(a.speedKmh)
    }
    @Test fun poorAccuracyAndStaleFixRejected(){
        val g=GpsAccumulator()
        assertNull(g.accept(fix(0,accuracy=101.0),wall,elapsed))
        assertNull(g.accept(fix(0),wall+121_000,elapsed+121_000))
        assertNull(g.accept(fix(0),wall-6_000,elapsed))
    }
    @Test fun invalidCoordinatesRejected(){
        val g=GpsAccumulator()
        assertNull(g.accept(fix(0,latitude=Double.NaN),wall,elapsed))
        assertNull(g.accept(fix(0,latitude=91.0),wall,elapsed))
        assertNull(g.accept(fix(0,longitude=-181.0),wall,elapsed))
    }
    @Test fun duplicateOrReorderedFixRejected(){
        val g=GpsAccumulator();g.feed(fix(30_000))
        assertNull(g.accept(fix(30_000),wall+30_000,elapsed+30_000))
        assertNull(g.accept(fix(0),wall+30_000,elapsed+30_000))
    }
    @Test fun impossibleJumpRejected(){
        val g=GpsAccumulator();g.feed(fix(0))
        assertNull(g.accept(fix(30_000,latitude=45.0),wall+30_000,elapsed+30_000))
    }
    @Test fun jitterDoesNotAccumulate(){
        val g=GpsAccumulator();g.feed(fix(0,speed=0.0,accuracy=20.0))
        assertEquals(0.0,g.feed(fix(30_000,latitude=37.95001,speed=0.0,accuracy=20.0)).distanceMeters,0.0)
    }
    @Test fun noDistanceAcrossGap(){
        val g=GpsAccumulator();g.feed(fix(0))
        val a=g.feed(fix(121_000,latitude=37.99))
        assertEquals(0.0,a.distanceMeters,0.0)
    }
    @Test fun resumeKeepsPreviousDistanceWithoutBridge(){
        val g=GpsAccumulator(initialDistance=1200.0,minimumMeasuredAt=wall)
        assertNull(g.accept(fix(0),wall,elapsed))
        val next=g.feed(fix(60_000,latitude=42.0))
        assertEquals(1200.0,next.distanceMeters,0.0);assertTrue(next.due)
        assertTrue(g.feed(fix(90_000,latitude=42.001)).distanceMeters>1300.0)
    }
    @Test fun stationaryDurationResetsOnGap(){
        val g=GpsAccumulator();g.feed(fix(0,speed=0.0));g.feed(fix(30_000,speed=0.0))
        val a=g.feed(fix(180_000,speed=0.0))
        assertNull(a.stoppedSinceMillis);assertEquals(Motion.UNKNOWN,a.motion)
    }
    @Test fun slowStepsAccumulateWithoutDoubleCount(){
        val g=GpsAccumulator();g.feed(fix(0,speed=1.6,accuracy=10.0))
        assertEquals(0.0,g.feed(fix(10_000,latitude=37.95007,speed=1.6,accuracy=10.0)).distanceMeters,0.0)
        val a=g.feed(fix(20_000,latitude=37.95014,speed=1.6,accuracy=10.0))
        assertTrue(a.distanceMeters in 15.0..16.0)
        assertEquals(a.distanceMeters,g.feed(fix(30_000,latitude=37.95015,speed=1.6,accuracy=10.0)).distanceMeters,0.0)
    }
    @Test fun verifiedSlowSpeedRejectsModerateJitter(){
        val g=GpsAccumulator();g.feed(fix(0,speed=0.0,accuracy=10.0))
        val a=g.feed(fix(30_000,latitude=37.95016,speed=0.0,accuracy=10.0))
        assertEquals(Motion.STILL,a.motion);assertEquals(0.0,a.distanceMeters,0.0)
    }
    @Test fun speedEstimateUsesRealAccurateDisplacement(){
        val g=GpsAccumulator();g.feed(fix(0,speed=null))
        val a=g.feed(fix(30_000,latitude=37.951,speed=null))
        assertTrue(a.speedKmh!! in 13.0..14.0);assertNull(a.stoppedSinceMillis)
    }
    @Test fun stoppedDurationUsesMonotonicTime(){
        val g=GpsAccumulator();g.feed(fix(0,speed=0.0))
        val f=fix(30_000,speed=0.0).copy(measuredAtMillis=wall+60_000)
        val a=g.feed(f)
        assertEquals(30_000L,a.fix.measuredAtMillis-a.stoppedSinceMillis!!)
    }
    @Test fun gatewayDefaultFailsClosed(){
        GpsGateway.install(null)
        assertFalse(GpsGateway.canTrack("owner","generation"))
    }
}
