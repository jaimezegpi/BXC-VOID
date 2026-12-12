package com.bxc.voidline

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bxc.voidline.designsystem.theme.VoidlineTheme
import com.bxc.voidline.nav.BxcNavHost
import com.bxc.voidline.nav.SCREEN_INDEX
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders every reference screen to build/screenshots for visual review (CI artifact). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun captureAllScreens() {
        val out = File("build/screenshots").apply { mkdirs() }
        lateinit var nav: NavHostController
        rule.setContent { VoidlineTheme { nav = rememberNavController(); BxcNavHost(nav) } }
        SCREEN_INDEX.forEach { ref ->
            rule.runOnIdle { nav.navigate(ref.route) }
            rule.waitForIdle()
            runCatching {
                val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
                File(out, "BXC_VOIDLINE_${ref.id}_${ref.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.onFailure { println("SCREENSHOT_FAIL ${ref.id}: $it") }
        }
    }
}
