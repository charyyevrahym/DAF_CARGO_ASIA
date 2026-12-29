package tm.dafcargo.asia

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Device/instrumentation test only. Run connectedDebugAndroidTest on authorized test device. */
@RunWith(AndroidJUnit4::class)
class CargoDbTest {
    private lateinit var db:CargoDb
    private val date=LocalDate.of(2026,12,30)
    @Before fun init(){
        db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CargoDb::class.java).build()
    }
    @After fun close(){db.close()}
    private fun record(pickup:String="2026-12-31"):FreightRecord=FreightRecord.from(
        FreightInput(fromCountry="IR",fromCity="Tabriz",toCountry="TJ",toCity="Dushanbe",
            cargo="TEST ONLY",pickupDate=pickup,sourceLabel="Test",authorized=true).toFreight(date,10))
    @Test fun roomDedupeFavoritesExpiry()=runBlocking{
        val dao=db.freight();val r=record()
        assertTrue(dao.insert(r)>0);assertEquals(-1L,dao.insert(r))
        dao.favorite(r.id,true);assertTrue(dao.observe().first().single().favorite)
        assertEquals(0,dao.purge(date.toString()));assertEquals(1,dao.purge("2027-01-01"))
        assertTrue(dao.observe().first().isEmpty())
    }
    @Test fun roomWatchGeneration()=runBlocking{
        val dao=db.freight();val r=record()
        dao.insert(r)
        dao.changeWatch(WatchRoute.from(SearchFilter("IR","TJ"),1))
        dao.markAlerted(listOf(Alerted(1,r.id)))
        assertEquals(listOf(r.id),dao.alerted(1))
        dao.changeWatch(WatchRoute.from(SearchFilter("TJ","IR"),2))
        assertTrue(dao.alerted(1).isEmpty())
        assertEquals("TJ",dao.watch()!!.fromCountry)
    }
    @Test fun roomBatchDoesNotReplaceFavorite()=runBlocking{
        val dao=db.freight();val r=record()
        dao.insert(r);dao.favorite(r.id,true)
        assertEquals(listOf(-1L),dao.insertBatch(listOf(r)))
        assertTrue(dao.observe().first().single().favorite)
    }
}
