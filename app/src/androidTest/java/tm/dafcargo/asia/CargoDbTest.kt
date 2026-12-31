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
    @Test fun legacyTablesStillOpen() {
        val sql = db.openHelper.writableDatabase
        for (table in listOf("freight", "watch_route", "alerted")) {
            sql.query("SELECT * FROM $table LIMIT 0").use { assertTrue(it.columnCount > 0) }
        }
    }
}
