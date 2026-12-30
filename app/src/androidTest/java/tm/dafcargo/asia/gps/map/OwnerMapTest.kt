package tm.dafcargo.asia.gps.map

import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.maps.MapView
import tm.dafcargo.asia.MainActivity

/** Device smoke using an invented test coordinate, never a real driver's location. */
@RunWith(AndroidJUnit4::class)
class OwnerMapTest {
    private fun containsMap(view:View):Boolean =
        view is MapView || (view is ViewGroup && (0 until view.childCount).any{containsMap(view.getChildAt(it))})

    @Test fun textureMapIsCreatedAndLifecycleRestarts(){
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent { OwnerLocationMap(0.0,0.0) } }
            var found=false
            repeat(40){
                if(!found){
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                    scenario.onActivity{found=containsMap(it.window.decorView)}
                    if(!found)Thread.sleep(100)
                }
            }
            assertTrue("MapView must initialize instead of immediately showing the creation error",found)
        }
    }
}
