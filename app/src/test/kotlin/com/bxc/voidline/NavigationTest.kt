package com.bxc.voidline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bxc.voidline.designsystem.theme.VoidlineTheme
import com.bxc.voidline.nav.BxcNavHost
import com.bxc.voidline.nav.SCREEN_INDEX
import org.junit.Assert.assertNotNull
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land")
class NavigationTest {
    @get:Rule val rule = createComposeRule()

    private fun launch(): NavHostController {
        lateinit var nav: NavHostController
        rule.setContent { VoidlineTheme { nav = rememberNavController(); BxcNavHost(nav) } }
        return nav
    }

    @Test fun homeOpensProjects() {
        launch()
        rule.onNodeWithText("Proyectos").performClick()
        rule.onNodeWithText("+ Nuevo Proyecto").assertIsDisplayed()
    }

    @Test fun everyReferenceScreenRenders() {
        val nav = launch()
        SCREEN_INDEX.forEach { ref ->
            rule.runOnIdle { nav.navigate(ref.route) }
            rule.waitForIdle()
            assertNotNull("Pantalla ${ref.id}", nav.currentDestination)
        }
    }

    @Test fun mockCaptureShowsResult() {
        val nav = launch()
        rule.runOnIdle { nav.navigate("camera?overlay=none") }
        rule.onNodeWithTag("shutter").performClick()
        rule.onNodeWithText("Foto guardada").assertIsDisplayed()
    }
}
