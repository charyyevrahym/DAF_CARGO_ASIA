package tm.dafcargo.asia

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in PNGs only on the unconfigured debug emulator. Never seed a pair, GPS or message. */
@RunWith(AndroidJUnit4::class)
class ScreenCaptureTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    private fun capture(name:String){
        if(InstrumentationRegistry.getArguments().getString("capture")!="true")return
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        require(context.packageName.endsWith(".debug"))
        require(!(context.applicationContext as tm.dafcargo.asia.gps.ui.CargoApplication).gpsCloud.configured)
        // A software emulator can report an idle Compose tree before SurfaceFlinger
        // has published the first frame. Never save a blank display as evidence.
        repeat(5) {
            compose.waitForIdle()
            Thread.sleep(if (name == "karta") 2000L else 750L)
            val shot = instrumentation.uiAutomation.takeScreenshot() ?: return@repeat
            val bitmap = if (shot.config == Bitmap.Config.HARDWARE) {
                try { checkNotNull(shot.copy(Bitmap.Config.ARGB_8888, false)) }
                finally { shot.recycle() }
            } else shot
            try {
                val pixels = IntArray(64) { index ->
                    bitmap.getPixel((2 * (index % 8) + 1) * bitmap.width / 16,
                        (2 * (index / 8) + 1) * bitmap.height / 16)
                }
                if (pixels.all { it == pixels.first() }) return@repeat
                context.cacheDir.resolve("$name.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                return
            } finally { bitmap.recycle() }
        }
        error("Ekranyň şekili alynmady · $name")
    }

    @Test fun threeDestinationsAndSettings(){
        compose.onNodeWithTag("vehicle_sheet").assertIsDisplayed()
        compose.onNodeWithTag("atlas_nav_CHAT").performClick()
        compose.onNodeWithTag("private_settings").assertIsDisplayed()
        capture("chat")
        compose.onNodeWithTag("atlas_nav_COST").performClick()
        compose.onNodeWithText("Arassa peýda").assertIsDisplayed()
        capture("hasap")
        compose.onNodeWithTag("private_settings").performClick()
        compose.onNodeWithTag("atlas_edit_truck").assertIsDisplayed()
        capture("sazlamalar")
        compose.onNodeWithText("‹ Yza").performClick()
        compose.onNodeWithTag("atlas_nav_GPS").performClick()
        compose.onNodeWithTag("vehicle_sheet").assertIsDisplayed()
        capture("karta")
    }
}
