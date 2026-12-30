package tm.dafcargo.asia

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI-only checks on a clean debug install without production Firebase credentials. */
@RunWith(AndroidJUnit4::class)
class AtlasNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun rolesAndLanguageRemainAccessible() {
        compose.onNodeWithTag("atlas_nav_GPS").performClick()
        compose.onNodeWithTag("atlas_owner").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("atlas_driver").performClick().assertIsSelected()
        compose.onNodeWithTag("atlas_language").performClick()
        compose.onNodeWithTag("atlas_owner").assertIsDisplayed()
        compose.onNodeWithTag("atlas_language").performClick()
    }

    @Test fun mainPagesAndFavoritesRemainAccessible() {
        compose.onNodeWithTag("atlas_nav_SEARCH").performClick()
        compose.onNodeWithTag("atlas_favorites").assertIsDisplayed().performClick()
        compose.onNodeWithTag("atlas_nav_SEARCH").performClick()
        compose.onNodeWithTag("atlas_nav_CHAT").performClick()
        compose.onNodeWithTag("atlas_nav_COST").performClick()
        compose.onNodeWithTag("atlas_nav_SETTINGS").performClick()
        compose.onNodeWithTag("atlas_edit_truck").assertIsDisplayed().performClick()
        compose.onNodeWithTag("atlas_truck_sheet").assertExists()
    }
}
