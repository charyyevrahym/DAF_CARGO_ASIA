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
        compose.waitForIdle()
        Thread.sleep(750)
        val bitmap=checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            context.cacheDir.resolve("$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }finally{bitmap.recycle()}
    }

    @Test fun threeDestinationsAndSettings(){
        compose.onNodeWithTag("vehicle_sheet").assertIsDisplayed()
        capture("karta")
        compose.onNodeWithTag("atlas_nav_CHAT").performClick()
        compose.onNodeWithTag("private_settings").assertIsDisplayed()
        capture("chat")
        compose.onNodeWithTag("atlas_nav_COST").performClick()
        compose.onNodeWithText("Arassa peýda").assertIsDisplayed()
        capture("hasap")
        compose.onNodeWithTag("private_settings").performClick()
        compose.onNodeWithTag("atlas_edit_truck").assertIsDisplayed()
        capture("sazlamalar")
    }
}
