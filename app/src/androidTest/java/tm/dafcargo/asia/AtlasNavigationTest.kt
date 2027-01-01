package tm.dafcargo.asia

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtlasNavigationTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    @Test fun rolesAndPrivateNavigation(){
        compose.onNodeWithTag("atlas_nav_GPS").assertIsDisplayed().performClick()
        compose.onNodeWithTag("gps_controls").performClick()
        compose.onNodeWithTag("atlas_owner").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("atlas_driver").performClick().assertIsSelected()
        compose.onNodeWithTag("atlas_nav_SEARCH").assertDoesNotExist()
        compose.onNodeWithTag("atlas_nav_SETTINGS").assertDoesNotExist()
        compose.onNodeWithTag("private_settings").performClick()
        compose.onNodeWithTag("private_settings_list").assertIsDisplayed()
        compose.onNodeWithTag("atlas_edit_truck").performClick()
        compose.onNodeWithTag("atlas_truck_sheet").assertExists()
    }
    @Test fun navigatorOverviewHasNoInventedGps(){
        compose.onNodeWithTag("vehicle_sheet").assertIsDisplayed()
        compose.onNodeWithText("Tizlik").assertIsDisplayed()
        compose.onNodeWithText("Geçilen ýol").assertIsDisplayed()
        compose.onNodeWithText("Soňky GPS: —").assertIsDisplayed()
        compose.onNodeWithText("Çat aç").assertIsDisplayed().performClick()
        compose.onNodeWithTag("atlas_nav_CHAT").assertIsSelected()
    }
    @Test fun chatAndFinanceRemainAccessible(){
        compose.onNodeWithTag("atlas_nav_CHAT").performClick()
        compose.onNodeWithTag("atlas_nav_COST").performClick()
        compose.onNodeWithTag("private_settings").assertIsDisplayed().performClick()
        compose.onNodeWithTag("atlas_edit_truck").assertIsDisplayed()
    }
}
