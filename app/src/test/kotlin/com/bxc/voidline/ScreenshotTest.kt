package com.bxc.voidline

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** Renders every reference screen to build/screenshots for visual review. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w780dp-h320dp-land-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun captureAllScreens() {
        val out = File("build/screenshots").apply { mkdirs() }
        lateinit var nav: NavHostController
        rule.setContent { VoidlineTheme { nav = rememberNavController(); BxcNavHost(nav) } }
        SCREEN_INDEX.forEach { ref ->
            rule.runOnIdle { nav.navigate(ref.route) }
            rule.waitForIdle()
            runCatching {
                val v = rule.activity.window.decorView
                val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                v.draw(Canvas(bmp))
                val small = Bitmap.createScaledBitmap(bmp, v.width / 2, v.height / 2, true)
                File(out, "BXC_VOIDLINE_${ref.id}_${ref.name}.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.onFailure { println("SCREENSHOT_FAIL ${ref.id}: $it") }
        }
    }
}
